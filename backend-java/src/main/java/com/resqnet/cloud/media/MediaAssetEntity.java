package com.resqnet.cloud.media;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "media_assets")
public class MediaAssetEntity {
    @Id
    private String objectKey;
    private String sosId;
    private String mediaType; // IMAGE | VOICE_NOTE
    private String contentType;
    private String sha256;
    private long sizeBytes;
    private int durationSeconds;
    private long createdAtMs;

    public MediaAssetEntity() {}

    public MediaAssetEntity(String objectKey, String sosId, String mediaType, String contentType, String sha256, long sizeBytes, int durationSeconds, long createdAtMs) {
        this.objectKey = objectKey;
        this.sosId = sosId;
        this.mediaType = mediaType;
        this.contentType = contentType;
        this.sha256 = sha256;
        this.sizeBytes = sizeBytes;
        this.durationSeconds = durationSeconds;
        this.createdAtMs = createdAtMs;
    }

    public String getObjectKey() { return objectKey; }
    public String getSosId() { return sosId; }
    public String getMediaType() { return mediaType; }
    public String getContentType() { return contentType; }
    public String getSha256() { return sha256; }
    public long getSizeBytes() { return sizeBytes; }
    public int getDurationSeconds() { return durationSeconds; }
    public long getCreatedAtMs() { return createdAtMs; }
}
