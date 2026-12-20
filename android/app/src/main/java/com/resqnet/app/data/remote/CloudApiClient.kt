package com.resqnet.app.data.remote

import com.resqnet.app.domain.model.ProtocolCodec
import com.resqnet.app.domain.model.ProtocolMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

@Serializable
data class CloudApiUploadResponse(
    val ok: Boolean = false,
    val status: String? = null,
    val id: String? = null,
    val snsPublished: Boolean? = null,
    val error: String? = null
)

@Serializable
data class CloudHealthResponse(
    val ok: Boolean = false,
    val service: String? = null,
    val protocolVersion: Int? = null,
    val timestamp: String? = null
)

@Serializable
data class PresignUploadResponse(
    val ok: Boolean = false,
    val objectKey: String = "",
    val uploadUrl: String = ""
)

@Serializable
data class AiAssistRequestBody(
    val task: String,
    val text: String,
    val targetLanguage: String = "en",
    val provider: String = "GEMINI"
)

@Serializable
data class AiAssistResponse(
    val ok: Boolean = false,
    val provider: String = "",
    val suggestedCategory: String = "OTHER",
    val output: String = ""
)

@Serializable
data class AudioTranscribeResponse(
    val ok: Boolean = false,
    val provider: String = "",
    val transcript: String = "",
    val suggestedCategory: String = "OTHER",
    val note: String? = null
)

@Serializable
data class CheckInBody(
    val id: String,
    val deviceId: String,
    val displayName: String,
    val note: String,
    val lat: Double? = null,
    val lng: Double? = null,
    val ts: Long
)

@Serializable
data class HeartbeatBody(
    val deviceId: String,
    val displayName: String,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val accuracyMeters: Float? = null,
    val batteryPercent: Int? = null,
    val disasterModeActive: Boolean = false,
    val reachabilityStatus: String = "ONLINE",
    val lastSeenMs: Long
)

@Serializable
data class ResponderClaimBody(
    val sosId: String,
    val responderDeviceId: String,
    val responderName: String,
    val status: String,
    val note: String? = null
)

@Serializable
data class SyncBatchMessageBody(
    val messageId: String,
    val channelType: String,
    val conversationId: String,
    val senderDeviceId: String,
    val senderName: String? = null,
    val recipientDeviceId: String? = null,
    val groupId: String? = null,
    val contentType: String = "TEXT",
    val textBody: String? = null,
    val mediaId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val encrypted: Boolean = false,
    val sentAtMs: Long = 0L
)

@Serializable
data class SyncBatchHeartbeatBody(
    val deviceId: String,
    val displayName: String,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val accuracyMeters: Float? = null,
    val batteryPercent: Int? = null,
    val disasterModeActive: Boolean = false,
    val reachabilityStatus: String = "ONLINE",
    val safetyStatus: String = "UNKNOWN",
    val lastSeenMs: Long = 0L
)

@Serializable
data class SyncBatchRequestBody(
    val sosAndAcks: List<ProtocolMessage> = emptyList(),
    val messages: List<SyncBatchMessageBody> = emptyList(),
    val heartbeats: List<SyncBatchHeartbeatBody> = emptyList()
)

@Serializable
data class SyncBatchResponseBody(
    val ok: Boolean = false,
    val sosProcessed: Int = 0,
    val messagesSaved: Int = 0,
    val heartbeatsSaved: Int = 0
)

sealed class CloudCallResult {
    data class Success(val status: String, val snsPublished: Boolean = false) : CloudCallResult()
    data class ClientError(val code: Int, val message: String) : CloudCallResult()
    data class TransientFailure(val message: String) : CloudCallResult()
}

class CloudApiClient(
    private val httpClient: OkHttpClient = defaultClient()
) {
    suspend fun checkHealth(baseUrl: String): Result<CloudHealthResponse> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Cloud API URL is not configured"))
        }
        runCatching {
            val req = Request.Builder()
                .url("$cleanUrl/health")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}: $bodyStr")
                }
                ProtocolCodec.json.decodeFromString<CloudHealthResponse>(bodyStr)
            }
        }
    }

    suspend fun requestPresignedUpload(
        baseUrl: String,
        apiKey: String,
        sosId: String,
        contentType: String = "image/jpeg"
    ): Result<PresignUploadResponse> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        runCatching {
            val payload = """{"sosId":"$sosId","contentType":"$contentType"}"""
            val reqBuilder = Request.Builder()
                .url("$cleanUrl/attachments/presign")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
            if (apiKey.isNotBlank()) reqBuilder.header("x-api-key", apiKey.trim())
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Presign HTTP ${resp.code}: $bodyStr")
                ProtocolCodec.json.decodeFromString<PresignUploadResponse>(bodyStr)
            }
        }
    }

    suspend fun uploadToPresignedUrl(
        uploadUrl: String,
        bytes: ByteArray,
        contentType: String = "image/jpeg"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(uploadUrl)
                .put(bytes.toRequestBody(contentType.toMediaType()))
                .header("Content-Type", contentType)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("S3 PUT HTTP ${resp.code}")
                }
            }
        }
    }

    suspend fun uploadMessage(
        baseUrl: String,
        apiKey: String,
        message: ProtocolMessage,
        bearerToken: String = ""
    ): CloudCallResult = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            return@withContext CloudCallResult.TransientFailure("Cloud API URL not configured in Profile/Settings")
        }
        try {
            val payload = ProtocolCodec.encodeJson(message)
            val reqBuilder = Request.Builder()
                .url("$cleanUrl/sos")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
            if (apiKey.isNotBlank()) {
                reqBuilder.header("x-api-key", apiKey.trim())
            }
            if (bearerToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val parsed = runCatching {
                        ProtocolCodec.json.decodeFromString<CloudApiUploadResponse>(bodyStr)
                    }.getOrNull()
                    CloudCallResult.Success(
                        status = parsed?.status ?: "SYNCED",
                        snsPublished = parsed?.snsPublished ?: false
                    )
                } else if (resp.code in 400..499 && resp.code != 429) {
                    CloudCallResult.ClientError(resp.code, bodyStr.ifBlank { "HTTP ${resp.code}" })
                } else {
                    CloudCallResult.TransientFailure("HTTP ${resp.code}: $bodyStr")
                }
            }
        } catch (e: Exception) {
            CloudCallResult.TransientFailure(e.message ?: "Network timeout")
        }
    }

    suspend fun syncBatch(
        baseUrl: String,
        apiKey: String,
        bearerToken: String = "",
        batch: SyncBatchRequestBody
    ): Result<SyncBatchResponseBody> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Spring Boot URL is not configured"))
        }
        runCatching {
            val payload = ProtocolCodec.json.encodeToString(SyncBatchRequestBody.serializer(), batch)
            val req = Request.Builder()
                .url("$cleanUrl/sync/batch")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .apply {
                    if (apiKey.isNotBlank()) header("x-api-key", apiKey.trim())
                    if (bearerToken.isNotBlank()) header("Authorization", "Bearer ${bearerToken.trim()}")
                }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Batch sync HTTP ${resp.code}: $raw")
                ProtocolCodec.json.decodeFromString<SyncBatchResponseBody>(raw)
            }
        }
    }

    suspend fun sendSafeCheckIn(
        baseUrl: String,
        apiKey: String,
        body: CheckInBody
    ): Result<Unit> = withContext(Dispatchers.IO) {
        postJsonIgnoreBody("$baseUrl/checkin", apiKey, ProtocolCodec.json.encodeToString(CheckInBody.serializer(), body))
    }

    suspend fun sendHeartbeat(
        baseUrl: String,
        apiKey: String,
        body: HeartbeatBody
    ): Result<Unit> = withContext(Dispatchers.IO) {
        postJsonIgnoreBody("$baseUrl/heartbeats", apiKey, ProtocolCodec.json.encodeToString(HeartbeatBody.serializer(), body))
    }

    suspend fun claimSos(
        baseUrl: String,
        apiKey: String,
        body: ResponderClaimBody
    ): Result<Unit> = withContext(Dispatchers.IO) {
        postJsonIgnoreBody("$baseUrl/responder/claim", apiKey, ProtocolCodec.json.encodeToString(ResponderClaimBody.serializer(), body))
    }

    suspend fun requestAiAssist(
        baseUrl: String,
        apiKey: String,
        requestBody: AiAssistRequestBody
    ): Result<AiAssistResponse> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) return@withContext Result.failure(IllegalStateException("Cloud API URL not configured"))
        runCatching {
            val payload = ProtocolCodec.json.encodeToString(AiAssistRequestBody.serializer(), requestBody)
            val req = Request.Builder()
                .url("$cleanUrl/ai/assist")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .apply { if (apiKey.isNotBlank()) header("x-api-key", apiKey.trim()) }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("AI HTTP ${resp.code}: $raw")
                ProtocolCodec.json.decodeFromString<AiAssistResponse>(raw)
            }
        }
    }

    suspend fun transcribeAudioFile(
        baseUrl: String,
        apiKey: String,
        filePath: String,
        language: String = "en",
        provider: String = "GEMINI"
    ): Result<AudioTranscribeResponse> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank()) return@withContext Result.failure(IllegalStateException("Backend URL not configured"))
        runCatching {
            val file = File(filePath)
            if (!file.exists()) throw IllegalStateException("Audio file not found")
            val reqBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    file.name,
                    file.asRequestBody("audio/mp4".toMediaType())
                )
                .addFormDataPart("language", language)
                .addFormDataPart("provider", provider)
                .build()
            val req = Request.Builder()
                .url("$cleanUrl/ai/transcribe")
                .post(reqBody)
                .apply { if (apiKey.isNotBlank()) header("x-api-key", apiKey.trim()) }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Transcribe HTTP ${resp.code}: $raw")
                ProtocolCodec.json.decodeFromString<AudioTranscribeResponse>(raw)
            }
        }
    }

    private fun postJsonIgnoreBody(fullUrl: String, apiKey: String, jsonPayload: String): Result<Unit> {
        if (fullUrl.startsWith("/") || fullUrl.trim().isBlank()) {
            return Result.failure(IllegalStateException("Backend URL not configured"))
        }
        return runCatching {
            val req = Request.Builder()
                .url(fullUrl)
                .post(jsonPayload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Content-Type", "application/json")
                .apply { if (apiKey.isNotBlank()) header("x-api-key", apiKey.trim()) }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    throw IllegalStateException("HTTP ${resp.code}: $err")
                }
            }
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
