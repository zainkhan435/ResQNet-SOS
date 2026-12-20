package com.resqnet.cloud.media;

import com.resqnet.cloud.config.AwsProperties;
import com.resqnet.cloud.observability.CloudWatchMetricService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class MediaService {
    private final S3Presigner s3Presigner;
    private final AwsProperties awsProperties;
    private final MediaAssetRepository repository;
    private final CloudWatchMetricService metrics;

    public MediaService(
        ObjectProvider<S3Presigner> presignerProvider,
        AwsProperties awsProperties,
        MediaAssetRepository repository,
        CloudWatchMetricService metrics
    ) {
        this.s3Presigner = presignerProvider.getIfAvailable();
        this.awsProperties = awsProperties;
        this.repository = repository;
        this.metrics = metrics;
    }

    public Map<String, Object> createUploadPresign(
        String sosId,
        String contentType,
        String mediaType,
        String sha256,
        long sizeBytes,
        int durationSeconds
    ) {
        String cleanId = sosId == null ? "" : sosId.replaceAll("[^a-zA-Z0-9_-]", "");
        if (cleanId.isEmpty()) {
            throw new IllegalArgumentException("sosId is required");
        }
        String cleanCt = (contentType == null || contentType.isBlank()) ? "image/jpeg" : contentType.trim();
        String ext = switch (cleanCt) {
            case "image/png" -> "png";
            case "audio/mp4", "audio/m4a", "audio/aac" -> "m4a";
            case "audio/ogg", "audio/opus" -> "ogg";
            default -> "jpg";
        };
        String folder = cleanCt.startsWith("audio/") ? "voice-notes" : "attachments";
        String objectKey = folder + "/" + cleanId + "-" + System.currentTimeMillis() + "." + ext;

        String uploadUrl = "";
        if (awsProperties.enabled() && s3Presigner != null && awsProperties.attachmentsBucketName() != null && !awsProperties.attachmentsBucketName().isBlank()) {
            var putReq = PutObjectRequest.builder()
                .bucket(awsProperties.attachmentsBucketName())
                .key(objectKey)
                .contentType(cleanCt)
                .build();
            var presignReq = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(5))
                .putObjectRequest(putReq)
                .build();
            uploadUrl = s3Presigner.presignPutObject(presignReq).url().toString();
        } else {
            uploadUrl = "https://mock-s3.local/" + objectKey;
        }

        repository.save(new MediaAssetEntity(
            objectKey,
            cleanId,
            mediaType != null && !mediaType.isBlank() ? mediaType : (cleanCt.startsWith("audio/") ? "VOICE_NOTE" : "IMAGE"),
            cleanCt,
            sha256,
            sizeBytes,
            durationSeconds,
            System.currentTimeMillis()
        ));
        metrics.emitMetric("AttachmentPresigned", 1);

        return Map.of(
            "ok", true,
            "objectKey", objectKey,
            "uploadUrl", uploadUrl,
            "expiresInSeconds", 300
        );
    }

    public Map<String, Object> createDownloadPresign(String key) {
        if (key == null || (!key.startsWith("attachments/") && !key.startsWith("voice-notes/")) || key.contains("..")) {
            throw new IllegalArgumentException("Invalid S3 attachment key");
        }
        String downloadUrl = "";
        if (awsProperties.enabled() && s3Presigner != null && awsProperties.attachmentsBucketName() != null && !awsProperties.attachmentsBucketName().isBlank()) {
            var getReq = GetObjectRequest.builder()
                .bucket(awsProperties.attachmentsBucketName())
                .key(key)
                .build();
            var presignReq = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(15))
                .getObjectRequest(getReq)
                .build();
            downloadUrl = s3Presigner.presignGetObject(presignReq).url().toString();
        } else {
            downloadUrl = "https://mock-s3.local/" + key;
        }
        return Map.of(
            "ok", true,
            "objectKey", key,
            "downloadUrl", downloadUrl,
            "expiresInSeconds", 900
        );
    }

    public List<MediaAssetEntity> listBySos(String sosId) {
        return repository.findBySosIdOrderByCreatedAtMsDesc(sosId);
    }
}
