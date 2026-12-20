package com.resqnet.cloud.messaging;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "synced_messages")
public class SyncedMessageEntity {
    @Id
    private String messageId;
    private String channelType; // DIRECT | GROUP | CHECKIN
    private String conversationId;
    private String senderDeviceId;
    private String senderName;
    private String recipientDeviceId;
    private String groupId;
    private String contentType; // TEXT | VOICE | IMAGE | LOCATION | SAFE_CHECKIN
    private String bodyText;
    private String mediaKey;
    private Double lat;
    private Double lng;
    private long sentAtMs;

    public SyncedMessageEntity() {}

    public String getMessageId() { return messageId; }
    public void setMessageId(String messageId) { this.messageId = messageId; }
    public String getChannelType() { return channelType; }
    public void setChannelType(String channelType) { this.channelType = channelType; }
    public String getConversationId() { return conversationId; }
    public void setConversationId(String conversationId) { this.conversationId = conversationId; }
    public String getSenderDeviceId() { return senderDeviceId; }
    public void setSenderDeviceId(String senderDeviceId) { this.senderDeviceId = senderDeviceId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getRecipientDeviceId() { return recipientDeviceId; }
    public void setRecipientDeviceId(String recipientDeviceId) { this.recipientDeviceId = recipientDeviceId; }
    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public String getBodyText() { return bodyText; }
    public void setBodyText(String bodyText) { this.bodyText = bodyText; }
    public String getMediaKey() { return mediaKey; }
    public void setMediaKey(String mediaKey) { this.mediaKey = mediaKey; }
    public Double getLat() { return lat; }
    public void setLat(Double lat) { this.lat = lat; }
    public Double getLng() { return lng; }
    public void setLng(Double lng) { this.lng = lng; }
    public long getSentAtMs() { return sentAtMs; }
    public void setSentAtMs(long sentAtMs) { this.sentAtMs = sentAtMs; }
}
