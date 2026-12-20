package com.resqnet.cloud.sos;

import com.resqnet.cloud.config.AwsProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.time.Instant;
import java.util.*;

@Repository
@ConditionalOnProperty(prefix = "resqnet.aws", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DynamoDbSosRepository implements SosRepository {

    private final DynamoDbClient dynamoDb;
    private final AwsProperties awsProperties;

    public DynamoDbSosRepository(DynamoDbClient dynamoDb, AwsProperties awsProperties) {
        this.dynamoDb = dynamoDb;
        this.awsProperties = awsProperties;
    }

    private String table() {
        return awsProperties.reportsTableName();
    }

    @Override
    public IngestResult ingestSos(ProtocolMessage sos, boolean unused, SnsPublisher snsPublisher) {
        String nowIso = Instant.now().toString();
        Map<String, AttributeValue> item = toDynamoSosItem(sos, nowIso);
        try {
            dynamoDb.putItem(PutItemRequest.builder()
                .tableName(table())
                .item(item)
                .conditionExpression("attribute_not_exists(id)")
                .build());
            boolean snsPublished = snsPublisher != null && snsPublisher.publish(sos);
            return new IngestResult(201, Map.of(
                "ok", true,
                "status", "CREATED",
                "id", sos.id(),
                "snsPublished", snsPublished
            ));
        } catch (ConditionalCheckFailedException dup) {
            if (sos.ackStatus() != null && !"NONE".equals(sos.ackStatus())) {
                upgradeAckStatus(sos.id(), sos.ackStatus(), sos.id(), sos.ts(), null,
                    sos.name() != null ? sos.name() : sos.origin());
            }
            return new IngestResult(200, Map.of(
                "ok", true,
                "status", "DUPLICATE_IGNORED",
                "id", sos.id(),
                "snsPublished", false
            ));
        }
    }

    private String upgradeAckStatus(String sosId, String nextStatus, String ackId, long ackTs, String ackText, String ackBy) {
        String nowIso = Instant.now().toString();
        boolean isResolved = "RESOLVED".equals(nextStatus);
        String condition = isResolved
            ? "attribute_exists(id)"
            : "attribute_exists(id) AND (attribute_not_exists(ackStatus) OR ackStatus <> :resolved)";

        Map<String, AttributeValue> values = new HashMap<>();
        values.put(":ackStatus", s(nextStatus));
        values.put(":ackId", s(ackId));
        values.put(":ackTs", n(ackTs));
        values.put(":ackBy", s(ackBy != null && !ackBy.isBlank() ? ackBy : "Responder"));
        values.put(":ackNote", ackText != null ? s(ackText) : AttributeValue.fromNul(true));
        values.put(":updatedAt", s(nowIso));
        if (!isResolved) {
            values.put(":resolved", s("RESOLVED"));
        }

        try {
            dynamoDb.updateItem(UpdateItemRequest.builder()
                .tableName(table())
                .key(Map.of("id", s(sosId)))
                .conditionExpression(condition)
                .updateExpression("SET ackStatus = :ackStatus, ackId = :ackId, ackTs = :ackTs, ackBy = :ackBy, ackNote = :ackNote, updatedAt = :updatedAt")
                .expressionAttributeValues(values)
                .build());
            return "APPLIED";
        } catch (ConditionalCheckFailedException ex) {
            return getSosById(sosId).isPresent() ? "ALREADY_RESOLVED" : "SOS_NOT_FOUND";
        }
    }

    @Override
    public AckResult applyAck(ProtocolMessage ack) {
        Map<String, AttributeValue> ackItem = new HashMap<>();
        ackItem.put("id", s(ack.id()));
        ackItem.put("entityType", s("ACK"));
        ackItem.put("v", n(ack.v()));
        ackItem.put("type", s("ACK"));
        ackItem.put("origin", s(ack.origin()));
        if (ack.name() != null) ackItem.put("name", s(ack.name()));
        ackItem.put("ts", n(ack.ts()));
        if (ack.ttl() != null) ackItem.put("ttl", n(ack.ttl()));
        ackItem.put("ref", s(ack.ref()));
        ackItem.put("ackStatus", s(ack.ackStatus()));
        if (ack.text() != null) ackItem.put("text", s(ack.text()));
        ackItem.put("syncedAt", s(Instant.now().toString()));

        try {
            dynamoDb.putItem(PutItemRequest.builder()
                .tableName(table())
                .item(ackItem)
                .conditionExpression("attribute_not_exists(id)")
                .build());
        } catch (ConditionalCheckFailedException ignored) {
            // Idempotent ACK record
        }

        String outcome = upgradeAckStatus(
            ack.ref(),
            ack.ackStatus(),
            ack.id(),
            ack.ts(),
            ack.text(),
            ack.name() != null ? ack.name() : ack.origin()
        );

        if ("SOS_NOT_FOUND".equals(outcome)) {
            return new AckResult(202, Map.of(
                "ok", true,
                "status", "ACK_RECORDED_PENDING_SOS",
                "id", ack.id(),
                "ref", ack.ref(),
                "ackStatus", ack.ackStatus()
            ));
        }

        return new AckResult(200, Map.of(
            "ok", true,
            "status", "ALREADY_RESOLVED".equals(outcome) ? "ALREADY_RESOLVED" : "ACK_APPLIED",
            "id", ack.id(),
            "ref", ack.ref(),
            "ackStatus", ack.ackStatus()
        ));
    }

    @Override
    public List<Map<String, Object>> listSos(String cat, String ackStatus, int limit) {
        int safeLimit = Math.max(1, Math.min(200, limit));
        List<Map<String, Object>> items = queryAllSos(200);
        return items.stream()
            .filter(m -> cat == null || cat.isBlank() || cat.equals(m.get("cat")))
            .filter(m -> ackStatus == null || ackStatus.isBlank() || ackStatus.equals(Optional.ofNullable(m.get("ackStatus")).orElse("NONE")))
            .limit(safeLimit)
            .toList();
    }

    @Override
    public Optional<Map<String, Object>> getSosById(String id) {
        GetItemResponse res = dynamoDb.getItem(GetItemRequest.builder()
            .tableName(table())
            .key(Map.of("id", s(id)))
            .build());
        if (!res.hasItem() || res.item().isEmpty()) return Optional.empty();
        AttributeValue et = res.item().get("entityType");
        if (et == null || !"SOS".equals(et.s())) return Optional.empty();
        return Optional.of(sanitizeItem(res.item()));
    }

    @Override
    public Map<String, Object> getStats() {
        List<Map<String, Object>> items = queryAllSos(500);
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        for (String cat : SosModels.ALLOWED_CATEGORIES) {
            byCategory.put(cat, 0);
        }
        int activeUnacked = 0;
        int acknowledged = 0;
        int resolved = 0;
        long totalAffected = 0;
        long totalInjured = 0;

        for (Map<String, Object> item : items) {
            String cat = Objects.toString(item.get("cat"), "OTHER");
            byCategory.computeIfPresent(cat, (k, v) -> v + 1);
            String ack = Objects.toString(item.get("ackStatus"), "NONE");
            switch (ack) {
                case "RESOLVED" -> resolved++;
                case "RESPONDER_ACK" -> acknowledged++;
                default -> activeUnacked++;
            }
            if (item.get("people") instanceof Number p) totalAffected += p.longValue();
            if (item.get("injured") instanceof Number inj) totalInjured += inj.longValue();
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("totalReports", items.size());
        out.put("activeUnacked", activeUnacked);
        out.put("acknowledged", acknowledged);
        out.put("resolved", resolved);
        out.put("totalAffectedPeople", totalAffected);
        out.put("totalInjuredPeople", totalInjured);
        out.put("byCategory", byCategory);
        return out;
    }

    private List<Map<String, Object>> queryAllSos(int limit) {
        QueryResponse res = dynamoDb.query(QueryRequest.builder()
            .tableName(table())
            .indexName("ByTypeTsIndex")
            .keyConditionExpression("entityType = :et")
            .expressionAttributeValues(Map.of(":et", s("SOS")))
            .scanIndexForward(false)
            .limit(limit)
            .build());
        return res.items().stream().map(this::sanitizeItem).toList();
    }

    private Map<String, AttributeValue> toDynamoSosItem(ProtocolMessage sos, String nowIso) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put("id", s(sos.id()));
        item.put("entityType", s("SOS"));
        item.put("v", n(sos.v()));
        item.put("type", s("SOS"));
        item.put("origin", s(sos.origin()));
        if (sos.name() != null) item.put("name", s(sos.name()));
        item.put("ts", n(sos.ts()));
        if (sos.ttl() != null) item.put("ttl", n(sos.ttl()));
        if (sos.prio() != null) item.put("prio", n(sos.prio()));
        if (sos.cat() != null) item.put("cat", s(sos.cat()));
        if (sos.people() != null) item.put("people", n(sos.people()));
        if (sos.injured() != null) item.put("injured", n(sos.injured()));
        if (sos.text() != null) item.put("text", s(sos.text()));
        if (sos.ackStatus() != null) item.put("ackStatus", s(sos.ackStatus()));
        if (sos.expiresAt() != null) item.put("expiresAt", n(sos.expiresAt()));
        if (sos.attachmentKey() != null) item.put("attachmentKey", s(sos.attachmentKey()));
        if (sos.voiceAttachmentKey() != null) item.put("voiceAttachmentKey", s(sos.voiceAttachmentKey()));
        if (sos.syncedByEmail() != null) item.put("syncedByEmail", s(sos.syncedByEmail()));
        if (sos.relayPath() != null && !sos.relayPath().isEmpty()) {
            item.put("relayPath", AttributeValue.fromL(sos.relayPath().stream().map(this::s).toList()));
        }
        if (sos.reachedDevices() != null && !sos.reachedDevices().isEmpty()) {
            item.put("reachedDevices", AttributeValue.fromL(sos.reachedDevices().stream().map(this::s).toList()));
        }
        if (sos.loc() != null) {
            Map<String, AttributeValue> locMap = new HashMap<>();
            locMap.put("lat", n(sos.loc().lat()));
            locMap.put("lng", n(sos.loc().lng()));
            if (sos.loc().acc() != null) locMap.put("acc", n(sos.loc().acc()));
            if (sos.loc().alt() != null) locMap.put("alt", n(sos.loc().alt()));
            item.put("loc", AttributeValue.fromM(locMap));
        }
        item.put("syncedAt", s(nowIso));
        item.put("updatedAt", s(nowIso));
        return item;
    }

    private Map<String, Object> sanitizeItem(Map<String, AttributeValue> item) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("v", intVal(item.get("v"), 1));
        out.put("id", strVal(item.get("id")));
        out.put("type", strVal(item.get("type")));
        out.put("origin", strVal(item.get("origin")));
        out.put("name", strVal(item.get("name")));
        out.put("ts", longVal(item.get("ts"), 0L));
        out.put("prio", intVal(item.get("prio"), 3));
        out.put("cat", strVal(item.get("cat")));
        out.put("people", intVal(item.get("people"), 1));
        out.put("injured", intVal(item.get("injured"), 0));
        out.put("text", strVal(item.get("text")));
        out.put("loc", extractLoc(item.get("loc")));
        out.put("ackStatus", Optional.ofNullable(strVal(item.get("ackStatus"))).orElse("NONE"));
        out.put("ackBy", strVal(item.get("ackBy")));
        out.put("ackNote", strVal(item.get("ackNote")));
        out.put("ackTs", item.containsKey("ackTs") ? longVal(item.get("ackTs"), null) : null);
        out.put("relayPath", strList(item.get("relayPath")));
        out.put("reachedDevices", strList(item.get("reachedDevices")));
        out.put("attachmentKey", strVal(item.get("attachmentKey")));
        out.put("voiceAttachmentKey", strVal(item.get("voiceAttachmentKey")));
        out.put("expiresAt", item.containsKey("expiresAt") ? longVal(item.get("expiresAt"), null) : null);
        out.put("syncedByEmail", strVal(item.get("syncedByEmail")));
        out.put("syncedAt", strVal(item.get("syncedAt")));
        out.put("updatedAt", strVal(item.get("updatedAt")));
        return out;
    }

    private Map<String, Object> extractLoc(AttributeValue av) {
        if (av == null || !av.hasM()) return null;
        Map<String, AttributeValue> m = av.m();
        Map<String, Object> loc = new LinkedHashMap<>();
        if (m.containsKey("lat")) loc.put("lat", Double.parseDouble(m.get("lat").n()));
        if (m.containsKey("lng")) loc.put("lng", Double.parseDouble(m.get("lng").n()));
        if (m.containsKey("acc")) loc.put("acc", Double.parseDouble(m.get("acc").n()));
        if (m.containsKey("alt")) loc.put("alt", Double.parseDouble(m.get("alt").n()));
        return loc;
    }

    private List<String> strList(AttributeValue av) {
        if (av == null || !av.hasL()) return null;
        return av.l().stream().map(AttributeValue::s).filter(Objects::nonNull).toList();
    }

    private AttributeValue s(String val) {
        return AttributeValue.fromS(val);
    }

    private AttributeValue n(Number val) {
        return AttributeValue.fromN(String.valueOf(val));
    }

    private String strVal(AttributeValue av) {
        if (av == null || Boolean.TRUE.equals(av.nul())) return null;
        return av.s();
    }

    private Integer intVal(AttributeValue av, int fallback) {
        if (av == null || av.n() == null) return fallback;
        return Integer.parseInt(av.n());
    }

    private Long longVal(AttributeValue av, Long fallback) {
        if (av == null || av.n() == null) return fallback;
        return Long.parseLong(av.n());
    }
}
