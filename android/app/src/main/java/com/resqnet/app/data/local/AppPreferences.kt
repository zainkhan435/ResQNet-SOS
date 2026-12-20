package com.resqnet.app.data.local

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.resqnet.app.BuildConfig
import com.resqnet.app.domain.model.ProtocolConstants
import com.resqnet.app.domain.model.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class UserSettings(
    val deviceId: String,
    val displayName: String,
    val role: UserRole,
    val onboardingCompleted: Boolean,
    val autoForwardEnabled: Boolean,
    val defaultTtl: Int,
    val autoCloudSyncEnabled: Boolean,
    val bleDiscoveryEnabled: Boolean,
    val bleReceiveAlertsEnabled: Boolean,
    val autoConnectOnBeaconEnabled: Boolean,
    val notificationsEnabled: Boolean,
    val cloudApiUrl: String,
    val cloudApiKey: String,
    val cognitoEmail: String = "",
    val cognitoIdToken: String = "",
    val cognitoUserPoolId: String = "",
    val cognitoClientId: String = "",
    val cognitoRegion: String = "",
    val preferredLanguage: String = "en",
    val disasterModeEnabled: Boolean = false,
    val darkThemeEnabled: Boolean = false,
    val springBootApiUrl: String = "",
    val profilePhotoPath: String = "",
    val lastPresenceRefreshMs: Long = 0L,
    val lastKnownLat: Double? = null,
    val lastKnownLng: Double? = null,
    val lastKnownAccuracy: Float? = null,
    val lastKnownLocAtMs: Long = 0L,
    val rememberSession: Boolean = true,
    val isGuestMode: Boolean = false
) {
    val isSignedIn: Boolean get() = cognitoIdToken.isNotBlank()
    val authMode: String
        get() = when {
            isSignedIn -> "COGNITO"
            isGuestMode -> "GUEST"
            else -> "OFFLINE_FALLBACK"
        }
}

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("resqnet_prefs", Context.MODE_PRIVATE)

    private var ephemeralIdToken: String = ""

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun ensureDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev-${UUID.randomUUID().toString().take(8)}"
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    private fun loadSettings(): UserSettings {
        val defaultName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "ResQNet Unit" }
        return UserSettings(
            deviceId = ensureDeviceId(),
            displayName = prefs.getString(KEY_DISPLAY_NAME, defaultName) ?: defaultName,
            role = UserRole.fromString(prefs.getString(KEY_ROLE, UserRole.CITIZEN.name)),
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING, false),
            autoForwardEnabled = prefs.getBoolean(KEY_AUTO_FORWARD, true),
            defaultTtl = prefs.getInt(KEY_TTL, ProtocolConstants.DEFAULT_TTL)
                .coerceIn(0, ProtocolConstants.MAX_TTL),
            autoCloudSyncEnabled = prefs.getBoolean(KEY_AUTO_CLOUD_SYNC, true),
            bleDiscoveryEnabled = prefs.getBoolean(KEY_BLE_ENABLED, true),
            bleReceiveAlertsEnabled = prefs.getBoolean(KEY_BLE_RECEIVE_ALERTS, true),
            autoConnectOnBeaconEnabled = prefs.getBoolean(KEY_AUTO_CONNECT_BEACON, true),
            notificationsEnabled = prefs.getBoolean(KEY_NOTIF_ENABLED, true),
            cloudApiUrl = prefs.getString(KEY_CLOUD_URL, BuildConfig.DEFAULT_CLOUD_API_URL)
                ?: BuildConfig.DEFAULT_CLOUD_API_URL,
            cloudApiKey = prefs.getString(KEY_CLOUD_KEY, BuildConfig.DEFAULT_CLOUD_API_KEY)
                ?: BuildConfig.DEFAULT_CLOUD_API_KEY,
            cognitoEmail = prefs.getString(KEY_COGNITO_EMAIL, "") ?: "",
            cognitoIdToken = resolveValidToken(),
            cognitoUserPoolId = prefs.getString(KEY_COGNITO_POOL_ID, "") ?: "",
            cognitoClientId = prefs.getString(KEY_COGNITO_CLIENT_ID, "") ?: "",
            cognitoRegion = prefs.getString(KEY_COGNITO_REGION, "") ?: "",
            preferredLanguage = prefs.getString(KEY_PREFERRED_LANG, "en") ?: "en",
            disasterModeEnabled = prefs.getBoolean(KEY_DISASTER_MODE, false),
            darkThemeEnabled = prefs.getBoolean(KEY_DARK_THEME, false),
            springBootApiUrl = prefs.getString(KEY_SPRING_BOOT_URL, "") ?: "",
            profilePhotoPath = prefs.getString(KEY_PROFILE_PHOTO, "") ?: "",
            lastPresenceRefreshMs = prefs.getLong(KEY_PRESENCE_MS, 0L),
            lastKnownLat = if (prefs.contains(KEY_LAST_LAT)) prefs.getFloat(KEY_LAST_LAT, 0f).toDouble() else null,
            lastKnownLng = if (prefs.contains(KEY_LAST_LNG)) prefs.getFloat(KEY_LAST_LNG, 0f).toDouble() else null,
            lastKnownAccuracy = if (prefs.contains(KEY_LAST_ACC)) prefs.getFloat(KEY_LAST_ACC, 0f) else null,
            lastKnownLocAtMs = prefs.getLong(KEY_LAST_LOC_MS, 0L),
            rememberSession = prefs.getBoolean(KEY_REMEMBER_SESSION, true),
            isGuestMode = prefs.getBoolean(KEY_GUEST_MODE, false)
        )
    }

    private fun resolveValidToken(): String {
        val raw = if (ephemeralIdToken.isNotBlank()) ephemeralIdToken else (prefs.getString(KEY_COGNITO_TOKEN, "") ?: "")
        if (raw.isBlank()) return ""
        return if (isJwtExpired(raw)) {
            ephemeralIdToken = ""
            prefs.edit().remove(KEY_COGNITO_TOKEN).putBoolean(KEY_GUEST_MODE, true).apply()
            ""
        } else {
            raw
        }
    }

    private fun isJwtExpired(token: String): Boolean {
        val parts = token.split('.')
        if (parts.size != 3) return false
        return runCatching {
            val payloadBytes = java.util.Base64.getUrlDecoder().decode(parts[1])
            val payloadJson = String(payloadBytes, Charsets.UTF_8)
            val match = Regex(""""exp"\s*:\s*(\d+)""").find(payloadJson) ?: return@runCatching false
            val expSec = match.groupValues[1].toLongOrNull() ?: return@runCatching false
            expSec < (System.currentTimeMillis() / 1000L)
        }.getOrDefault(false)
    }

    fun completeOnboarding(displayName: String? = null, asGuest: Boolean = true) {
        prefs.edit().apply {
            putBoolean(KEY_ONBOARDING, true)
            if (asGuest) putBoolean(KEY_GUEST_MODE, true)
            if (!displayName.isNullOrBlank()) {
                putString(KEY_DISPLAY_NAME, displayName.trim().take(64))
            }
        }.apply()
        _settings.value = loadSettings()
    }

    fun setProfilePhotoPath(path: String) {
        prefs.edit().putString(KEY_PROFILE_PHOTO, path.trim()).apply()
        _settings.value = loadSettings()
    }

    fun recordPresenceRefresh(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_PRESENCE_MS, nowMs).apply()
        _settings.value = loadSettings()
    }

    fun recordLastKnownLocation(lat: Double, lng: Double, accuracy: Float?, atMs: Long) {
        prefs.edit().apply {
            putFloat(KEY_LAST_LAT, lat.toFloat())
            putFloat(KEY_LAST_LNG, lng.toFloat())
            if (accuracy != null) putFloat(KEY_LAST_ACC, accuracy)
            putLong(KEY_LAST_LOC_MS, atMs)
        }.apply()
        _settings.value = loadSettings()
    }

    fun setRole(role: UserRole, markOnboarded: Boolean = true) {
        prefs.edit()
            .putString(KEY_ROLE, role.name)
            .apply {
                if (markOnboarded) putBoolean(KEY_ONBOARDING, true)
            }
            .apply()
        _settings.value = loadSettings()
    }

    fun updateProfileAndMesh(
        displayName: String,
        autoForward: Boolean,
        ttl: Int,
        autoCloudSync: Boolean,
        bleEnabled: Boolean,
        notificationsEnabled: Boolean,
        bleReceiveAlerts: Boolean = _settings.value.bleReceiveAlertsEnabled,
        autoConnectOnBeacon: Boolean = _settings.value.autoConnectOnBeaconEnabled
    ) {
        prefs.edit()
            .putString(KEY_DISPLAY_NAME, displayName.trim().take(64).ifEmpty { "ResQNet Unit" })
            .putBoolean(KEY_AUTO_FORWARD, autoForward)
            .putInt(KEY_TTL, ttl.coerceIn(0, ProtocolConstants.MAX_TTL))
            .putBoolean(KEY_AUTO_CLOUD_SYNC, autoCloudSync)
            .putBoolean(KEY_BLE_ENABLED, bleEnabled)
            .putBoolean(KEY_BLE_RECEIVE_ALERTS, bleReceiveAlerts)
            .putBoolean(KEY_AUTO_CONNECT_BEACON, autoConnectOnBeacon)
            .putBoolean(KEY_NOTIF_ENABLED, notificationsEnabled)
            .apply()
        _settings.value = loadSettings()
    }

    fun updateCloudCredentials(apiUrl: String, apiKey: String) {
        prefs.edit()
            .putString(KEY_CLOUD_URL, apiUrl.trim().trimEnd('/'))
            .putString(KEY_CLOUD_KEY, apiKey.trim())
            .apply()
        _settings.value = loadSettings()
    }

    fun updateCognitoConfig(region: String, userPoolId: String, clientId: String) {
        prefs.edit()
            .putString(KEY_COGNITO_REGION, region.trim())
            .putString(KEY_COGNITO_POOL_ID, userPoolId.trim())
            .putString(KEY_COGNITO_CLIENT_ID, clientId.trim())
            .apply()
        _settings.value = loadSettings()
    }

    fun saveCognitoSession(email: String, idToken: String, rememberSession: Boolean = true) {
        val cleanToken = idToken.trim()
        ephemeralIdToken = if (rememberSession) "" else cleanToken
        prefs.edit().apply {
            putString(KEY_COGNITO_EMAIL, email.trim())
            putBoolean(KEY_REMEMBER_SESSION, rememberSession)
            putBoolean(KEY_GUEST_MODE, false)
            putBoolean(KEY_ONBOARDING, true)
            if (rememberSession) {
                putString(KEY_COGNITO_TOKEN, cleanToken)
            } else {
                remove(KEY_COGNITO_TOKEN)
            }
        }.apply()
        _settings.value = loadSettings()
    }

    fun clearCognitoSession() {
        ephemeralIdToken = ""
        prefs.edit()
            .remove(KEY_COGNITO_TOKEN)
            .putBoolean(KEY_GUEST_MODE, true)
            .apply()
        _settings.value = loadSettings()
    }

    fun setPreferredLanguage(langCode: String) {
        prefs.edit().putString(KEY_PREFERRED_LANG, langCode.trim().lowercase()).apply()
        _settings.value = loadSettings()
    }

    fun setDisasterMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DISASTER_MODE, enabled).apply()
        _settings.value = loadSettings()
    }

    fun setDarkTheme(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, enabled).apply()
        _settings.value = loadSettings()
    }

    fun updateSpringBootUrl(url: String) {
        prefs.edit().putString(KEY_SPRING_BOOT_URL, url.trim().trimEnd('/')).apply()
        _settings.value = loadSettings()
    }

    private companion object {
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_DISPLAY_NAME = "display_name"
        const val KEY_ROLE = "user_role"
        const val KEY_ONBOARDING = "onboarding_done"
        const val KEY_AUTO_FORWARD = "auto_forward"
        const val KEY_TTL = "default_ttl"
        const val KEY_AUTO_CLOUD_SYNC = "auto_cloud_sync"
        const val KEY_BLE_ENABLED = "ble_enabled"
        const val KEY_BLE_RECEIVE_ALERTS = "ble_receive_alerts"
        const val KEY_AUTO_CONNECT_BEACON = "auto_connect_beacon"
        const val KEY_NOTIF_ENABLED = "notifications_enabled"
        const val KEY_CLOUD_URL = "cloud_api_url"
        const val KEY_CLOUD_KEY = "cloud_api_key"
        const val KEY_COGNITO_EMAIL = "cognito_email"
        const val KEY_COGNITO_TOKEN = "cognito_id_token"
        const val KEY_COGNITO_POOL_ID = "cognito_pool_id"
        const val KEY_COGNITO_CLIENT_ID = "cognito_client_id"
        const val KEY_COGNITO_REGION = "cognito_region"
        const val KEY_PREFERRED_LANG = "preferred_lang"
        const val KEY_DISASTER_MODE = "disaster_mode"
        const val KEY_DARK_THEME = "dark_theme"
        const val KEY_SPRING_BOOT_URL = "spring_boot_api_url"
        const val KEY_PROFILE_PHOTO = "profile_photo_path"
        const val KEY_PRESENCE_MS = "last_presence_refresh_ms"
        const val KEY_LAST_LAT = "last_known_lat"
        const val KEY_LAST_LNG = "last_known_lng"
        const val KEY_LAST_ACC = "last_known_acc"
        const val KEY_LAST_LOC_MS = "last_known_loc_ms"
        const val KEY_REMEMBER_SESSION = "remember_session"
        const val KEY_GUEST_MODE = "guest_mode"
    }
}
