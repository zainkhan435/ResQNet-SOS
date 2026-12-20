package com.resqnet.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.resqnet.app.ResQNetApplication
import com.resqnet.app.data.local.PeerEventEntity
import com.resqnet.app.data.local.SosEntity
import com.resqnet.app.data.local.UserSettings
import com.resqnet.app.data.network.MeshTransportState
import com.resqnet.app.data.remote.CloudHealthResponse
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.UserRole
import com.resqnet.app.util.BatteryAndGeoHelper
import com.resqnet.app.util.LocationHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ResQNetViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as ResQNetApplication).container
    private val repo = container.repository
    private val prefs = container.preferences
    private val cognito = container.cognitoAuthClient

    val settings: StateFlow<UserSettings> = prefs.settings
    val transportState: StateFlow<MeshTransportState> = repo.transportState
    val isOnline: StateFlow<Boolean> = container.connectivityObserver.isOnline
    val lastSyncSummary: StateFlow<String> = repo.lastSyncSummary

    val reportsByPriority: StateFlow<List<SosEntity>> = repo.observeAllByPriority()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reportsByNewest: StateFlow<List<SosEntity>> = repo.observeAllByNewest()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentEvents: StateFlow<List<PeerEventEntity>> = repo.observeRecentEvents(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val incomingAlerts = repo.incomingSosAlerts

    private val _cloudHealthMessage = MutableStateFlow<String?>(null)
    val cloudHealthMessage: StateFlow<String?> = _cloudHealthMessage.asStateFlow()

    private val _authStatusMessage = MutableStateFlow<String?>(null)
    val authStatusMessage: StateFlow<String?> = _authStatusMessage.asStateFlow()

    private val _isSyncingNow = MutableStateFlow(false)
    val isSyncingNow: StateFlow<Boolean> = _isSyncingNow.asStateFlow()

    fun observeReport(id: String): Flow<SosEntity?> = repo.observeById(id)

    fun refreshEnvironmentState() {
        container.meshController.refreshEnvironmentState()
    }

    fun selectRole(role: UserRole, completeOnboarding: Boolean = true) {
        prefs.setRole(role, markOnboarded = completeOnboarding)
    }

    fun updateSettings(
        displayName: String,
        autoForward: Boolean,
        ttl: Int,
        autoCloudSync: Boolean,
        bleEnabled: Boolean,
        notificationsEnabled: Boolean,
        bleReceiveAlerts: Boolean,
        autoConnectOnBeacon: Boolean,
        cloudApiUrl: String,
        cloudApiKey: String
    ) {
        prefs.updateProfileAndMesh(
            displayName = displayName,
            autoForward = autoForward,
            ttl = ttl,
            autoCloudSync = autoCloudSync,
            bleEnabled = bleEnabled,
            notificationsEnabled = notificationsEnabled,
            bleReceiveAlerts = bleReceiveAlerts,
            autoConnectOnBeacon = autoConnectOnBeacon
        )
        prefs.updateCloudCredentials(cloudApiUrl, cloudApiKey)
        if (!bleEnabled) {
            container.meshController.bleManager.stopAll()
        } else {
            container.meshController.bleManager.startBackgroundMonitoring()
        }
        viewModelScope.launch { repo.syncActiveEmergencyBeacons() }
    }

    fun toggleRelayParticipation(enabled: Boolean) {
        val cur = settings.value
        prefs.updateProfileAndMesh(
            displayName = cur.displayName,
            autoForward = enabled,
            ttl = cur.defaultTtl,
            autoCloudSync = cur.autoCloudSyncEnabled,
            bleEnabled = cur.bleDiscoveryEnabled,
            notificationsEnabled = cur.notificationsEnabled,
            bleReceiveAlerts = cur.bleReceiveAlertsEnabled,
            autoConnectOnBeacon = cur.autoConnectOnBeaconEnabled
        )
        viewModelScope.launch { repo.syncActiveEmergencyBeacons() }
    }

    fun toggleBleDiscovery(enabled: Boolean) {
        val cur = settings.value
        prefs.updateProfileAndMesh(
            displayName = cur.displayName,
            autoForward = cur.autoForwardEnabled,
            ttl = cur.defaultTtl,
            autoCloudSync = cur.autoCloudSyncEnabled,
            bleEnabled = enabled,
            notificationsEnabled = cur.notificationsEnabled,
            bleReceiveAlerts = cur.bleReceiveAlertsEnabled,
            autoConnectOnBeacon = cur.autoConnectOnBeaconEnabled
        )
        if (!enabled) {
            container.meshController.bleManager.stopAll()
        } else {
            container.meshController.bleManager.startBackgroundMonitoring()
        }
        viewModelScope.launch { repo.syncActiveEmergencyBeacons() }
    }

    fun triggerReceiveFromBeaconAlert() {
        container.meshController.triggerReceiveAfterNotificationTap()
    }

    suspend fun resolveReadableAddress(lat: Double, lng: Double): String? =
        BatteryAndGeoHelper.resolveReadableAddress(getApplication(), lat, lng)

    fun openBatteryOptimizationSettings() {
        BatteryAndGeoHelper.openBatteryOptimizationSettings(getApplication())
    }

    fun captureCurrentLocation(): GeoLocation? {
        val loc = LocationHelper.getBestLastKnownLocation(getApplication())
        if (loc != null) {
            prefs.recordLastKnownLocation(loc.lat, loc.lng, loc.acc, System.currentTimeMillis())
        }
        return loc
    }

    fun refreshLocationNow(): GeoLocation? = captureCurrentLocation()

    fun completeOnboarding(displayName: String?, asGuest: Boolean = true) {
        prefs.completeOnboarding(displayName, asGuest = asGuest)
    }

    fun setProfilePhotoPath(path: String) {
        prefs.setProfilePhotoPath(path)
    }

    fun updateProfileQuick(
        displayName: String,
        role: UserRole,
        autoForward: Boolean,
        ttl: Int,
        autoCloudSync: Boolean,
        bleEnabled: Boolean,
        notificationsEnabled: Boolean
    ) {
        prefs.setRole(role, markOnboarded = true)
        prefs.updateProfileAndMesh(
            displayName = displayName,
            autoForward = autoForward,
            ttl = ttl,
            autoCloudSync = autoCloudSync,
            bleEnabled = bleEnabled,
            notificationsEnabled = notificationsEnabled
        )
        if (!bleEnabled) {
            container.meshController.bleManager.stopAll()
        } else {
            container.meshController.bleManager.startBackgroundMonitoring()
        }
        viewModelScope.launch { repo.syncActiveEmergencyBeacons() }
    }

    fun submitSos(
        category: EmergencyCategory,
        description: String,
        peopleCount: Int,
        injuredCount: Int,
        priorityOverride: Int?,
        includeLocation: Boolean,
        manualLocation: GeoLocation?,
        localAttachmentUri: String?,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val resolvedLoc = if (includeLocation) {
                manualLocation ?: captureCurrentLocation()
            } else {
                null
            }
            val created = repo.createAndSendSos(
                category = category,
                description = description,
                peopleCount = peopleCount,
                injuredCount = injuredCount,
                location = resolvedLoc,
                priorityOverride = priorityOverride,
                localAttachmentUri = localAttachmentUri
            )
            onCreated(created.id)
        }
    }

    fun acknowledgeSos(sosId: String, note: String?) {
        viewModelScope.launch {
            repo.sendAcknowledgement(sosId, AckStatus.RESPONDER_ACK, note)
        }
    }

    fun resolveSos(sosId: String, note: String?) {
        viewModelScope.launch {
            repo.sendAcknowledgement(sosId, AckStatus.RESOLVED, note)
        }
    }

    fun startPeerDiscovery() = repo.startPeerDiscovery()
    fun refreshPeers() = repo.refreshPeers()
    fun stopPeerDiscovery() = repo.stopPeerDiscovery()
    fun connectToPeer(address: String, preferGroupOwner: Boolean = false) =
        repo.connectToPeer(address, preferGroupOwner)
    fun disconnectPeer() = repo.disconnectPeer()
    fun refreshP2pConnection() = repo.refreshP2pConnection()

    fun syncNow() {
        viewModelScope.launch {
            _isSyncingNow.value = true
            try {
                repo.syncPendingReportsToCloud()
            } finally {
                _isSyncingNow.value = false
            }
        }
    }

    fun testCloudHealth() {
        viewModelScope.launch {
            val url = settings.value.cloudApiUrl
            val res: Result<CloudHealthResponse> = container.cloudApiClient.checkHealth(url)
            _cloudHealthMessage.value = res.fold(
                onSuccess = { "Healthy (${it.service ?: "resqnet"} v${it.protocolVersion ?: 1})" },
                onFailure = { "Health check failed: ${it.message}" }
            )
        }
    }

    private suspend fun ensureCognitoConfig(): Pair<String, String>? {
        val cur = settings.value
        if (cur.cognitoClientId.isNotBlank() && cur.cognitoRegion.isNotBlank()) {
            return cur.cognitoRegion to cur.cognitoClientId
        }
        val cfgRes = cognito.fetchPublicConfig(cur.cloudApiUrl)
        val cfg = cfgRes.getOrElse {
            _authStatusMessage.value = "Could not load Cognito config: ${it.message}"
            return null
        }
        if (cfg.cognitoClientId.isBlank()) {
            _authStatusMessage.value = "Cognito User Pool not configured on backend yet"
            return null
        }
        prefs.updateCognitoConfig(cfg.region, cfg.cognitoUserPoolId, cfg.cognitoClientId)
        return cfg.region to cfg.cognitoClientId
    }

    fun signUpCognito(
        email: String,
        password: String,
        fullName: String? = null,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val cleanName = fullName?.trim().takeUnless { it.isNullOrBlank() } ?: settings.value.displayName
            val (region, clientId) = ensureCognitoConfig() ?: run {
                val msg = _authStatusMessage.value ?: "Cloud authentication unavailable offline"
                onResult?.invoke(false, msg)
                return@launch
            }
            val res = cognito.signUp(region, clientId, email, password, cleanName)
            res.fold(
                onSuccess = { msg ->
                    if (!fullName.isNullOrBlank()) {
                        prefs.updateProfileAndMesh(
                            displayName = cleanName,
                            autoForward = settings.value.autoForwardEnabled,
                            ttl = settings.value.defaultTtl,
                            autoCloudSync = settings.value.autoCloudSyncEnabled,
                            bleEnabled = settings.value.bleDiscoveryEnabled,
                            notificationsEnabled = settings.value.notificationsEnabled
                        )
                    }
                    _authStatusMessage.value = msg
                    onResult?.invoke(true, msg)
                },
                onFailure = { err ->
                    val msg = "Sign up failed: ${err.message ?: "Network unavailable"}"
                    _authStatusMessage.value = msg
                    onResult?.invoke(false, msg)
                }
            )
        }
    }

    fun confirmCognito(
        email: String,
        code: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val (region, clientId) = ensureCognitoConfig() ?: run {
                val msg = _authStatusMessage.value ?: "Cloud authentication unavailable offline"
                onResult?.invoke(false, msg)
                return@launch
            }
            val res = cognito.confirmSignUp(region, clientId, email, code)
            res.fold(
                onSuccess = { msg ->
                    _authStatusMessage.value = msg
                    onResult?.invoke(true, msg)
                },
                onFailure = { err ->
                    val msg = "Confirmation failed: ${err.message ?: "Network unavailable"}"
                    _authStatusMessage.value = msg
                    onResult?.invoke(false, msg)
                }
            )
        }
    }

    fun signInCognito(
        email: String,
        password: String,
        rememberSession: Boolean = true,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val (region, clientId) = ensureCognitoConfig() ?: run {
                val msg = _authStatusMessage.value ?: "Cloud authentication unavailable offline"
                onResult?.invoke(false, msg)
                return@launch
            }
            val res = cognito.signIn(region, clientId, email, password)
            res.fold(
                onSuccess = { idToken ->
                    prefs.saveCognitoSession(email, idToken, rememberSession = rememberSession)
                    val msg = "Signed in as ${email.trim()}"
                    _authStatusMessage.value = msg
                    onResult?.invoke(true, msg)
                },
                onFailure = { err ->
                    val msg = "Sign in failed: ${err.message ?: "Check credentials and internet connection"}"
                    _authStatusMessage.value = msg
                    onResult?.invoke(false, msg)
                }
            )
        }
    }

    fun forgotPasswordCognito(
        email: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val (region, clientId) = ensureCognitoConfig() ?: run {
                val msg = _authStatusMessage.value ?: "Password reset requires internet connection"
                onResult?.invoke(false, msg)
                return@launch
            }
            val res = cognito.forgotPassword(region, clientId, email)
            res.fold(
                onSuccess = { msg ->
                    _authStatusMessage.value = msg
                    onResult?.invoke(true, msg)
                },
                onFailure = { err ->
                    val msg = "Reset request failed: ${err.message ?: "Network unavailable"}"
                    _authStatusMessage.value = msg
                    onResult?.invoke(false, msg)
                }
            )
        }
    }

    fun confirmForgotPasswordCognito(
        email: String,
        code: String,
        newPassword: String,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val (region, clientId) = ensureCognitoConfig() ?: run {
                val msg = _authStatusMessage.value ?: "Password reset requires internet connection"
                onResult?.invoke(false, msg)
                return@launch
            }
            val res = cognito.confirmForgotPassword(region, clientId, email, code, newPassword)
            res.fold(
                onSuccess = { msg ->
                    _authStatusMessage.value = msg
                    onResult?.invoke(true, msg)
                },
                onFailure = { err ->
                    val msg = "Password update failed: ${err.message ?: "Network unavailable"}"
                    _authStatusMessage.value = msg
                    onResult?.invoke(false, msg)
                }
            )
        }
    }

    fun signOutCognito() {
        prefs.clearCognitoSession()
        _authStatusMessage.value = "Signed out to Guest Mode (local records & offline SOS preserved)"
    }

    fun createSyntheticDrill() {
        viewModelScope.launch {
            repo.insertSyntheticDrillSos()
        }
    }

    fun clearSyntheticDrills() {
        viewModelScope.launch {
            repo.clearSyntheticDrills()
        }
    }

    // --- Extended Platform Capabilities (Voice, Photo, Chat, Disaster Mode, Check-in, Responder Claim, AI) ---

    val groups = repo.observeGroups()
    val safeCheckIns = repo.observeSafeCheckIns()
    val allChatMessages = repo.observeAllChatMessages()
    val mediaTransfers = repo.observeAllMediaTransfers()
    val heartbeats = repo.observeHeartbeats()
    val emergencyCard = repo.observeEmergencyCard()
    val locationHistory = repo.observeLocationHistory()

    fun observeConversation(peerDeviceId: String) = repo.observeConversation(peerDeviceId)
    fun observeGroupMessages(groupId: String) = repo.observeGroupMessages(groupId)

    fun submitSosExtended(
        category: EmergencyCategory,
        description: String,
        peopleCount: Int,
        injuredCount: Int,
        priorityOverride: Int?,
        includeLocation: Boolean,
        manualLocation: GeoLocation?,
        localAttachmentUri: String?,
        voiceNotePath: String?,
        voiceNoteDurationSec: Int,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val resolvedLoc = if (includeLocation) manualLocation ?: captureCurrentLocation() else null
            val created = repo.createAndSendSos(
                category = category,
                description = description,
                peopleCount = peopleCount,
                injuredCount = injuredCount,
                location = resolvedLoc,
                priorityOverride = priorityOverride,
                localAttachmentUri = localAttachmentUri,
                voiceNotePath = voiceNotePath,
                voiceNoteDurationSec = voiceNoteDurationSec
            )
            onCreated(created.id)
        }
    }

    fun markSosReadAndSilence(sosId: String) {
        viewModelScope.launch { repo.markSosReadAndSilence(sosId) }
    }

    fun sendDirectMessage(
        recipientId: String,
        text: String?,
        voicePath: String?,
        voiceDurationSec: Int,
        photoUri: String?,
        shareLocation: Boolean,
        onDone: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val loc = if (shareLocation) captureCurrentLocation() else null
            val saved = repo.sendDirectMessage(recipientId, text, voicePath, voiceDurationSec, photoUri, loc)
            onDone(saved?.messageId)
        }
    }

    fun sendGroupMessage(
        groupId: String,
        groupName: String,
        text: String?,
        voicePath: String?,
        voiceDurationSec: Int,
        photoUri: String?,
        shareLocation: Boolean,
        onDone: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val loc = if (shareLocation) captureCurrentLocation() else null
            val saved = repo.sendGroupMessage(groupId, groupName, text, voicePath, voiceDurationSec, photoUri, loc)
            onDone(saved?.messageId)
        }
    }

    fun sendWifiDirectEmergencyMessage(
        recipientId: String?,
        text: String,
        includeLocation: Boolean,
        onDone: (String?) -> Unit
    ) {
        viewModelScope.launch {
            val loc = if (includeLocation) captureCurrentLocation() else null
            val saved = repo.sendWifiDirectEmergencyMessage(recipientId, text, loc)
            onDone(saved?.messageId)
        }
    }

    fun markConversationRead(conversationId: String) {
        viewModelScope.launch { repo.markConversationRead(conversationId) }
    }

    fun refreshPresenceNow() {
        viewModelScope.launch {
            container.meshController.refreshEnvironmentState()
            container.meshController.discoverPeers()
            val loc = captureCurrentLocation()
            val bat = LocationHelper.getBatteryPercentage(getApplication())
            repo.broadcastHeartbeat(loc, bat)
            repo.retryPendingOutboundOverTcp()
            repo.checkMissingDevices()
            prefs.recordPresenceRefresh()
        }
    }

    fun sendSafeCheckIn(note: String, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            val saved = repo.sendSafeCheckIn(note, captureCurrentLocation())
            onDone(saved?.messageId)
        }
    }

    fun claimSosAssignment(sosId: String, status: String, note: String?) {
        viewModelScope.launch { repo.claimSosAssignment(sosId, status, note) }
    }

    fun startVoiceRecording() = repo.mediaManager.startVoiceRecording()
    fun stopVoiceRecording() = repo.mediaManager.stopVoiceRecording()
    fun playAudio(path: String) = repo.mediaManager.playAudio(path)
    fun pauseAudio() = repo.mediaManager.pauseAudio()
    fun resumeAudio() = repo.mediaManager.resumeAudio()
    fun stopAudio() = repo.mediaManager.stopAudio()
    fun getAudioPlaybackStatus() = repo.mediaManager.getPlaybackStatus()
    fun getRecordingAmplitude() = repo.mediaManager.getRecordingAmplitudeNormalized()
    fun prepareLocalPhotoFile(uriOrPath: String): String? =
        repo.mediaManager.prepareCompressedPhoto(uriOrPath).getOrNull()?.absolutePath

    fun setDisasterMode(enabled: Boolean) {
        prefs.setDisasterMode(enabled)
        if (enabled) {
            viewModelScope.launch {
                val loc = captureCurrentLocation()
                val bat = LocationHelper.getBatteryPercentage(getApplication())
                repo.broadcastHeartbeat(loc, bat)
            }
        }
    }

    fun setPreferredLanguage(langCode: String) = prefs.setPreferredLanguage(langCode)
    fun setDarkTheme(dark: Boolean) = prefs.setDarkTheme(dark)
    fun updateSpringBootUrl(url: String) = prefs.updateSpringBootUrl(url)

    fun saveEmergencyCard(card: com.resqnet.app.data.local.EmergencyCardEntity) {
        viewModelScope.launch { repo.saveEmergencyCard(card) }
    }

    fun askHybridAi(
        task: String,
        text: String,
        targetLang: String,
        provider: String,
        onResult: (Map<String, Any>) -> Unit
    ) {
        viewModelScope.launch {
            val url = settings.value.springBootApiUrl.ifBlank { settings.value.cloudApiUrl }
            val online = isOnline.value && url.isNotBlank()
            if (online) {
                val res = container.cloudApiClient.requestAiAssist(
                    baseUrl = url,
                    apiKey = settings.value.cloudApiKey,
                    requestBody = com.resqnet.app.data.remote.AiAssistRequestBody(task, text, targetLang, provider)
                )
                val cloudAns = res.getOrNull()
                if (cloudAns != null && cloudAns.ok && cloudAns.output.isNotBlank()) {
                    onResult(mapOf(
                        "ok" to true,
                        "provider" to cloudAns.provider,
                        "suggestedCategory" to cloudAns.suggestedCategory,
                        "output" to cloudAns.output
                    ))
                    return@launch
                }
            }
            val offline = com.resqnet.app.ai.OfflineAiEngine.analyzeOffline(text, targetLang)
            onResult(mapOf(
                "ok" to true,
                "provider" to offline.sourceLabel,
                "suggestedCategory" to offline.suggestedCategory.name,
                "output" to offline.advice
            ))
        }
    }

    fun transcribeVoiceNote(
        filePath: String,
        language: String,
        onResult: (Map<String, Any>) -> Unit
    ) {
        viewModelScope.launch {
            val url = settings.value.springBootApiUrl.ifBlank { settings.value.cloudApiUrl }
            val online = isOnline.value && url.isNotBlank()
            if (online) {
                val res = container.cloudApiClient.transcribeAudioFile(
                    baseUrl = url,
                    apiKey = settings.value.cloudApiKey,
                    filePath = filePath,
                    language = language,
                    provider = "GEMINI"
                )
                val tr = res.getOrNull()
                if (tr != null && tr.ok && tr.transcript.isNotBlank()) {
                    onResult(mapOf(
                        "ok" to true,
                        "provider" to tr.provider,
                        "transcript" to tr.transcript,
                        "suggestedCategory" to tr.suggestedCategory
                    ))
                    return@launch
                }
            }
            onResult(mapOf(
                "ok" to false,
                "provider" to "OFFLINE",
                "transcript" to "",
                "note" to "Live audio transcription requires internet + Spring Boot backend; local .m4a audio remains playable offline."
            ))
        }
    }
}
