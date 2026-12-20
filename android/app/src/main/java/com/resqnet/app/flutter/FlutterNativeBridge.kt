package com.resqnet.app.flutter

import android.content.Context
import android.content.Intent
import com.resqnet.app.MainActivity
import com.resqnet.app.ai.MultilingualEmergencyCatalog
import com.resqnet.app.ai.OfflineAiEngine
import com.resqnet.app.data.local.EmergencyCardEntity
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
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Bidirectional Platform Channel Bridge connecting the Flutter UI module
 * to ResQNet's preserved Kotlin native offline engine (BLE, Wi-Fi Direct,
 * TCP port 8888, Room DB v5, WorkManager, Media transfer, and Disaster Mode).
 */
class FlutterNativeBridge(
    private val context: Context,
    private val viewModelProvider: () -> ResQNetViewModel?
) : MethodChannel.MethodCallHandler {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var eventSink: EventChannel.EventSink? = null
    private var streamJob: Job? = null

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
        streamJob = scope.launch {
            combine(
                vm.settings,
                vm.transportState,
                vm.reportsByPriority,
                vm.isOnline
            ) { settings, transport, reports, online ->
                buildJsonObject {
                    put("deviceId", settings.deviceId)
                    put("displayName", settings.displayName)
                    put("role", settings.role.name)
                    put("disasterModeEnabled", settings.disasterModeEnabled)
                    put("darkThemeEnabled", settings.darkThemeEnabled)
                    put("preferredLanguage", settings.preferredLanguage)
                    put("cloudApiUrl", settings.cloudApiUrl)
                    put("springBootApiUrl", settings.springBootApiUrl)
                    put("isOnline", online)
                    put("isWifiEnabled", transport.isWifiAdapterEnabled)
                    put("isBluetoothEnabled", transport.isBluetoothEnabled)
                    put("isBleScanning", transport.isBleScanning)
                    put("isBleAdvertising", transport.isBleAdvertising)
                    put("isGroupFormed", transport.isGroupFormed)
                    put("tcpPeersCount", transport.tcpConnectedPeers.size)
                    put("blePeersCount", transport.blePeers.size)
                    put("bleEmergencyCount", transport.bleDetectedBeacons.size)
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
                            })
                        }
                    })
                }.toString()
            }.collect { payload ->
                eventSink?.success(payload)
            }
        }
    }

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
                val res = vm.startVoiceRecording()
                result.success(mapOf("ok" to res.isSuccess, "path" to res.getOrNull(), "error" to res.exceptionOrNull()?.message))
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

            "stopVoiceNote" -> {
                vm.stopAudio()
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
