package com.resqnet.cloud.sos;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProtocolMessage(
    Integer v,
    String id,
    String type,
    String origin,
    String name,
    Long ts,
    Integer ttl,
    Integer prio,
    String cat,
    Integer people,
    Integer injured,
    String text,
    SosModels.GeoLocation loc,
    String ref,
    String ackStatus,
    List<String> haveIds,
    Long expiresAt,
    List<String> relayPath,
    List<String> reachedDevices,
    String attachmentKey,
    String voiceAttachmentKey,
    String syncedByEmail
) {
    public ProtocolMessage withSyncedByEmail(String email) {
        return new ProtocolMessage(
            v, id, type, origin, name, ts, ttl, prio, cat, people, injured, text,
            loc, ref, ackStatus, haveIds, expiresAt, relayPath, reachedDevices,
            attachmentKey, voiceAttachmentKey, email
        );
    }
}
