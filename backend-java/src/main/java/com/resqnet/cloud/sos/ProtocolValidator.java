package com.resqnet.cloud.sos;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ProtocolValidator {

    public ValidationOutcome validate(ProtocolMessage raw) {
        List<String> errors = new ArrayList<>();
        if (raw == null) {
            return ValidationOutcome.invalid(List.of("Request body must be a JSON object"));
        }
        if (raw.v() == null || raw.v() != SosModels.PROTOCOL_VERSION) {
            errors.add("v must equal " + SosModels.PROTOCOL_VERSION);
        }
        if (!isNonEmptyString(raw.id(), 64)) {
            errors.add("id must be a non-empty string (max 64 chars)");
        }
        if (!isNonEmptyString(raw.origin(), 64)) {
            errors.add("origin must be a non-empty string (max 64 chars)");
        }
        if (raw.name() != null && raw.name().length() > 64) {
            errors.add("name must be a string up to 64 chars");
        }
        if (raw.ts() == null || raw.ts() <= 0L) {
            errors.add("ts must be a positive epoch timestamp in milliseconds");
        }
        if (raw.ttl() != null && (raw.ttl() < 0 || raw.ttl() > 6)) {
            errors.add("ttl must be an integer between 0 and 6");
        }

        if ("SOS".equals(raw.type())) {
            if (raw.cat() == null || !SosModels.ALLOWED_CATEGORIES.contains(raw.cat())) {
                errors.add("cat must be one of " + String.join(", ", SosModels.ALLOWED_CATEGORIES));
            }
            int people = raw.people() != null ? raw.people() : 1;
            int injured = raw.injured() != null ? raw.injured() : 0;
            if (people < 1 || people > 10_000) {
                errors.add("people must be an integer between 1 and 10000");
            }
            if (injured < 0 || injured > 10_000) {
                errors.add("injured must be an integer between 0 and 10000");
            }
            if (!isNonEmptyString(raw.text(), 1000)) {
                errors.add("text must be a non-empty string (max 1000 chars)");
            }
            validateLocation(raw.loc(), errors);
            if (!errors.isEmpty()) {
                return ValidationOutcome.invalid(errors);
            }
            int prio = (raw.prio() != null && raw.prio() >= 1 && raw.prio() <= 5)
                ? raw.prio()
                : SosModels.calculatePriority(raw.cat(), people, injured);
            String normalizedAck = (raw.ackStatus() != null && SosModels.ALLOWED_ACK_STATUSES.contains(raw.ackStatus()))
                ? raw.ackStatus()
                : "NONE";

            List<String> cleanRelay = raw.relayPath() == null ? null : raw.relayPath().stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().substring(0, Math.min(64, s.trim().length())))
                .limit(16)
                .toList();

            List<String> cleanReached = raw.reachedDevices() == null ? null : raw.reachedDevices().stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().substring(0, Math.min(64, s.trim().length())))
                .limit(32)
                .toList();

            ProtocolMessage normalized = new ProtocolMessage(
                SosModels.PROTOCOL_VERSION,
                raw.id().trim(),
                "SOS",
                raw.origin().trim(),
                raw.name() != null ? raw.name().trim() : null,
                raw.ts(),
                raw.ttl() != null ? raw.ttl() : 4,
                prio,
                raw.cat(),
                people,
                injured,
                raw.text().trim(),
                raw.loc(),
                null,
                normalizedAck,
                null,
                (raw.expiresAt() != null && raw.expiresAt() > 0) ? raw.expiresAt() : null,
                cleanRelay,
                cleanReached,
                isNonEmptyString(raw.attachmentKey(), 256) ? raw.attachmentKey().trim() : null,
                isNonEmptyString(raw.voiceAttachmentKey(), 256) ? raw.voiceAttachmentKey().trim() : null,
                raw.syncedByEmail()
            );
            return ValidationOutcome.valid(normalized);
        }

        if ("ACK".equals(raw.type())) {
            if (!isNonEmptyString(raw.ref(), 64)) {
                errors.add("ref must be a non-empty string referencing the SOS id");
            }
            if (raw.ackStatus() == null || !SosModels.ALLOWED_ACK_STATUSES.contains(raw.ackStatus())) {
                errors.add("ackStatus must be one of " + String.join(", ", SosModels.ALLOWED_ACK_STATUSES));
            }
            if (raw.text() != null && raw.text().length() > 1000) {
                errors.add("text must be a string up to 1000 chars");
            }
            if (!errors.isEmpty()) {
                return ValidationOutcome.invalid(errors);
            }
            ProtocolMessage normalized = new ProtocolMessage(
                SosModels.PROTOCOL_VERSION,
                raw.id().trim(),
                "ACK",
                raw.origin().trim(),
                raw.name() != null ? raw.name().trim() : null,
                raw.ts(),
                raw.ttl() != null ? raw.ttl() : 3,
                null,
                null,
                null,
                null,
                raw.text() != null ? raw.text().trim() : null,
                null,
                raw.ref().trim(),
                raw.ackStatus(),
                null,
                null,
                null,
                null,
                null,
                null,
                null
            );
            return ValidationOutcome.valid(normalized);
        }

        errors.add("type must be SOS or ACK for cloud ingestion");
        return ValidationOutcome.invalid(errors);
    }

    private void validateLocation(SosModels.GeoLocation loc, List<String> errors) {
        if (loc == null) return;
        if (loc.lat() == null || !Double.isFinite(loc.lat()) || loc.lat() < -90.0 || loc.lat() > 90.0) {
            errors.add("loc.lat must be a finite number between -90 and 90");
        }
        if (loc.lng() == null || !Double.isFinite(loc.lng()) || loc.lng() < -180.0 || loc.lng() > 180.0) {
            errors.add("loc.lng must be a finite number between -180 and 180");
        }
        if (loc.acc() != null && (!Double.isFinite(loc.acc()) || loc.acc() < 0.0)) {
            errors.add("loc.acc must be a non-negative finite number");
        }
    }

    private boolean isNonEmptyString(String value, int maxLen) {
        return value != null && !value.isBlank() && value.length() <= maxLen;
    }

    public record ValidationOutcome(boolean ok, ProtocolMessage value, List<String> errors) {
        public static ValidationOutcome valid(ProtocolMessage val) {
            return new ValidationOutcome(true, val, List.of());
        }

        public static ValidationOutcome invalid(List<String> errors) {
            return new ValidationOutcome(false, null, errors);
        }
    }
}
