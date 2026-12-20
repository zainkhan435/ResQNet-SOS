package com.resqnet.cloud.notification;

import com.resqnet.cloud.config.AwsProperties;
import com.resqnet.cloud.observability.CloudWatchMetricService;
import com.resqnet.cloud.sos.ProtocolMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final SnsClient snsClient;
    private final AwsProperties awsProperties;
    private final CloudWatchMetricService metrics;
    private final Set<String> publishedKeys = ConcurrentHashMap.newKeySet();

    public NotificationService(
        ObjectProvider<SnsClient> snsClientProvider,
        AwsProperties awsProperties,
        CloudWatchMetricService metrics
    ) {
        this.snsClient = snsClientProvider.getIfAvailable();
        this.awsProperties = awsProperties;
        this.metrics = metrics;
    }

    public boolean publishNewSosAlert(ProtocolMessage sos) {
        if (sos == null || sos.id() == null || !publishedKeys.add("SOS:" + sos.id())) {
            return false;
        }
        String subject = String.format("[ResQNet P%d] %s Emergency Report",
            sos.prio() != null ? sos.prio() : 3,
            sos.cat() != null ? sos.cat() : "OTHER");
        String locSummary = sos.loc() != null
            ? String.format("Location: %.5f, %.5f", sos.loc().lat(), sos.loc().lng())
            : "Location: Unavailable";
        String body = String.join("\n",
            "ResQNet Emergency Alert Synced",
            "ID: " + sos.id(),
            "Category: " + sos.cat() + " | Priority: " + (sos.prio() != null ? sos.prio() : 3) + "/5",
            "Affected: " + (sos.people() != null ? sos.people() : 1) + " | Injured: " + (sos.injured() != null ? sos.injured() : 0),
            "Sender: " + (sos.name() != null ? sos.name() : sos.origin()),
            locSummary,
            "Details: " + sos.text(),
            "ReportedAt: " + Instant.ofEpochMilli(sos.ts() != null ? sos.ts() : System.currentTimeMillis())
        );
        return publishInternal(subject, body, "SnsPublished");
    }

    public boolean publishMissingDeviceAlert(String deviceId, String displayName, Double lat, Double lng, Integer batteryPct, Long lastSeenMs) {
        if (deviceId == null || !publishedKeys.add("MISSING:" + deviceId + ":" + (lastSeenMs != null ? lastSeenMs / 60_000L : 0))) {
            return false;
        }
        String subject = "[ResQNet ALERT] Missing Device Disappearance Detected";
        String locText = (lat != null && lng != null)
            ? String.format("Last Known Location: %.5f, %.5f", lat, lng)
            : "Last Known Location: Unavailable";
        String body = String.join("\n",
            "EMERGENCY: Previously detected ResQNet device is no longer reachable.",
            "Device: " + (displayName != null ? displayName : deviceId) + " (" + deviceId + ")",
            locText,
            "Last Battery: " + (batteryPct != null ? batteryPct + "%" : "Unknown"),
            "Last Seen: " + Instant.ofEpochMilli(lastSeenMs != null ? lastSeenMs : System.currentTimeMillis()),
            "Note: Powered-off devices cannot report live GPS; investigate last known area if safe."
        );
        return publishInternal(subject, body, "MissingDeviceSnsPublished");
    }

    private boolean publishInternal(String subject, String body, String metricName) {
        if (!awsProperties.enabled() || snsClient == null || awsProperties.alertsTopicArn() == null || awsProperties.alertsTopicArn().isBlank()) {
            log.info("SNS skipped (disabled or unconfigured): {}", subject);
            return false;
        }
        try {
            String trimmedSubject = subject.length() > 100 ? subject.substring(0, 100) : subject;
            snsClient.publish(PublishRequest.builder()
                .topicArn(awsProperties.alertsTopicArn())
                .subject(trimmedSubject)
                .message(body)
                .build());
            metrics.emitMetric(metricName, 1);
            return true;
        } catch (Exception ex) {
            log.warn("Failed to publish SNS alert {}: {}", subject, ex.getMessage());
            return false;
        }
    }
}
