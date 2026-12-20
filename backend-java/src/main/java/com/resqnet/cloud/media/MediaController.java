package com.resqnet.cloud.media;

import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1")
public class MediaController {
    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    public record PresignUploadRequest(
        String sosId,
        String contentType,
        String mediaType,
        String sha256,
        Long sizeBytes,
        Integer durationSeconds
    ) {}

    @PostMapping({"/attachments/presign", "/media/presign"})
    public Map<String, Object> presignUpload(@RequestBody PresignUploadRequest req) {
        return mediaService.createUploadPresign(
            req.sosId(),
            req.contentType(),
            req.mediaType(),
            req.sha256(),
            req.sizeBytes() != null ? req.sizeBytes() : 0L,
            req.durationSeconds() != null ? req.durationSeconds() : 0
        );
    }

    @GetMapping({"/attachments/presign", "/media/presign"})
    public Map<String, Object> presignDownload(@RequestParam String key) {
        return mediaService.createDownloadPresign(key);
    }

    @GetMapping("/media/{sosId}")
    public Map<String, Object> listMedia(@PathVariable String sosId) {
        var items = mediaService.listBySos(sosId);
        return Map.of("ok", true, "count", items.size(), "items", items);
    }
}
