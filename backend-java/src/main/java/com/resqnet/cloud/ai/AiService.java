package com.resqnet.cloud.ai;

import com.resqnet.cloud.config.AiProperties;
import com.resqnet.cloud.observability.CloudWatchMetricService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class AiService {
    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private static final String SAFETY_SYSTEM_PROMPT =
        "You are ResQNet Emergency AI Assistant. Provide clear, concise, verified first-aid and disaster safety steps. " +
        "Do NOT diagnose medical conditions. Always remind the user that emergency SOS transmission does not wait for AI.";

    private final GeminiAiProvider geminiProvider;
    private final OpenAiProvider openAiProvider;
    private final OfflineRuleFallbackService fallbackService;
    private final AiProperties props;
    private final CloudWatchMetricService metrics;

    private final Map<String, AtomicInteger> dailyUsage = new ConcurrentHashMap<>();

    public AiService(
        GeminiAiProvider geminiProvider,
        OpenAiProvider openAiProvider,
        OfflineRuleFallbackService fallbackService,
        AiProperties props,
        CloudWatchMetricService metrics
    ) {
        this.geminiProvider = geminiProvider;
        this.openAiProvider = openAiProvider;
        this.fallbackService = fallbackService;
        this.props = props;
        this.metrics = metrics;
    }

    public Map<String, Object> assist(String task, String inputText, String targetLanguage, String preferredProvider, String clientKey) {
        String cleanText = inputText == null ? "" : inputText.trim();
        int maxChars = Math.max(200, props.maxInputChars());
        if (cleanText.length() > maxChars) {
            cleanText = cleanText.substring(0, maxChars);
        }

        String dayBucket = LocalDate.now() + ":" + (clientKey == null ? "anon" : clientKey);
        int used = dailyUsage.computeIfAbsent(dayBucket, k -> new AtomicInteger(0)).incrementAndGet();
        if (used > Math.max(10, props.maxDailyRequestsPerClient())) {
            return Map.of(
                "ok", true,
                "provider", "OFFLINE_FALLBACK",
                "suggestedCategory", fallbackService.classify(cleanText),
                "output", fallbackService.guidanceFor(cleanText, targetLanguage),
                "rateLimitedFallback", true
            );
        }

        String prompt = switch (task == null ? "ASSIST" : task.toUpperCase()) {
            case "SUMMARIZE" -> "Summarize this emergency report in 2 actionable bullets for rescue responders:\n" + cleanText;
            case "TRANSLATE" -> "Translate the following emergency message accurately into " +
                (targetLanguage == null || targetLanguage.isBlank() ? "Hindi" : targetLanguage) + ":\n" + cleanText;
            case "CLASSIFY" -> "Classify into MEDICAL, TRAPPED, FIRE, ACCIDENT, SECURITY, SUPPLIES, or OTHER and suggest priority P1-P5:\n" + cleanText;
            case "EXTRACT" -> "Extract affected count, injured count, hazards, and location clues as bullet points:\n" + cleanText;
            default -> "Provide calm, concise disaster response guidance (language: " +
                (targetLanguage == null ? "English" : targetLanguage) + ") for:\n" + cleanText;
        };

        List<AiProvider> chain = "OPENAI".equalsIgnoreCase(preferredProvider)
            ? List.of(openAiProvider, geminiProvider)
            : List.of(geminiProvider, openAiProvider);

        for (AiProvider provider : chain) {
            if (!provider.isConfigured()) continue;
            try {
                String answer = provider.generate(SAFETY_SYSTEM_PROMPT, prompt);
                metrics.emitMetric("AiAssisted", 1);
                return Map.of(
                    "ok", true,
                    "provider", provider.providerId(),
                    "suggestedCategory", fallbackService.classify(cleanText),
                    "output", answer
                );
            } catch (Exception ex) {
                log.warn("AI provider {} failed, trying fallback: {}", provider.providerId(), ex.getMessage());
            }
        }

        return Map.of(
            "ok", true,
            "provider", "OFFLINE_VERIFIED_GUIDANCE",
            "suggestedCategory", fallbackService.classify(cleanText),
            "output", fallbackService.guidanceFor(cleanText, targetLanguage)
        );
    }

    public Map<String, Object> transcribeAudio(
        byte[] audioBytes,
        String filename,
        String mimeType,
        String language,
        String preferredProvider
    ) {
        if (audioBytes == null || audioBytes.length == 0) {
            return Map.of("ok", false, "error", "Audio file is empty");
        }
        if (audioBytes.length > 5 * 1024 * 1024) {
            return Map.of("ok", false, "error", "Audio exceeds 5 MB limit");
        }

        boolean preferGemini = "GEMINI".equalsIgnoreCase(preferredProvider);
        if (preferGemini && geminiProvider.isConfigured()) {
            try {
                String transcript = geminiProvider.transcribeAudio(audioBytes, mimeType, language);
                metrics.emitMetric("AiAudioTranscribed", 1);
                return Map.of(
                    "ok", true,
                    "provider", "GEMINI",
                    "transcript", transcript,
                    "suggestedCategory", fallbackService.classify(transcript)
                );
            } catch (Exception ex) {
                log.warn("Gemini audio transcription failed, trying OpenAI Whisper: {}", ex.getMessage());
            }
        }
        if (openAiProvider.isConfigured()) {
            try {
                String transcript = openAiProvider.transcribeAudio(audioBytes, filename, language);
                metrics.emitMetric("AiAudioTranscribed", 1);
                return Map.of(
                    "ok", true,
                    "provider", "OPENAI_WHISPER",
                    "transcript", transcript,
                    "suggestedCategory", fallbackService.classify(transcript)
                );
            } catch (Exception ex) {
                log.warn("OpenAI Whisper transcription failed: {}", ex.getMessage());
            }
        }
        if (!preferGemini && geminiProvider.isConfigured()) {
            try {
                String transcript = geminiProvider.transcribeAudio(audioBytes, mimeType, language);
                metrics.emitMetric("AiAudioTranscribed", 1);
                return Map.of(
                    "ok", true,
                    "provider", "GEMINI",
                    "transcript", transcript,
                    "suggestedCategory", fallbackService.classify(transcript)
                );
            } catch (Exception ex) {
                log.warn("Gemini audio transcription fallback failed: {}", ex.getMessage());
            }
        }

        return Map.of(
            "ok", true,
            "provider", "OFFLINE_FALLBACK",
            "transcript", "",
            "note", "Audio transcription requires GEMINI_API_KEY or OPENAI_API_KEY on backend. Original .m4a audio remains playable locally and preserved on S3.",
            "bytesReceived", audioBytes.length
        );
    }

    public Map<String, Object> capabilities() {
        return Map.of(
            "ok", true,
            "geminiConfigured", geminiProvider.isConfigured(),
            "openaiConfigured", openAiProvider.isConfigured(),
            "offlineFallbackAvailable", true,
            "supportedLanguages", List.of("en", "hi", "kn", "ta", "te", "ml")
        );
    }
}
