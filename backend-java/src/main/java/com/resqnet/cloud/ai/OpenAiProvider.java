package com.resqnet.cloud.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resqnet.cloud.config.AiProperties;
import com.resqnet.cloud.config.SecretsManagerCredentialResolver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Component
public class OpenAiProvider implements AiProvider {
    private final AiProperties props;
    private final ObjectMapper objectMapper;
    private final SecretsManagerCredentialResolver secretsResolver;
    private final RestClient restClient;

    @Autowired
    public OpenAiProvider(AiProperties props, ObjectMapper objectMapper, SecretsManagerCredentialResolver secretsResolver) {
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
        return secretsResolver.resolve("OPENAI_API_KEY", props.openaiApiKey());
    }

    @Override
    public String providerId() {
        return "OPENAI";
    }

    @Override
    public boolean isConfigured() {
        return !apiKey().isBlank();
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
            .header("Authorization", "Bearer " + apiKey())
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

    public String transcribeAudio(byte[] audioBytes, String filename, String language) throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("OPENAI_API_KEY not configured on backend");
        }
        String safeName = (filename == null || filename.isBlank()) ? "voice.m4a" : filename;
        ByteArrayResource fileResource = new ByteArrayResource(audioBytes) {
            @Override
            public String getFilename() {
                return safeName;
            }
        };
        MultiValueMap<String, Object> multipart = new LinkedMultiValueMap<>();
        multipart.add("file", fileResource);
        multipart.add("model", "whisper-1");
        if (language != null && !language.isBlank()) {
            multipart.add("language", language.trim());
        }
        String raw = restClient.post()
            .uri("https://api.openai.com/v1/audio/transcriptions")
            .header("Authorization", "Bearer " + apiKey())
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .body(multipart)
            .retrieve()
            .body(String.class);
        JsonNode root = objectMapper.readTree(raw);
        String text = root.path("text").asText("").trim();
        if (text.isBlank()) {
            throw new IllegalStateException("Empty Whisper transcription response");
        }
        return text;
    }
}
