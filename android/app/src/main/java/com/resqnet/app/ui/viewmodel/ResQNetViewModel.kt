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

    private val _lastCreatedSosId = MutableStateFlow<String?>(null)
    val lastCreatedSosId: StateFlow<String?> = _lastCreatedSosId.asStateFlow()

    private val _cloudHealthMessage = MutableStateFlow<String?>(null)
    val cloudHealthMessage: StateFlow<String?> = _cloudHealthMessage.asStateFlow()

    private val _isSyncingNow = MutableStateFlow(false)
    val isSyncingNow: StateFlow<Boolean> = _isSyncingNow.asStateFlow()

    fun observeReport(id: String): Flow<SosEntity?> = repo.observeById(id)

    fun selectRole(role: UserRole, completeOnboarding: Boolean = true) {
        prefs.setRole(role, markOnboarded = completeOnboarding)
    }

    fun updateSettings(
        displayName: String,
        autoForward: Boolean,
        ttl: Int,
        autoCloudSync: Boolean,
        cloudApiUrl: String,
        cloudApiKey: String
    ) {
        prefs.updateProfileAndMesh(displayName, autoForward, ttl, autoCloudSync)
        prefs.updateCloudCredentials(cloudApiUrl, cloudApiKey)
    }

    fun captureCurrentLocation(): GeoLocation? =
        LocationHelper.getBestLastKnownLocation(getApplication())

    fun submitSos(
        category: EmergencyCategory,
        description: String,
        peopleCount: Int,
        injuredCount: Int,
        includeLocation: Boolean,
        manualLocation: GeoLocation?,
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
                location = resolvedLoc
            )
            _lastCreatedSosId.value = created.id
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

    fun enqueueBackgroundSync() = repo.triggerManualCloudSync()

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
}
