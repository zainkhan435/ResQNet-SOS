package com.resqnet.cloud.location;

import com.resqnet.cloud.notification.NotificationService;
import com.resqnet.cloud.observability.CloudWatchMetricService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1")
public class LocationController {
    private final DeviceHeartbeatRepository heartbeatRepo;
    private final NotificationService notificationService;
    private final CloudWatchMetricService metrics;

    public LocationController(
        DeviceHeartbeatRepository heartbeatRepo,
        NotificationService notificationService,
        CloudWatchMetricService metrics
    ) {
        this.heartbeatRepo = heartbeatRepo;
        this.notificationService = notificationService;
        this.metrics = metrics;
    }

    @PostMapping("/heartbeats")
    public Map<String, Object> recordHeartbeat(@RequestBody DeviceHeartbeatEntity req) {
        if (req.getDeviceId() == null || req.getDeviceId().isBlank()) {
            throw new IllegalArgumentException("deviceId is required");
        }
        if (req.getLastSeenMs() <= 0) req.setLastSeenMs(System.currentTimeMillis());
        if (req.getReachabilityStatus() == null || req.getReachabilityStatus().isBlank()) {
            req.setReachabilityStatus("ONLINE");
        }
        DeviceHeartbeatEntity saved = heartbeatRepo.save(req);
        if ("MISSING_ALERT".equals(saved.getReachabilityStatus())) {
            metrics.emitMetric("MissingDeviceAlert", 1);
            notificationService.publishMissingDeviceAlert(
                saved.getDeviceId(),
                saved.getDisplayName(),
                saved.getLastLat(),
                saved.getLastLng(),
                saved.getBatteryPercent(),
                saved.getLastSeenMs()
            );
        }
        return Map.of("ok", true, "heartbeat", saved);
    }

    @GetMapping("/heartbeats")
    public Map<String, Object> listHeartbeats(@RequestParam(required = false) String status) {
        List<DeviceHeartbeatEntity> items = (status == null || status.isBlank())
            ? heartbeatRepo.findAll()
            : heartbeatRepo.findByReachabilityStatus(status);
        return Map.of("ok", true, "count", items.size(), "items", items);
    }

    @GetMapping("/map/zones")
    public Map<String, Object> getOfflineMapZones() {
        List<Map<String, Object>> referenceZones = List.of(
            Map.of("id", "shelter-1", "kind", "SHELTER", "name", "District Relief Camp Alpha", "lat", 24.8615, "lng", 67.0099, "radiusMeters", 150),
            Map.of("id", "hospital-1", "kind", "HOSPITAL", "name", "Emergency Trauma Center", "lat", 24.8542, "lng", 67.0168, "radiusMeters", 120),
            Map.of("id", "safe-1", "kind", "SAFE_ZONE", "name", "Elevated Stadium Assembly Point", "lat", 24.8721, "lng", 67.0241, "radiusMeters", 250)
        );
        return Map.of("ok", true, "zones", referenceZones);
    }
}
