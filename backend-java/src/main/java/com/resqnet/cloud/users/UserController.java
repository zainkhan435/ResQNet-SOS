package com.resqnet.cloud.users;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1/users")
public class UserController {
    private final UserProfileRepository profileRepo;
    private final EmergencyCardRepository cardRepo;

    public UserController(UserProfileRepository profileRepo, EmergencyCardRepository cardRepo) {
        this.profileRepo = profileRepo;
        this.cardRepo = cardRepo;
    }

    @PostMapping("/profile")
    public Map<String, Object> upsertProfile(@RequestBody UserProfileEntity req) {
        if (req.getDeviceId() == null || req.getDeviceId().isBlank()) {
            throw new IllegalArgumentException("deviceId is required");
        }
        req.setLastUpdatedMs(System.currentTimeMillis());
        UserProfileEntity saved = profileRepo.save(req);
        return Map.of("ok", true, "profile", saved);
    }

    @GetMapping("/profile/{deviceId}")
    public ResponseEntity<Map<String, Object>> getProfile(@PathVariable String deviceId) {
        return profileRepo.findById(deviceId)
            .map(p -> ResponseEntity.ok(Map.<String, Object>of("ok", true, "profile", p)))
            .orElseGet(() -> ResponseEntity.status(404).body(Map.of("ok", false, "error", "NOT_FOUND")));
    }

    @PostMapping("/emergency-card")
    public Map<String, Object> upsertCard(@RequestBody EmergencyCardEntity card) {
        if (card.getDeviceId() == null || card.getDeviceId().isBlank()) {
            throw new IllegalArgumentException("deviceId is required");
        }
        if (!card.isConsentShareWithResponders()) {
            throw new IllegalArgumentException("Explicit user consent required before cloud backup of medical emergency card");
        }
        card.setUpdatedAtMs(System.currentTimeMillis());
        EmergencyCardEntity saved = cardRepo.save(card);
        return Map.of("ok", true, "card", saved);
    }

    @GetMapping("/emergency-card/{deviceId}")
    public ResponseEntity<Map<String, Object>> getCard(@PathVariable String deviceId) {
        return cardRepo.findById(deviceId)
            .map(c -> ResponseEntity.ok(Map.<String, Object>of("ok", true, "card", c)))
            .orElseGet(() -> ResponseEntity.status(404).body(Map.of("ok", false, "error", "NOT_FOUND")));
    }
}
