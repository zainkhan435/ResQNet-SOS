package com.resqnet.cloud.sos;

import com.resqnet.cloud.config.AwsProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1")
public class SosController {
    private final SosService sosService;
    private final AwsProperties awsProperties;

    public SosController(SosService sosService, AwsProperties awsProperties) {
        this.sosService = sosService;
        this.awsProperties = awsProperties;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
            "ok", true,
            "service", "resqnet-java-backend",
            "protocolVersion", SosModels.PROTOCOL_VERSION,
            "awsEnabled", awsProperties.enabled(),
            "timestamp", Instant.now().toString()
        );
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of(
            "ok", true,
            "region", awsProperties.region() != null ? awsProperties.region() : "ap-south-1",
            "cognitoUserPoolId", awsProperties.cognitoUserPoolId() != null ? awsProperties.cognitoUserPoolId() : "",
            "cognitoClientId", awsProperties.cognitoClientId() != null ? awsProperties.cognitoClientId() : "",
            "attachmentsEnabled", awsProperties.attachmentsBucketName() != null && !awsProperties.attachmentsBucketName().isBlank(),
            "backendArchitecture", "java-spring-boot"
        );
    }

    @GetMapping(value = "/dashboard", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> dashboard() {
        try {
            Path externalDashboard = Path.of("..", "cloud", "dashboard");
            if (Files.exists(externalDashboard.resolve("index.html"))) {
                String html = Files.readString(externalDashboard.resolve("index.html"), StandardCharsets.UTF_8);
                String css = Files.exists(externalDashboard.resolve("styles.css"))
                    ? Files.readString(externalDashboard.resolve("styles.css"), StandardCharsets.UTF_8) : "";
                String js = Files.exists(externalDashboard.resolve("app.js"))
                    ? Files.readString(externalDashboard.resolve("app.js"), StandardCharsets.UTF_8) : "";
                html = html.replace("<link rel=\"stylesheet\" href=\"styles.css\" />", "<style>\n" + css + "\n</style>")
                    .replace("<script src=\"app.js\"></script>", "<script>\n" + js + "\n</script>");
                return ResponseEntity.ok(html);
            }
            ClassPathResource res = new ClassPathResource("static/dashboard.html");
            if (res.exists()) {
                return ResponseEntity.ok(res.getContentAsString(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
        return ResponseEntity.ok("<html><body><h1>ResQNet Java Operations Backend</h1><p>API healthy at /v1/health</p></body></html>");
    }

    @PostMapping("/sos")
    public ResponseEntity<Map<String, Object>> postSos(
        @RequestBody ProtocolMessage body,
        Authentication auth
    ) {
        var result = sosService.processInbound(body, auth);
        return ResponseEntity.status(result.statusCode()).body(result.body());
    }

    @GetMapping("/sos")
    public Map<String, Object> listSos(
        @RequestParam(required = false) String cat,
        @RequestParam(required = false) String ackStatus,
        @RequestParam(defaultValue = "50") int limit
    ) {
        List<Map<String, Object>> items = sosService.listSos(cat, ackStatus, limit);
        return Map.of("ok", true, "count", items.size(), "items", items);
    }

    @GetMapping("/sos/{id}")
    public ResponseEntity<Map<String, Object>> getSosById(@PathVariable String id) {
        return sosService.getSosById(id)
            .map(item -> ResponseEntity.ok(Map.<String, Object>of("ok", true, "item", item)))
            .orElseGet(() -> ResponseEntity.status(404).body(Map.of("ok", false, "error", "NOT_FOUND", "id", id)));
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return sosService.getStats();
    }
}
