package com.resqnet.cloud.sos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Repository
@ConditionalOnProperty(prefix = "resqnet.aws", name = "enabled", havingValue = "false")
public class InMemorySosRepository implements SosRepository {

    private final Map<String, Map<String, Object>> store = new ConcurrentHashMap<>();

    @Override
    public IngestResult ingestSos(ProtocolMessage sos, boolean unused, SnsPublisher snsPublisher) {
        String nowIso = Instant.now().toString();
        Map<String, Object> existing = store.get(sos.id());
        if (existing != null) {
            if (sos.ackStatus() != null && !"NONE".equals(sos.ackStatus())) {
                upgradeAck(sos.id(), sos.ackStatus(), sos.id(), sos.ts(), null,
                    sos.name() != null ? sos.name() : sos.origin());
            }
            return new IngestResult(200, Map.of(
                "ok", true,
                "status", "DUPLICATE_IGNORED",
                "id", sos.id(),
                "snsPublished", false
            ));
        }

        Map<String, Object> item = new LinkedHashMap<>();
        item.put("v", sos.v());
        item.put("id", sos.id());
        item.put("type", "SOS");
        item.put("origin", sos.origin());
        item.put("name", sos.name());
        item.put("ts", sos.ts());
        item.put("prio", sos.prio());
        item.put("cat", sos.cat());
        item.put("people", sos.people());
        item.put("injured", sos.injured());
        item.put("text", sos.text());
        item.put("loc", sos.loc());
        item.put("ackStatus", sos.ackStatus() != null ? sos.ackStatus() : "NONE");
        item.put("relayPath", sos.relayPath());
        item.put("reachedDevices", sos.reachedDevices());
        item.put("attachmentKey", sos.attachmentKey());
        item.put("voiceAttachmentKey", sos.voiceAttachmentKey());
        item.put("expiresAt", sos.expiresAt());
        item.put("syncedByEmail", sos.syncedByEmail());
        item.put("syncedAt", nowIso);
        item.put("updatedAt", nowIso);
        store.put(sos.id(), item);

        boolean snsPublished = snsPublisher != null && snsPublisher.publish(sos);
        return new IngestResult(201, Map.of(
            "ok", true,
            "status", "CREATED",
            "id", sos.id(),
            "snsPublished", snsPublished
        ));
    }

    private String upgradeAck(String sosId, String nextStatus, String ackId, long ackTs, String ackText, String ackBy) {
        Map<String, Object> existing = store.get(sosId);
        if (existing == null || !"SOS".equals(existing.get("type"))) return "SOS_NOT_FOUND";
        String curAck = Objects.toString(existing.get("ackStatus"), "NONE");
        if ("RESOLVED".equals(curAck) && !"RESOLVED".equals(nextStatus)) {
            return "ALREADY_RESOLVED";
        }
        existing.put("ackStatus", nextStatus);
        existing.put("ackId", ackId);
        existing.put("ackTs", ackTs);
        existing.put("ackBy", ackBy != null && !ackBy.isBlank() ? ackBy : "Responder");
        existing.put("ackNote", ackText);
        existing.put("updatedAt", Instant.now().toString());
        return "APPLIED";
    }

    @Override
    public AckResult applyAck(ProtocolMessage ack) {
        Map<String, Object> ackRec = new LinkedHashMap<>();
        ackRec.put("id", ack.id());
        ackRec.put("type", "ACK");
        ackRec.put("ref", ack.ref());
        ackRec.put("ackStatus", ack.ackStatus());
        ackRec.put("syncedAt", Instant.now().toString());
        store.putIfAbsent(ack.id(), ackRec);

        String outcome = upgradeAck(ack.ref(), ack.ackStatus(), ack.id(), ack.ts(), ack.text(),
            ack.name() != null ? ack.name() : ack.origin());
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
        return store.values().stream()
            .filter(m -> "SOS".equals(m.get("type")))
            .sorted((a, b) -> Long.compare(
                ((Number) b.getOrDefault("ts", 0L)).longValue(),
                ((Number) a.getOrDefault("ts", 0L)).longValue()))
            .filter(m -> cat == null || cat.isBlank() || cat.equals(m.get("cat")))
            .filter(m -> ackStatus == null || ackStatus.isBlank() || ackStatus.equals(m.getOrDefault("ackStatus", "NONE")))
            .limit(safeLimit)
            .toList();
    }

    @Override
    public Optional<Map<String, Object>> getSosById(String id) {
        Map<String, Object> item = store.get(id);
        if (item == null || !"SOS".equals(item.get("type"))) return Optional.empty();
        return Optional.of(item);
    }

    @Override
    public Map<String, Object> getStats() {
        List<Map<String, Object>> items = listSos(null, null, 500);
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        for (String cat : SosModels.ALLOWED_CATEGORIES) byCategory.put(cat, 0);
        int activeUnacked = 0, acknowledged = 0, resolved = 0;
        long totalAffected = 0, totalInjured = 0;
        for (Map<String, Object> item : items) {
            byCategory.computeIfPresent(Objects.toString(item.get("cat"), "OTHER"), (k, v) -> v + 1);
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
}
