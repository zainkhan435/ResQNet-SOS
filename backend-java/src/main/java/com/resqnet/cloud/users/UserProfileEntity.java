package com.resqnet.cloud.users;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "user_profiles")
public class UserProfileEntity {
    @Id
    private String deviceId;
    private String displayName;
    private String role; // CITIZEN | RESPONDER
    private String cognitoEmail;
    private String preferredLanguage;
    private String safetyStatus; // UNKNOWN | SAFE | NEEDS_HELP
    private long lastUpdatedMs;

    public UserProfileEntity() {}

    public String getDeviceId() { return deviceId; }
    public void setDeviceId(String deviceId) { this.deviceId = deviceId; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getCognitoEmail() { return cognitoEmail; }
    public void setCognitoEmail(String cognitoEmail) { this.cognitoEmail = cognitoEmail; }
    public String getPreferredLanguage() { return preferredLanguage; }
    public void setPreferredLanguage(String preferredLanguage) { this.preferredLanguage = preferredLanguage; }
    public String getSafetyStatus() { return safetyStatus; }
    public void setSafetyStatus(String safetyStatus) { this.safetyStatus = safetyStatus; }
    public long getLastUpdatedMs() { return lastUpdatedMs; }
    public void setLastUpdatedMs(long lastUpdatedMs) { this.lastUpdatedMs = lastUpdatedMs; }
}
