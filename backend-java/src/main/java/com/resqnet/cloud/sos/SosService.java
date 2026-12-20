package com.resqnet.cloud.sos;

import com.resqnet.cloud.notification.NotificationService;
import com.resqnet.cloud.observability.CloudWatchMetricService;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class SosService {
    private final ProtocolValidator validator;
    private final SosRepository repository;
    private final NotificationService notificationService;
    private final CloudWatchMetricService metrics;

    public SosService(
        ProtocolValidator validator,
        SosRepository repository,
        NotificationService notificationService,
        CloudWatchMetricService metrics
    ) {
        this.validator = validator;
        this.repository = repository;
        this.notificationService = notificationService;
        this.metrics = metrics;
    }

    public SosRepository.IngestResult processInbound(ProtocolMessage raw, Authentication auth) {
        var validation = validator.validate(raw);
        if (!validation.ok()) {
            metrics.emitMetric("ValidationError", 1);
            return new SosRepository.IngestResult(400, Map.of(
                "ok", false,
                "error", "VALIDATION_ERROR",
                "details", validation.errors()
            ));
        }

        ProtocolMessage msg = validation.value();
        String email = extractEmail(auth);
        if (email != null && "SOS".equals(msg.type())) {
            msg = msg.withSyncedByEmail(email);
        }

        if ("SOS".equals(msg.type())) {
            var res = repository.ingestSos(msg, false, notificationService::publishNewSosAlert);
            String status = String.valueOf(res.body().get("status"));
            metrics.emitMetric("CREATED".equals(status) ? "SosCreated" : "SosDuplicateIgnored", 1);
            return res;
        } else {
            var ackRes = repository.applyAck(msg);
            if (!"ACK_RECORDED_PENDING_SOS".equals(ackRes.body().get("status"))) {
                metrics.emitMetric("AckApplied", 1);
            }
            return new SosRepository.IngestResult(ackRes.statusCode(), ackRes.body());
        }
    }

    public List<Map<String, Object>> listSos(String cat, String ackStatus, int limit) {
        return repository.listSos(cat, ackStatus, limit);
    }

    public Optional<Map<String, Object>> getSosById(String id) {
        return repository.getSosById(id);
    }

    public Map<String, Object> getStats() {
        return repository.getStats();
    }

    private String extractEmail(Authentication auth) {
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            String email = jwt.getClaimAsString("email");
            return email != null ? email : jwt.getClaimAsString("cognito:username");
        }
        return null;
    }
}
