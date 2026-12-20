package com.resqnet.cloud.location;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "device_heartbeats")
public class DeviceHeartbeatEntity {
    @Id
    private String deviceId;
    private String displayName;
    private Double lastLat;
    private Double lastLng;
    private Double accuracyMeters;
    private Integer batteryPercent;
    private boolean disasterModeActive;
    private String reachabilityStatus; // ONLINE | OUT_OF_RANGE | MISSING_ALERT
    private long lastSeenMs;

    public DeviceHeartbeatEntity() {}

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public Double getLastLat() { return lastLat; }
    public void setLastLat(Double lastLat) { this.lastLat = lastLat; }
    public Double getLastLng() { return lastLng; }
    public void setLastLng(Double lastLng) { this.lastLng = lastLng; }
    public Double getAccuracyMeters() { return accuracyMeters; }
    public void setAccuracyMeters(Double accuracyMeters) { this.accuracyMeters = accuracyMeters; }
    public Integer getBatteryPercent() { return batteryPercent; }
    public void setBatteryPercent(Integer batteryPercent) { this.batteryPercent = batteryPercent; }
    public boolean isDisasterModeActive() { return disasterModeActive; }
    public void setDisasterModeActive(boolean disasterModeActive) { this.disasterModeActive = disasterModeActive; }
    public String getReachabilityStatus() { return reachabilityStatus; }
    public void setReachabilityStatus(String reachabilityStatus) { this.reachabilityStatus = reachabilityStatus; }
    public long getLastSeenMs() { return lastSeenMs; }
    public void setLastSeenMs(long lastSeenMs) { this.lastSeenMs = lastSeenMs; }
}
