package com.resqnet.cloud.ai;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/v1/ai")
public class AiController {
    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    public record AiAssistRequest(
        String task,
        String text,
        String targetLanguage,
        String provider
    ) {}

    @PostMapping("/assist")
    public Map<String, Object> assist(@RequestBody AiAssistRequest req, Principal principal) {
        String clientKey = principal != null ? principal.getName() : "device";
        return aiService.assist(req.task(), req.text(), req.targetLanguage(), req.provider(), clientKey);
    }

    @PostMapping(value = "/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> transcribe(
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "language", required = false, defaultValue = "en") String language,
        @RequestParam(value = "provider", required = false, defaultValue = "OPENAI") String provider
    ) throws IOException {
        return aiService.transcribeAudio(
            file.getBytes(),
            file.getOriginalFilename(),
            file.getContentType() != null ? file.getContentType() : "audio/mp4",
            language,
            provider
        );
    }

    @GetMapping("/capabilities")
    public Map<String, Object> capabilities() {
        return aiService.capabilities();
    }
}
