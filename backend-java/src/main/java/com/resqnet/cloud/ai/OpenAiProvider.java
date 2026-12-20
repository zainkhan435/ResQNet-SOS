package com.resqnet.cloud.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resqnet.cloud.config.AiProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Component
public class OpenAiProvider implements AiProvider {
    private final AiProperties props;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiProvider(AiProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(3, props.timeoutSeconds()) * 1000;
        rf.setConnectTimeout(timeoutMs);
        rf.setReadTimeout(timeoutMs);
        this.restClient = RestClient.builder().requestFactory(rf).build();
    }

    @Override
    public String providerId() {
        return "OPENAI";
    }

    @Override
    public boolean isConfigured() {
        return props.openaiApiKey() != null && !props.openaiApiKey().isBlank();
    }

    @Override
    public String generate(String systemInstruction, String userPrompt) throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("OPENAI_API_KEY not configured on backend");
        }
        String model = (props.openaiModel() == null || props.openaiModel().isBlank()) ? "gpt-4o-mini" : props.openaiModel();
        Map<String, Object> body = Map.of(
            "model", model,
            "temperature", 0.2,
            "max_tokens", 512,
            "messages", List.of(
                Map.of("role", "system", "content", systemInstruction),
                Map.of("role", "user", "content", userPrompt)
            )
        );

        String raw = restClient.post()
            .uri("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer " + props.openaiApiKey().trim())
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .body(String.class);

        JsonNode root = objectMapper.readTree(raw);
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (content.isMissingNode() || content.asText().isBlank()) {
            throw new IllegalStateException("Empty OpenAI response");
        }
        return content.asText().trim();
    }
}
