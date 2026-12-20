package com.resqnet.cloud.sos;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

public final class SosModels {

    public static final int PROTOCOL_VERSION = 1;
    public static final List<String> ALLOWED_CATEGORIES = List.of(
        "MEDICAL", "TRAPPED", "FIRE", "ACCIDENT", "SECURITY", "SUPPLIES", "OTHER"
    );
    public static final List<String> ALLOWED_ACK_STATUSES = List.of(
        "RESPONDER_ACK", "RESOLVED"
    );

    private static final Map<String, Integer> CATEGORY_BASE_PRIORITY = Map.of(
        "TRAPPED", 5,
        "MEDICAL", 4,
        "FIRE", 4,
        "ACCIDENT", 4,
        "SECURITY", 3,
        "SUPPLIES", 2,
        "OTHER", 2
    );

    private SosModels() {}

    public static int calculatePriority(String cat, int people, int injured) {
        int base = CATEGORY_BASE_PRIORITY.getOrDefault(cat, 2);
        int score = base;
        if (injured >= 1) score += 1;
        if (people >= 5) score += 1;
        return Math.max(1, Math.min(5, score));
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GeoLocation(
        Double lat,
        Double lng,
        Double acc,
        Double alt
    ) {}
}
