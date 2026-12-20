package com.resqnet.cloud.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resqnet.cloud.config.AiProperties;
import com.resqnet.cloud.config.SecretsManagerCredentialResolver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.List;
import java.util.Map;

@Component
public class GeminiAiProvider implements AiProvider {
    private final AiProperties props;
    private final ObjectMapper objectMapper;
    private final SecretsManagerCredentialResolver secretsResolver;
    private final RestClient restClient;

    @Autowired
    public GeminiAiProvider(AiProperties props, ObjectMapper objectMapper, SecretsManagerCredentialResolver secretsResolver) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.secretsResolver = secretsResolver;
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(3, props.timeoutSeconds()) * 1000;
        rf.setConnectTimeout(timeoutMs);
        rf.setReadTimeout(timeoutMs);
        this.restClient = RestClient.builder().requestFactory(rf).build();
    }

    private String apiKey() {
        return secretsResolver.resolve("GEMINI_API_KEY", props.geminiApiKey());
    }

    @Override
    public String providerId() {
        return "GEMINI";
    }

    @Override
    public boolean isConfigured() {
        return !apiKey().isBlank();
    }

    @Override
    public String generate(String systemInstruction, String userPrompt) throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("GEMINI_API_KEY not configured on backend");
        }
        String model = (props.geminiModel() == null || props.geminiModel().isBlank()) ? "gemini-3.5-flash-lite" : props.geminiModel();
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey();

        Map<String, Object> body = Map.of(
            "systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))),
            "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt)))),
            "generationConfig", Map.of("temperature", 0.2, "maxOutputTokens", 512)
        );

        String raw = restClient.post()
            .uri(url)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .body(String.class);

        JsonNode root = objectMapper.readTree(raw);
        JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        if (textNode.isMissingNode() || textNode.asText().isBlank()) {
            throw new IllegalStateException("Empty Gemini response");
        }
        return textNode.asText().trim();
    }

    public String transcribeAudio(byte[] audioBytes, String mimeType, String language) throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("GEMINI_API_KEY not configured on backend");
        }
        String model = (props.geminiModel() == null || props.geminiModel().isBlank()) ? "gemini-3.5-flash-lite" : props.geminiModel();
        String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey();
        String safeMime = (mimeType == null || mimeType.isBlank()) ? "audio/mp4" : mimeType;
        String prompt = "Transcribe this emergency voice note verbatim" +
            ((language != null && !language.isBlank()) ? " (expected language: " + language + ")" : "") +
            ". Output only the transcript.";

        Map<String, Object> body = Map.of(
            "contents", List.of(Map.of(
                "role", "user",
                "parts", List.of(
                    Map.of("text", prompt),
                    Map.of("inlineData", Map.of(
                        "mimeType", safeMime,
                        "data", Base64.getEncoder().encodeToString(audioBytes)
                    ))
                )
            )),
            "generationConfig", Map.of("temperature", 0.0, "maxOutputTokens", 512)
        );
        String raw = restClient.post()
            .uri(url)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .body(String.class);
        JsonNode root = objectMapper.readTree(raw);
        JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        if (textNode.isMissingNode() || textNode.asText().isBlank()) {
            throw new IllegalStateException("Empty Gemini transcription response");
        }
        return textNode.asText().trim();
    }
}
