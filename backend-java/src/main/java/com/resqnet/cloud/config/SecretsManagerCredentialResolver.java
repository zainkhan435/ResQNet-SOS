package com.resqnet.cloud.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/**
 * Resolves sensitive backend credentials (GEMINI_API_KEY, OPENAI_API_KEY, RESQNET_API_KEY)
 * from AWS Secrets Manager when RESQNET_SECRETS_NAME is set, falling back transparently
 * to environment variables / application.yml. Zero secrets are ever placed in Android/Flutter.
 */
@Component
public class SecretsManagerCredentialResolver {
    private static final Logger log = LoggerFactory.getLogger(SecretsManagerCredentialResolver.class);

    private final ObjectMapper objectMapper;
    private final Map<String, String> cache = new ConcurrentHashMap<>();
    private volatile boolean loaded = false;

    public SecretsManagerCredentialResolver(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String resolve(String keyName, String fallbackValue) {
        ensureLoaded();
        String fromSecret = cache.get(keyName);
        if (fromSecret != null && !fromSecret.isBlank()) {
            return fromSecret.trim();
        }
        String fromEnv = System.getenv(keyName);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv.trim();
        }
        return fallbackValue == null ? "" : fallbackValue.trim();
    }

    private void ensureLoaded() {
        if (loaded) return;
        synchronized (this) {
            if (loaded) return;
            String secretName = System.getenv("RESQNET_SECRETS_NAME");
            if (secretName != null && !secretName.isBlank()) {
                String regionName = System.getenv().getOrDefault("AWS_REGION", "ap-south-1");
                try (SecretsManagerClient client = SecretsManagerClient.builder()
                    .region(Region.of(regionName))
                    .build()) {
                    String secretJson = client.getSecretValue(
                        GetSecretValueRequest.builder().secretId(secretName.trim()).build()
                    ).secretString();
                    if (secretJson != null && !secretJson.isBlank()) {
                        JsonNode root = objectMapper.readTree(secretJson);
                        root.fields().forEachRemaining(entry -> {
                            if (entry.getValue().isTextual()) {
                                cache.put(entry.getKey(), entry.getValue().asText());
                            }
                        });
                        log.info("Loaded {} secret key(s) from AWS Secrets Manager ({})", cache.size(), secretName);
                    }
                } catch (Exception ex) {
                    log.warn("Could not read AWS Secrets Manager secret '{}'; falling back to env vars: {}", secretName, ex.getMessage());
                }
            }
            loaded = true;
        }
    }
}
