package com.resqnet.cloud.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "resqnet.security")
public record SecurityProperties(
    String apiKey,
    boolean requireApiKey,
    String allowedOrigin
) {}
