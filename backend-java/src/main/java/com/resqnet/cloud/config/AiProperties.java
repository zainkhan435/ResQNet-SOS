package com.resqnet.cloud.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "resqnet.ai")
public record AiProperties(
    String geminiApiKey,
    String geminiModel,
    String openaiApiKey,
    String openaiModel,
    int timeoutSeconds,
    int maxDailyRequestsPerClient,
    int maxInputChars
) {}
