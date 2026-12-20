package com.resqnet.app.flutter

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.resqnet.app.MainActivity
import com.resqnet.app.ai.MultilingualEmergencyCatalog
import com.resqnet.app.ai.OfflineAiEngine
import com.resqnet.app.data.local.EmergencyCardEntity
import com.resqnet.app.data.maps.MbTilesManager
import com.resqnet.app.domain.model.AckStatus
import com.resqnet.app.domain.model.EmergencyCategory
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.UserRole
import com.resqnet.app.ui.viewmodel.ResQNetViewModel
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

interface FlutterMediaActivityHost {
    fun ensureAudioPermission(onResult: (Boolean) -> Unit)
    fun ensureCameraPermission(onResult: (Boolean) -> Unit)
    fun requestAllConnectivityPermissions(onResult: (Boolean) -> Unit)
    fun openSystemSettings(action: String)
    fun launchCameraCapture(onResult: (String?) -> Unit)
    fun launchGalleryPicker(onResult: (String?) -> Unit)
}

/**
 * Bidirectional Platform Channel Bridge connecting the Flutter UI module
 * to ResQNet's preserved Kotlin native offline engine (BLE, Wi-Fi Direct,
 * TCP port 8888, Room DB v5, WorkManager, Media transfer, and Disaster Mode).
 */
class FlutterNativeBridge(
    private val context: Context,
    private val viewModelProvider: () -> ResQNetViewModel?,
    private val mediaHost: FlutterMediaActivityHost? = null
) : MethodChannel.MethodCallHandler {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mbTilesManager = MbTilesManager(context)
    private var eventSink: EventChannel.EventSink? = null
    private var streamJob: Job? = null
    private var pendingDeepLinkTab: Int? = null
    private var pendingDeepLinkSosId: String? = null

    fun pushDeepLink(tabIndex: Int?, sosId: String?) {
        if (tabIndex == null && sosId == null) return
        pendingDeepLinkTab = tabIndex
        pendingDeepLinkSosId = sosId
        startObservingNativeState()
    }

    fun refreshStream() {
        if (eventSink != null) {
            startObservingNativeState()
        }
    }

    fun attachToEngine(engine: FlutterEngine) {
        MethodChannel(engine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
            .setMethodCallHandler(this)

        EventChannel(engine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                    eventSink = events
                    startObservingNativeState()
                }

                override fun onCancel(arguments: Any?) {
                    eventSink = null
                    streamJob?.cancel()
                }
            })
    }

    private fun startObservingNativeState() {
        streamJob?.cancel()
        val vm = viewModelProvider() ?: return
        val coreFlow = combine(
            vm.settings,
            vm.transportState,
            vm.reportsByPriority,
            vm.isOnline
        ) { settings, transport, reports, online ->
            CoreSnapshot(settings, transport, reports, online)
        }
        val messagingFlow = combine(
            vm.allChatMessages ?: flowOf(emptyList()),
            vm.groups ?: flowOf(emptyList()),
            vm.safeCheckIns ?: flowOf(emptyList()),
            vm.mediaTransfers ?: flowOf(emptyList())
        ) { chats, groups, checkIns, transfers ->
            MessagingSnapshot(chats, groups, checkIns, transfers)
        }
        val telemetryFlow = combine(
            vm.heartbeats ?: flowOf(emptyList()),
            vm.emergencyCard ?: flowOf(null),
            vm.locationHistory ?: flowOf(emptyList())
        ) { heartbeats, card, locations ->
            TelemetrySnapshot(heartbeats, card, locations)
        }
        val extraFlow = combine(
            vm.authStatusMessage,
            vm.lastSyncSummary,
            vm.isSyncingNow
        ) { authMsg, syncSummary, syncing ->
            Triple(authMsg, syncSummary, syncing)
        }
        streamJob = scope.launch {
            combine(coreFlow, messagingFlow, telemetryFlow, extraFlow) { core, msg, tel, extra ->
                val settings = core.settings
                val transport = core.transport
                val reports = core.reports
                val online = core.online
                val hasCameraPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                val hasMicPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                buildJsonObject {
                    put("deviceId", settings.deviceId)
                    put("displayName", settings.displayName)
                    put("role", settings.role.name)
                    put("onboardingCompleted", settings.onboardingCompleted)
                    put("isSignedIn", settings.isSignedIn)
                    put("isGuestMode", settings.isGuestMode)
                    put("rememberSession", settings.rememberSession)
                    put("authMode", settings.authMode)
                    put("cognitoEmail", settings.cognitoEmail)
                    put("cognitoConfigured", settings.cloudApiUrl.isNotBlank() || settings.cognitoClientId.isNotBlank())
                    put("profilePhotoPath", settings.profilePhotoPath)
                    put("authStatusMessage", extra.first)
                    put("lastSyncSummary", extra.second)
                    put("isSyncingNow", extra.third)
                    put("lastPresenceRefreshMs", settings.lastPresenceRefreshMs)
                    put("currentLat", settings.lastKnownLat)
                    put("currentLng", settings.lastKnownLng)
                    put("currentLocAcc", settings.lastKnownAccuracy)
                    put("currentLocAtMs", settings.lastKnownLocAtMs)
                    put("disasterModeEnabled", settings.disasterModeEnabled)
                    put("darkThemeEnabled", settings.darkThemeEnabled)
                    put("autoForwardEnabled", settings.autoForwardEnabled)
                    put("autoCloudSyncEnabled", settings.autoCloudSyncEnabled)
                    put("notificationsEnabled", settings.notificationsEnabled)
                    put("preferredLanguage", settings.preferredLanguage)
                    put("cloudApiUrl", settings.cloudApiUrl)
                    put("springBootApiUrl", settings.springBootApiUrl)
                    put("isOnline", online)
                    put("isWifiEnabled", transport.isWifiAdapterEnabled)
                    put("isBluetoothEnabled", transport.isBluetoothEnabled)
                    put("isLocationServiceEnabled", transport.isLocationServiceEnabled)
                    put("hasP2pPermissions", transport.hasP2pPermissions)
                    put("hasBlePermissions", transport.hasBlePermissions)
                    put("hasLocationPermission", transport.hasLocationPermission)
                    put("hasNotificationPermission", transport.hasNotificationPermission)
                    put("hasCameraPermission", hasCameraPerm)
                    put("hasMicPermission", hasMicPerm)
                    put("isBatteryOptimizationIgnored", transport.isBatteryOptimizationIgnored)
                    put("isBleScanning", transport.isBleScanning)
                    put("isBleAdvertising", transport.isBleAdvertising)
                    put("isDiscovering", transport.isDiscovering)
                    put("discoveryStatus", transport.discoveryStatus.name)
                    put("thisDeviceName", transport.thisDeviceName)
                    put("lastTransportError", transport.lastError)
                    put("isGroupFormed", transport.isGroupFormed)
                    put("tcpPeersCount", transport.tcpConnectedPeers.size)
                    put("tcpConnectedPeers", buildJsonArray {
                        transport.tcpConnectedPeers.forEach { p ->
                            add(buildJsonObject {
                                put("socketId", p.socketId)
                                put("remoteIp", p.remoteIp)
                                put("deviceId", p.deviceId)
                                put("displayName", p.displayName)
                                put("connectedAtMs", p.connectedAtMs)
                            })
                        }
                    })
                    put("packetsSent", transport.packetsSent)
                    put("packetsReceived", transport.packetsReceived)
                    put("packetsForwarded", transport.packetsForwarded)
                    put("blePeersCount", transport.blePeers.size)
                    put("bleEmergencyCount", transport.bleDetectedBeacons.size)
                    put("deepLinkTab", pendingDeepLinkTab)
                    put("deepLinkSosId", pendingDeepLinkSosId)
                    put("ownKeyFingerprint", com.resqnet.app.security.OfflineSecurityManager.getOwnKeyTag())
                    put("peerPins", buildJsonArray {
                        com.resqnet.app.security.OfflineSecurityManager.getPinnedPeerSafetyEntries().forEach { pin ->
                            add(buildJsonObject {
                                put("deviceId", pin.deviceId)
                                put("safetyNumber", pin.safetyNumber)
                                put("keyTag", pin.keyTag)
                            })
                        }
                    })
                    put("totalReports", reports.size)
                    put("reports", buildJsonArray {
                        reports.take(50).forEach { r ->
                            add(buildJsonObject {
                                put("id", r.id)
                                put("originDeviceId", r.originDeviceId)
                                put("senderName", r.senderName ?: r.originDeviceId)
                                put("category", r.category.name)
                                put("priority", r.priority)
                                put("description", r.description)
                                put("peopleCount", r.peopleCount)
                                put("injuredCount", r.injuredCount)
                                put("localStatus", r.localStatus.name)
                                put("ackStatus", r.ackStatus.name)
                                put("cloudStatus", r.cloudStatus.name)
                                put("createdAtMs", r.createdAtMs)
                                put("lat", r.latitude)
                                put("lng", r.longitude)
                                put("accuracy", r.locationAccuracy)
                                put("voiceNoteUri", r.voiceNoteUri)
                                put("localAttachmentUri", r.localAttachmentUri)
                                put("claimedByResponderName", r.claimedByResponderName)
                                put("responderClaimStatus", r.responderClaimStatus)
                                put("isMine", r.isMine)
                                put("hopCount", r.hopCount)
                                put("ttl", r.ttl)
                                put("forwardedThroughRelay", r.forwardedThroughRelay)
                                put("notificationState", r.notificationState.name)
                                put("reachedDevices", buildJsonArray {
                                    r.reachedDevicesList().forEach { d -> add(kotlinx.serialization.json.JsonPrimitive(d)) }
                                })
                                put("relayPath", buildJsonArray {
                                    r.relayPathList().forEach { d -> add(kotlinx.serialization.json.JsonPrimitive(d)) }
                                })
                            })
                        }
                    })
                    put("bleBeacons", buildJsonArray {
                        transport.bleDetectedBeacons.forEach { d ->
                            add(buildJsonObject {
                                put("beaconTagHex", d.beaconTagHex)
                                put("deviceAddress", d.deviceAddress)
                                put("senderTag", d.senderTag)
                                put("category", d.category.name)
                                put("priority", d.priority)
                                put("ttl", d.ttl)
                                put("isRelayed", d.isRelayed)
                                put("rssi", d.rssi)
                                put("detectedAtMs", d.detectedAtMs)
                                put("matchedDeviceName", d.matchedDeviceName)
                            })
                        }
                    })
                    put("blePeers", buildJsonArray {
                        transport.blePeers.forEach { p ->
                            add(buildJsonObject {
                                put("deviceName", p.deviceName)
                                put("deviceAddress", p.deviceAddress)
                                put("rssi", p.rssi)
                                put("lastSeenMs", p.lastSeenMs)
                                put("isEmergencyBeacon", p.isEmergencyBeacon)
                                put("senderTag", p.senderTag)
                                put("categoryLabel", p.categoryLabel)
                                put("priority", p.priority)
                                put("beaconTagHex", p.beaconTagHex)
                            })
                        }
                    })
                    put("wifiPeers", buildJsonArray {
                        transport.discoveredPeers.forEach { p ->
                            add(buildJsonObject {
                                put("deviceName", p.deviceName)
                                put("deviceAddress", p.deviceAddress)
                                put("status", p.status)
                                put("statusLabel", p.statusLabel)
                            })
                        }
                    })
                    put("chatMessages", buildJsonArray {
                        msg.chats.takeLast(200).forEach { c ->
                            add(chatMessageJson(c))
                        }
                    })
                    put("groups", buildJsonArray {
                        msg.groups.forEach { g ->
                            add(buildJsonObject {
                                put("groupId", g.groupId)
                                put("groupName", g.groupName)
                                put("createdByDeviceId", g.createdByDeviceId)
                                put("memberIdsCsv", g.memberIdsCsv)
                                put("lastMessagePreview", g.lastMessagePreview)
                                put("lastActivityMs", g.lastActivityMs)
                            })
                        }
                    })
                    put("safeCheckIns", buildJsonArray {
                        msg.checkIns.take(100).forEach { c ->
                            add(chatMessageJson(c))
                        }
                    })
                    put("mediaTransfers", buildJsonArray {
                        msg.transfers.take(100).forEach { t ->
                            val receivedCount = t.receivedChunksCsv
                                .split(",")
                                .count { it.isNotBlank() }
                            add(buildJsonObject {
                                put("mediaId", t.mediaId)
                                put("parentMessageId", t.parentMessageId)
                                put("mediaKind", t.mediaKind)
                                put("mimeType", t.mimeType)
                                put("localPath", t.localPath)
                                put("sha256", t.sha256)
                                put("totalBytes", t.totalBytes)
                                put("chunkSize", t.chunkSize)
                                put("totalChunks", t.totalChunks)
                                put("receivedChunksCount", receivedCount)
                                put("status", t.status)
                                put("updatedAtMs", t.updatedAtMs)
                            })
                        }
                    })
                    put("heartbeats", buildJsonArray {
                        tel.heartbeats.forEach { h ->
                            add(buildJsonObject {
                                put("deviceId", h.deviceId)
                                put("displayName", h.displayName)
                                put("senderTag", h.senderTag)
                                put("rssi", h.rssi)
                                put("lastLat", h.lastLat)
                                put("lastLng", h.lastLng)
                                put("accuracyMeters", h.accuracyMeters)
                                put("batteryPercent", h.batteryPercent)
                                put("disasterModeActive", h.disasterModeActive)
                                put("reachabilityStatus", h.reachabilityStatus)
                                put("safetyStatus", h.safetyStatus)
                                put("lastSeenMs", h.lastSeenMs)
                                put("lastCommsMs", h.lastCommsMs)
                            })
                        }
                    })
                    tel.card?.let { card ->
                        put("emergencyCard", buildJsonObject {
                            put("bloodGroup", card.bloodGroup)
                            put("medicalConditions", card.medicalConditions)
                            put("emergencyContact", card.emergencyContact)
                            put("specialAssistance", card.specialAssistance)
                            put("preferredLanguage", card.preferredLanguage)
                            put("shareConsent", card.shareConsent)
                            put("updatedAtMs", card.updatedAtMs)
                        })
                    }
                    put("locationHistory", buildJsonArray {
                        tel.locations.take(100).forEach { loc ->
                            add(buildJsonObject {
                                put("rowId", loc.rowId)
                                put("deviceId", loc.deviceId)
                                put("lat", loc.lat)
                                put("lng", loc.lng)
                                put("accuracyMeters", loc.accuracyMeters)
                                put("altitude", loc.altitude)
                                put("isLastKnown", loc.isLastKnown)
                                put("recordedAtMs", loc.recordedAtMs)
                            })
                        }
                    })
                }.toString()
            }.collect { payload ->
                eventSink?.success(payload)
            }
        }
    }

    private fun chatMessageJson(c: com.resqnet.app.data.local.ChatMessageEntity) = buildJsonObject {
        put("messageId", c.messageId)
        put("channelType", c.channelType)
        put("conversationId", c.conversationId)
        put("senderDeviceId", c.senderDeviceId)
        put("senderName", c.senderName ?: c.senderDeviceId)
        put("recipientDeviceId", c.recipientDeviceId)
        put("groupId", c.groupId)
        put("contentType", c.contentType)
        put("textBody", c.textBody)
        put("mediaLocalPath", c.mediaLocalPath)
        put("mediaId", c.mediaId)
        put("mediaDurationSec", c.mediaDurationSec)
        put("latitude", c.latitude)
        put("longitude", c.longitude)
        put("accuracyMeters", c.accuracyMeters)
        put("deliveryStatus", c.deliveryStatus)
        put("encrypted", c.encrypted)
        put("isMine", c.isMine)
        put("sentAtMs", c.sentAtMs)
        put("cloudSynced", c.cloudSynced)
    }

    private data class CoreSnapshot(
        val settings: com.resqnet.app.data.local.UserSettings,
        val transport: com.resqnet.app.data.network.MeshTransportState,
        val reports: List<com.resqnet.app.data.local.SosEntity>,
        val online: Boolean
    )

    private data class MessagingSnapshot(
        val chats: List<com.resqnet.app.data.local.ChatMessageEntity>,
        val groups: List<com.resqnet.app.data.local.EmergencyGroupEntity>,
        val checkIns: List<com.resqnet.app.data.local.ChatMessageEntity>,
        val transfers: List<com.resqnet.app.data.local.MediaTransferEntity>
    )

    private data class TelemetrySnapshot(
        val heartbeats: List<com.resqnet.app.data.local.DeviceHeartbeatEntity>,
        val card: com.resqnet.app.data.local.EmergencyCardEntity?,
        val locations: List<com.resqnet.app.data.local.LocationHistoryEntity>
    )

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        val vm = viewModelProvider()
        if (vm == null) {
            result.error("UNAVAILABLE", "ViewModel not attached yet", null)
            return
        }

        when (call.method) {
            "getSnapshot" -> {
                startObservingNativeState()
                result.success(mapOf("ok" to true, "deviceId" to vm.settings.value.deviceId))
            }

            "submitSos" -> {
                val catStr = call.argument<String>("category") ?: "OTHER"
                val category = EmergencyCategory.fromWire(catStr) ?: EmergencyCategory.OTHER
                val desc = call.argument<String>("description") ?: ""
                val people = call.argument<Int>("peopleCount") ?: 1
                val injured = call.argument<Int>("injuredCount") ?: 0
                val prio = call.argument<Int>("priority")
                val includeLoc = call.argument<Boolean>("includeLocation") ?: true
                val photoUri = call.argument<String>("photoUri")
                val voicePath = call.argument<String>("voicePath")
                val voiceDuration = call.argument<Int>("voiceDurationSec") ?: 0
                vm.submitSosExtended(
                    category = category,
                    description = desc,
                    peopleCount = people,
                    injuredCount = injured,
                    priorityOverride = prio,
                    includeLocation = includeLoc,
                    manualLocation = null,
                    localAttachmentUri = photoUri,
                    voiceNotePath = voicePath,
                    voiceNoteDurationSec = voiceDuration
                ) { sosId ->
                    result.success(mapOf("ok" to true, "sosId" to sosId))
                }
            }

            "sendDirectMessage" -> {
                val recipientId = call.argument<String>("recipientId").orEmpty()
                val text = call.argument<String>("text")
                val voicePath = call.argument<String>("voicePath")
                val voiceDuration = call.argument<Int>("voiceDurationSec") ?: 0
                val photoUri = call.argument<String>("photoUri")
                val shareLoc = call.argument<Boolean>("shareLocation") ?: false
                vm.sendDirectMessage(recipientId, text, voicePath, voiceDuration, photoUri, shareLoc) { msgId ->
                    result.success(mapOf("ok" to (msgId != null), "messageId" to msgId))
                }
            }

            "sendGroupMessage" -> {
                val groupId = call.argument<String>("groupId") ?: "resqnet-public-group"
                val groupName = call.argument<String>("groupName") ?: "Disaster Relief Team"
                val text = call.argument<String>("text")
                val voicePath = call.argument<String>("voicePath")
                val voiceDuration = call.argument<Int>("voiceDurationSec") ?: 0
                val photoUri = call.argument<String>("photoUri")
                val shareLoc = call.argument<Boolean>("shareLocation") ?: false
                vm.sendGroupMessage(groupId, groupName, text, voicePath, voiceDuration, photoUri, shareLoc) { msgId ->
                    result.success(mapOf("ok" to (msgId != null), "messageId" to msgId))
                }
            }

            "sendSafeCheckIn" -> {
                val note = call.argument<String>("note") ?: "I AM SAFE"
                vm.sendSafeCheckIn(note) { msgId ->
                    result.success(mapOf("ok" to (msgId != null), "messageId" to msgId))
                }
            }

            "markSosReadAndSilence" -> {
                val sosId = call.argument<String>("sosId").orEmpty()
                vm.markSosReadAndSilence(sosId)
                result.success(true)
            }

            "acknowledgeSos" -> {
                val sosId = call.argument<String>("sosId").orEmpty()
                val note = call.argument<String>("note")
                vm.acknowledgeSos(sosId, note)
                result.success(true)
            }

            "resolveSos" -> {
                val sosId = call.argument<String>("sosId").orEmpty()
                val note = call.argument<String>("note")
                vm.resolveSos(sosId, note)
                result.success(true)
            }

            "claimSos" -> {
                val sosId = call.argument<String>("sosId").orEmpty()
                val status = call.argument<String>("status") ?: "EN_ROUTE"
                val note = call.argument<String>("note")
                vm.claimSosAssignment(sosId, status, note)
                result.success(true)
            }

            "startVoiceRecording" -> {
                val host = mediaHost
                if (host != null) {
                    host.ensureAudioPermission { granted ->
                        if (!granted) {
                            result.success(mapOf("ok" to false, "error" to "Microphone permission denied"))
                        } else {
                            val res = vm.startVoiceRecording()
                            result.success(mapOf("ok" to res.isSuccess, "path" to res.getOrNull(), "error" to res.exceptionOrNull()?.message))
                        }
                    }
                } else {
                    val res = vm.startVoiceRecording()
                    result.success(mapOf("ok" to res.isSuccess, "path" to res.getOrNull(), "error" to res.exceptionOrNull()?.message))
                }
            }

            "requestMediaPermissions" -> {
                val kind = call.argument<String>("kind") ?: "CAMERA"
                val host = mediaHost
                if (host == null) {
                    result.success(mapOf("granted" to false, "error" to "Activity host unavailable"))
                } else if (kind == "AUDIO") {
                    host.ensureAudioPermission { granted -> result.success(mapOf("granted" to granted)) }
                } else {
                    host.ensureCameraPermission { granted -> result.success(mapOf("granted" to granted)) }
                }
            }

            "capturePhoto" -> {
                val host = mediaHost
                if (host == null) {
                    result.success(mapOf("ok" to false, "error" to "Camera host unavailable"))
                } else {
                    host.launchCameraCapture { path ->
                        result.success(mapOf("ok" to (path != null), "path" to path))
                    }
                }
            }

            "pickPhoto" -> {
                val host = mediaHost
                if (host == null) {
                    result.success(mapOf("ok" to false, "error" to "Gallery host unavailable"))
                } else {
                    host.launchGalleryPicker { uriStr ->
                        if (uriStr.isNullOrBlank()) {
                            result.success(mapOf("ok" to false))
                        } else {
                            scope.launch(Dispatchers.IO) {
                                val cachedPath = vm.prepareLocalPhotoFile(uriStr) ?: uriStr
                                scope.launch(Dispatchers.Main.immediate) {
                                    result.success(mapOf("ok" to true, "path" to cachedPath))
                                }
                            }
                        }
                    }
                }
            }

            "stopVoiceRecording" -> {
                val res = vm.stopVoiceRecording()
                val rec = res.getOrNull()
                if (rec != null) {
                    result.success(mapOf(
                        "ok" to true,
                        "path" to rec.filePath,
                        "durationSec" to rec.durationSeconds,
                        "sizeBytes" to rec.sizeBytes,
                        "sha256" to rec.sha256
                    ))
                } else {
                    result.success(mapOf("ok" to false, "error" to res.exceptionOrNull()?.message))
                }
            }

            "playVoiceNote" -> {
                val path = call.argument<String>("path").orEmpty()
                vm.playAudio(path)
                result.success(true)
            }

            "pauseVoiceNote" -> {
                result.success(vm.pauseAudio())
            }

            "resumeVoiceNote" -> {
                result.success(vm.resumeAudio())
            }

            "getAudioStatus" -> {
                result.success(vm.getAudioPlaybackStatus())
            }

            "getRecordingAmplitude" -> {
                result.success(vm.getRecordingAmplitude().toDouble())
            }

            "stopVoiceNote" -> {
                vm.stopAudio()
                result.success(true)
            }

            "sendWifiDirectEmergency" -> {
                val recipientId = call.argument<String>("recipientId")
                val text = call.argument<String>("text").orEmpty()
                val includeLoc = call.argument<Boolean>("includeLocation") ?: true
                vm.sendWifiDirectEmergencyMessage(recipientId, text, includeLoc) { msgId ->
                    result.success(mapOf("ok" to (msgId != null), "messageId" to msgId))
                }
            }

            "markConversationRead" -> {
                val convId = call.argument<String>("conversationId").orEmpty()
                if (convId.isNotEmpty()) vm.markConversationRead(convId)
                result.success(true)
            }

            "completeOnboarding" -> {
                val name = call.argument<String>("displayName")
                val asGuest = call.argument<Boolean>("asGuest") ?: true
                vm.completeOnboarding(name, asGuest = asGuest)
                result.success(true)
            }

            "saveProfilePhoto" -> {
                val path = call.argument<String>("path").orEmpty()
                vm.setProfilePhotoPath(path)
                result.success(true)
            }

            "updateProfileQuick" -> {
                val cur = vm.settings.value
                val name = call.argument<String>("displayName") ?: cur.displayName
                val roleStr = call.argument<String>("role") ?: cur.role.name
                val autoFwd = call.argument<Boolean>("autoForward") ?: cur.autoForwardEnabled
                val ttl = call.argument<Int>("ttl") ?: cur.defaultTtl
                val autoSync = call.argument<Boolean>("autoCloudSync") ?: cur.autoCloudSyncEnabled
                val ble = call.argument<Boolean>("bleEnabled") ?: cur.bleDiscoveryEnabled
                val notif = call.argument<Boolean>("notificationsEnabled") ?: cur.notificationsEnabled
                vm.updateProfileQuick(name, UserRole.fromString(roleStr), autoFwd, ttl, autoSync, ble, notif)
                result.success(true)
            }

            "signUpCognito" -> {
                val email = call.argument<String>("email").orEmpty()
                val pass = call.argument<String>("password").orEmpty()
                val fullName = call.argument<String>("fullName")
                vm.signUpCognito(email, pass, fullName) { ok, msg ->
                    result.success(mapOf("ok" to ok, "message" to msg, "error" to if (ok) null else msg))
                }
            }

            "confirmCognito" -> {
                val email = call.argument<String>("email").orEmpty()
                val code = call.argument<String>("code").orEmpty()
                vm.confirmCognito(email, code) { ok, msg ->
                    result.success(mapOf("ok" to ok, "message" to msg, "error" to if (ok) null else msg))
                }
            }

            "signInCognito" -> {
                val email = call.argument<String>("email").orEmpty()
                val pass = call.argument<String>("password").orEmpty()
                val remember = call.argument<Boolean>("rememberSession") ?: true
                vm.signInCognito(email, pass, remember) { ok, msg ->
                    result.success(mapOf("ok" to ok, "message" to msg, "error" to if (ok) null else msg))
                }
            }

            "forgotPasswordCognito" -> {
                val email = call.argument<String>("email").orEmpty()
                vm.forgotPasswordCognito(email) { ok, msg ->
                    result.success(mapOf("ok" to ok, "message" to msg, "error" to if (ok) null else msg))
                }
            }

            "confirmForgotPasswordCognito" -> {
                val email = call.argument<String>("email").orEmpty()
                val code = call.argument<String>("code").orEmpty()
                val newPassword = call.argument<String>("newPassword").orEmpty()
                vm.confirmForgotPasswordCognito(email, code, newPassword) { ok, msg ->
                    result.success(mapOf("ok" to ok, "message" to msg, "error" to if (ok) null else msg))
                }
            }

            "signOutCognito" -> {
                vm.signOutCognito()
                result.success(true)
            }

            "requestAllConnectivityPermissions" -> {
                val host = mediaHost
                if (host == null) {
                    result.success(false)
                } else {
                    host.requestAllConnectivityPermissions { granted -> result.success(granted) }
                }
            }

            "openWifiSettings" -> {
                mediaHost?.openSystemSettings(Settings.ACTION_WIFI_SETTINGS)
                result.success(true)
            }

            "openBluetoothSettings" -> {
                mediaHost?.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
                result.success(true)
            }

            "openLocationSettings" -> {
                mediaHost?.openSystemSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                result.success(true)
            }

            "openBatterySettings" -> {
                vm.openBatteryOptimizationSettings()
                result.success(true)
            }

            "disconnectPeer" -> {
                vm.disconnectPeer()
                result.success(true)
            }

            "refreshLocationNow" -> {
                val loc = vm.refreshLocationNow()
                if (loc != null) {
                    result.success(mapOf("ok" to true, "lat" to loc.lat, "lng" to loc.lng, "acc" to loc.acc))
                } else {
                    result.success(mapOf("ok" to false))
                }
            }

            "refreshPresenceNow" -> {
                vm.refreshPresenceNow()
                result.success(true)
            }

            "transcribeVoiceNote" -> {
                val path = call.argument<String>("path").orEmpty()
                val lang = call.argument<String>("language") ?: vm.settings.value.preferredLanguage
                vm.transcribeVoiceNote(path, lang) { resp -> result.success(resp) }
            }

            "consumeDeepLink" -> {
                pendingDeepLinkTab = null
                pendingDeepLinkSosId = null
                startObservingNativeState()
                result.success(true)
            }

            "setDisasterMode" -> {
                val enabled = call.argument<Boolean>("enabled") ?: false
                vm.setDisasterMode(enabled)
                result.success(true)
            }

            "setPreferredLanguage" -> {
                val lang = call.argument<String>("lang") ?: "en"
                vm.setPreferredLanguage(lang)
                result.success(true)
            }

            "setDarkTheme" -> {
                val dark = call.argument<Boolean>("dark") ?: false
                vm.setDarkTheme(dark)
                result.success(true)
            }

            "setRole" -> {
                val roleStr = call.argument<String>("role") ?: "CITIZEN"
                vm.selectRole(UserRole.fromString(roleStr), completeOnboarding = true)
                result.success(true)
            }

            "saveEmergencyCard" -> {
                val card = EmergencyCardEntity(
                    deviceId = vm.settings.value.deviceId,
                    bloodGroup = call.argument<String>("bloodGroup") ?: "",
                    medicalConditions = call.argument<String>("medicalConditions") ?: "",
                    emergencyContact = call.argument<String>("emergencyContact") ?: "",
                    specialAssistance = call.argument<String>("specialAssistance") ?: "",
                    preferredLanguage = call.argument<String>("preferredLanguage") ?: "en",
                    shareConsent = call.argument<Boolean>("shareConsent") ?: false
                )
                vm.saveEmergencyCard(card)
                result.success(true)
            }

            "askAiAssistant" -> {
                val task = call.argument<String>("task") ?: "ASSIST"
                val text = call.argument<String>("text").orEmpty()
                val lang = call.argument<String>("targetLanguage") ?: vm.settings.value.preferredLanguage
                val provider = call.argument<String>("provider") ?: "GEMINI"
                vm.askHybridAi(task, text, lang, provider) { resp ->
                    result.success(resp)
                }
            }

            "discoverPeers" -> {
                vm.startPeerDiscovery()
                result.success(true)
            }

            "connectToPeer" -> {
                val addr = call.argument<String>("address").orEmpty()
                vm.connectToPeer(addr)
                result.success(true)
            }

            "syncCloudNow" -> {
                vm.syncNow()
                result.success(true)
            }

            "setSpringBootApiUrl" -> {
                val url = call.argument<String>("url").orEmpty().trim()
                vm.updateSpringBootUrl(url)
                result.success(true)
            }

            "clearPeerPin" -> {
                val peerId = call.argument<String>("peerDeviceId").orEmpty().trim()
                if (peerId.isNotEmpty()) {
                    com.resqnet.app.security.OfflineSecurityManager.clearPeerSession(peerId, removePin = true)
                    startObservingNativeState()
                }
                result.success(true)
            }

            "listOfflineMapRegions" -> {
                scope.launch(Dispatchers.IO) {
                    val regions = mbTilesManager.listRegions().map { r ->
                        mapOf(
                            "regionId" to r.regionId,
                            "name" to r.name,
                            "bounds" to r.bounds,
                            "minZoom" to r.minZoom,
                            "maxZoom" to r.maxZoom,
                            "tileCount" to r.tileCount,
                            "sizeBytes" to r.sizeBytes,
                            "updatedAtMs" to r.updatedAtMs,
                            "isStale" to r.isStale
                        )
                    }
                    scope.launch(Dispatchers.Main.immediate) { result.success(regions) }
                }
            }

            "getMbTilesTile" -> {
                val regionId = call.argument<String>("regionId")
                val z = call.argument<Int>("z") ?: 0
                val x = call.argument<Int>("x") ?: 0
                val y = call.argument<Int>("y") ?: 0
                scope.launch(Dispatchers.IO) {
                    val bytes = if (!regionId.isNullOrBlank()) {
                        mbTilesManager.readTile(regionId, z, x, y)
                    } else {
                        mbTilesManager.readAnyTile(z, x, y)
                    }
                    scope.launch(Dispatchers.Main.immediate) { result.success(bytes) }
                }
            }

            "downloadOfflineMapRegion" -> {
                val name = call.argument<String>("name") ?: "Local Sector"
                val minLat = call.argument<Double>("minLat") ?: 24.84
                val minLng = call.argument<Double>("minLng") ?: 66.98
                val maxLat = call.argument<Double>("maxLat") ?: 24.88
                val maxLng = call.argument<Double>("maxLng") ?: 67.03
                val minZoom = call.argument<Int>("minZoom") ?: 13
                val maxZoom = call.argument<Int>("maxZoom") ?: 14
                scope.launch(Dispatchers.IO) {
                    val res = mbTilesManager.downloadRegionPack(name, minLat, minLng, maxLat, maxLng, minZoom, maxZoom)
                    scope.launch(Dispatchers.Main.immediate) {
                        val region = res.getOrNull()
                        if (region != null) {
                            result.success(
                                mapOf(
                                    "ok" to true,
                                    "regionId" to region.regionId,
                                    "name" to region.name,
                                    "tileCount" to region.tileCount,
                                    "sizeBytes" to region.sizeBytes,
                                    "updatedAtMs" to region.updatedAtMs,
                                    "isStale" to region.isStale
                                )
                            )
                        } else {
                            result.success(mapOf("ok" to false, "error" to (res.exceptionOrNull()?.message ?: "Download failed")))
                        }
                    }
                }
            }

            "seedOfflineMapDemoPack" -> {
                val lat = call.argument<Double>("lat") ?: 24.8607
                val lng = call.argument<Double>("lng") ?: 67.0011
                scope.launch(Dispatchers.IO) {
                    val res = mbTilesManager.seedCoordinateGridPack(lat, lng)
                    scope.launch(Dispatchers.Main.immediate) {
                        val region = res.getOrNull()
                        if (region != null) {
                            result.success(
                                mapOf(
                                    "ok" to true,
                                    "regionId" to region.regionId,
                                    "name" to region.name,
                                    "tileCount" to region.tileCount,
                                    "sizeBytes" to region.sizeBytes,
                                    "updatedAtMs" to region.updatedAtMs,
                                    "isStale" to region.isStale
                                )
                            )
                        } else {
                            result.success(mapOf("ok" to false, "error" to res.exceptionOrNull()?.message))
                        }
                    }
                }
            }

            "switchToComposeUi" -> {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(intent)
                result.success(true)
            }

            else -> result.notImplemented()
        }
    }

    companion object {
        const val METHOD_CHANNEL = "com.resqnet.app/native_bridge"
        const val EVENT_CHANNEL = "com.resqnet.app/native_events"
        const val ENGINE_ID = "resqnet_flutter_engine"
    }
}
