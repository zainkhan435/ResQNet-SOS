package com.resqnet.cloud.responder;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "rescue_assignments")
public class RescueAssignmentEntity {
    @Id
    private String sosId;
    private String responderDeviceId;
    private String responderName;
    private String status; // ASSIGNED | EN_ROUTE | ON_SCENE | COMPLETED
    private String note;
    private Double responderLat;
    private Double responderLng;
    private long updatedAtMs;

    public RescueAssignmentEntity() {}

    public String getSosId() { return sosId; }
    public void setSosId(String sosId) { this.sosId = sosId; }
    public String getResponderDeviceId() { return responderDeviceId; }
    public void setResponderDeviceId(String responderDeviceId) { this.responderDeviceId = responderDeviceId; }
    public String getResponderName() { return responderName; }
    public void setResponderName(String responderName) { this.responderName = responderName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Double getResponderLat() { return responderLat; }
    public void setResponderLat(Double responderLat) { this.responderLat = responderLat; }
    public Double getResponderLng() { return responderLng; }
    public void setResponderLng(Double responderLng) { this.responderLng = responderLng; }
    public long getUpdatedAtMs() { return updatedAtMs; }
    public void setUpdatedAtMs(long updatedAtMs) { this.updatedAtMs = updatedAtMs; }
}
