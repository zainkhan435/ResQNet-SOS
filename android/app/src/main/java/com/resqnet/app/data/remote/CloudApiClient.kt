package com.resqnet.app.data.remote

import com.resqnet.app.domain.model.ProtocolCodec
import com.resqnet.app.domain.model.ProtocolMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
