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
    val cloudApiUrl: String,
    val cloudApiKey: String
)

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("resqnet_prefs", Context.MODE_PRIVATE)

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
            cloudApiUrl = prefs.getString(KEY_CLOUD_URL, BuildConfig.DEFAULT_CLOUD_API_URL)
                ?: BuildConfig.DEFAULT_CLOUD_API_URL,
            cloudApiKey = prefs.getString(KEY_CLOUD_KEY, BuildConfig.DEFAULT_CLOUD_API_KEY)
                ?: BuildConfig.DEFAULT_CLOUD_API_KEY
        )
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

    fun setOnboardingCompleted(done: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING, done).apply()
        _settings.value = loadSettings()
    }

    fun updateProfileAndMesh(
        displayName: String,
        autoForward: Boolean,
        ttl: Int,
        autoCloudSync: Boolean
    ) {
        prefs.edit()
            .putString(KEY_DISPLAY_NAME, displayName.trim().take(64).ifEmpty { "ResQNet Unit" })
            .putBoolean(KEY_AUTO_FORWARD, autoForward)
            .putInt(KEY_TTL, ttl.coerceIn(0, ProtocolConstants.MAX_TTL))
            .putBoolean(KEY_AUTO_CLOUD_SYNC, autoCloudSync)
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

    private companion object {
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_DISPLAY_NAME = "display_name"
        const val KEY_ROLE = "user_role"
        const val KEY_ONBOARDING = "onboarding_done"
        const val KEY_AUTO_FORWARD = "auto_forward"
        const val KEY_TTL = "default_ttl"
        const val KEY_AUTO_CLOUD_SYNC = "auto_cloud_sync"
        const val KEY_CLOUD_URL = "cloud_api_url"
        const val KEY_CLOUD_KEY = "cloud_api_key"
    }
}
