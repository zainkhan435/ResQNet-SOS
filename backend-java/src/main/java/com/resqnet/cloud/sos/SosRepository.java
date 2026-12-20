package com.resqnet.cloud.sos;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface SosRepository {
    IngestResult ingestSos(ProtocolMessage sos, boolean snsPublishedIfCreated, SnsPublisher snsPublisher);
    AckResult applyAck(ProtocolMessage ack);
    List<Map<String, Object>> listSos(String cat, String ackStatus, int limit);
    Optional<Map<String, Object>> getSosById(String id);
    Map<String, Object> getStats();

    @FunctionalInterface
    interface SnsPublisher {
        boolean publish(ProtocolMessage sos);
    }

    record IngestResult(int statusCode, Map<String, Object> body) {}
    record AckResult(int statusCode, Map<String, Object> body) {}
}
