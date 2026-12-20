package com.resqnet.cloud.observability;

import com.resqnet.cloud.config.AwsProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.cloudwatch.CloudWatchClient;
import software.amazon.awssdk.services.cloudwatch.model.Dimension;
import software.amazon.awssdk.services.cloudwatch.model.MetricDatum;
import software.amazon.awssdk.services.cloudwatch.model.PutMetricDataRequest;
import software.amazon.awssdk.services.cloudwatch.model.StandardUnit;

@Service
public class CloudWatchMetricService {
    private static final Logger log = LoggerFactory.getLogger(CloudWatchMetricService.class);

    private final CloudWatchClient cloudWatchClient;
    private final AwsProperties awsProperties;

    public CloudWatchMetricService(
        ObjectProvider<CloudWatchClient> cloudWatchClientProvider,
        AwsProperties awsProperties
    ) {
        this.cloudWatchClient = cloudWatchClientProvider.getIfAvailable();
        this.awsProperties = awsProperties;
    }

    public void emitMetric(String metricName, double value) {
        if (!awsProperties.enabled() || cloudWatchClient == null) {
            log.debug("CloudWatch metric [{}] = {}", metricName, value);
            return;
        }
        try {
            String ns = (awsProperties.metricNamespace() == null || awsProperties.metricNamespace().isBlank())
                ? "ResQNet/Cloud"
                : awsProperties.metricNamespace();
            cloudWatchClient.putMetricData(PutMetricDataRequest.builder()
                .namespace(ns)
                .metricData(MetricDatum.builder()
                    .metricName(metricName)
                    .value(value)
                    .unit(StandardUnit.COUNT)
                    .dimensions(Dimension.builder().name("Service").value("SpringBootBackend").build())
                    .build())
                .build());
        } catch (Exception ex) {
            log.warn("Failed to emit CloudWatch metric {}: {}", metricName, ex.getMessage());
        }
    }
}
