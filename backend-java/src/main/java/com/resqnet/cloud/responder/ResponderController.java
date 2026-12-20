package com.resqnet.cloud.responder;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1/responder")
public class ResponderController {
    private final RescueAssignmentRepository repo;

    public ResponderController(RescueAssignmentRepository repo) {
        this.repo = repo;
    }

    public record ClaimRequest(
        String sosId,
        String responderDeviceId,
        String responderName,
        String status,
        String note,
        Double responderLat,
        Double responderLng
    ) {}

    /**
     * Prevents duplicate rescue dispatches: only one responder claims an active SOS unless COMPLETED or released.
     */
    @PostMapping("/claim")
    @Transactional
    public ResponseEntity<Map<String, Object>> claimSos(@RequestBody ClaimRequest req) {
        if (req.sosId() == null || req.sosId().isBlank() || req.responderDeviceId() == null || req.responderDeviceId().isBlank()) {
            throw new IllegalArgumentException("sosId and responderDeviceId are required");
        }
        var existingOpt = repo.findById(req.sosId());
        if (existingOpt.isPresent()) {
            RescueAssignmentEntity existing = existingOpt.get();
            if (!existing.getResponderDeviceId().equals(req.responderDeviceId())
                && !"COMPLETED".equals(existing.getStatus())) {
                return ResponseEntity.status(409).body(Map.of(
                    "ok", false,
                    "error", "ALREADY_CLAIMED_BY_RESPONDER",
                    "assignedTo", existing.getResponderName() != null ? existing.getResponderName() : existing.getResponderDeviceId(),
                    "status", existing.getStatus()
                ));
            }
        }

        RescueAssignmentEntity entity = existingOpt.orElseGet(RescueAssignmentEntity::new);
        entity.setSosId(req.sosId());
        entity.setResponderDeviceId(req.responderDeviceId());
        entity.setResponderName(req.responderName() != null ? req.responderName() : req.responderDeviceId());
        entity.setStatus(req.status() != null && !req.status().isBlank() ? req.status() : "ASSIGNED");
        entity.setNote(req.note());
        entity.setResponderLat(req.responderLat());
        entity.setResponderLng(req.responderLng());
        entity.setUpdatedAtMs(System.currentTimeMillis());
        RescueAssignmentEntity saved = repo.save(entity);
        return ResponseEntity.ok(Map.of("ok", true, "assignment", saved));
    }

    @GetMapping("/assignments")
    public Map<String, Object> listAssignments() {
        var all = repo.findAll();
        return Map.of("ok", true, "count", all.size(), "items", all);
    }
}
