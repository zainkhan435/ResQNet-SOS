package com.resqnet.cloud.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "resqnet.aws")
public record AwsProperties(
    String region,
    String reportsTableName,
    String attachmentsBucketName,
    String alertsTopicArn,
    String cognitoUserPoolId,
    String cognitoClientId,
    String metricNamespace,
    boolean enabled
) {}
