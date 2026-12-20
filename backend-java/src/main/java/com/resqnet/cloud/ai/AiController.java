package com.resqnet.cloud.ai;

import org.springframework.web.bind.annotation.*;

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

    @GetMapping("/capabilities")
    public Map<String, Object> capabilities() {
        return aiService.capabilities();
    }
}
