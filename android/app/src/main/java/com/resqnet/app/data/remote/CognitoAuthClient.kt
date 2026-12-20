package com.resqnet.app.data.remote

import com.resqnet.app.domain.model.ProtocolCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class CloudClientConfig(
    val ok: Boolean = false,
    val region: String = "",
    val cognitoUserPoolId: String = "",
    val cognitoClientId: String = "",
    val attachmentsEnabled: Boolean = false
)

@Serializable
private data class CognitoAuthRequest(
    @SerialName("AuthFlow") val authFlow: String,
    @SerialName("ClientId") val clientId: String,
    @SerialName("AuthParameters") val authParameters: Map<String, String>
)

@Serializable
private data class CognitoSignUpRequest(
    @SerialName("ClientId") val clientId: String,
    @SerialName("Username") val username: String,
    @SerialName("Password") val password: String,
    @SerialName("UserAttributes") val userAttributes: List<CognitoAttr>
)

@Serializable
private data class CognitoAttr(
    @SerialName("Name") val name: String,
    @SerialName("Value") val value: String
)

@Serializable
private data class CognitoConfirmRequest(
    @SerialName("ClientId") val clientId: String,
    @SerialName("Username") val username: String,
    @SerialName("ConfirmationCode") val confirmationCode: String
)

@Serializable
private data class CognitoForgotPasswordRequest(
    @SerialName("ClientId") val clientId: String,
    @SerialName("Username") val username: String
)

@Serializable
private data class CognitoConfirmForgotPasswordRequest(
    @SerialName("ClientId") val clientId: String,
    @SerialName("Username") val username: String,
    @SerialName("ConfirmationCode") val confirmationCode: String,
    @SerialName("Password") val password: String
)

@Serializable
private data class CognitoAuthResponse(
    @SerialName("AuthenticationResult") val authenticationResult: CognitoAuthTokens? = null,
    val message: String? = null
)

@Serializable
private data class CognitoAuthTokens(
    @SerialName("IdToken") val idToken: String = "",
    @SerialName("AccessToken") val accessToken: String = "",
    @SerialName("RefreshToken") val refreshToken: String = ""
)

@Serializable
private data class CognitoErrorResponse(
    val message: String? = null,
    @SerialName("__type") val type: String? = null
)

class CognitoAuthClient(
    private val httpClient: OkHttpClient = CloudApiClient.defaultClient()
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun fetchPublicConfig(baseUrl: String): Result<CloudClientConfig> = withContext(Dispatchers.IO) {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Configure API Gateway URL first"))
        }
        runCatching {
            val req = Request.Builder().url("$clean/config").get().build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: $raw")
                ProtocolCodec.json.decodeFromString<CloudClientConfig>(raw)
            }
        }
    }

    suspend fun signUp(
        region: String,
        clientId: String,
        email: String,
        password: String,
        displayName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(
                CognitoSignUpRequest(
                    clientId = clientId,
                    username = email.trim(),
                    password = password,
                    userAttributes = listOf(
                        CognitoAttr("email", email.trim()),
                        CognitoAttr("name", displayName.trim().ifBlank { "ResQNet User" })
                    )
                )
            )
            executeCognitoTarget(
                region = region,
                target = "AWSCognitoIdentityProviderService.SignUp",
                bodyJson = payload
            )
            "Confirmation code sent to ${email.trim()}"
        }
    }

    suspend fun confirmSignUp(
        region: String,
        clientId: String,
        email: String,
        code: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(
                CognitoConfirmRequest(
                    clientId = clientId,
                    username = email.trim(),
                    confirmationCode = code.trim()
                )
            )
            executeCognitoTarget(
                region = region,
                target = "AWSCognitoIdentityProviderService.ConfirmSignUp",
                bodyJson = payload
            )
            "Account verified — you can sign in now"
        }
    }

    suspend fun signIn(
        region: String,
        clientId: String,
        email: String,
        password: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(
                CognitoAuthRequest(
                    authFlow = "USER_PASSWORD_AUTH",
                    clientId = clientId,
                    authParameters = mapOf(
                        "USERNAME" to email.trim(),
                        "PASSWORD" to password
                    )
                )
            )
            val raw = executeCognitoTarget(
                region = region,
                target = "AWSCognitoIdentityProviderService.InitiateAuth",
                bodyJson = payload
            )
            val parsed = json.decodeFromString<CognitoAuthResponse>(raw)
            val token = parsed.authenticationResult?.idToken.orEmpty()
            if (token.isBlank()) throw IllegalStateException("No Cognito IdToken returned")
            token
        }
    }

    suspend fun forgotPassword(
        region: String,
        clientId: String,
        email: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(
                CognitoForgotPasswordRequest(
                    clientId = clientId,
                    username = email.trim()
                )
            )
            executeCognitoTarget(
                region = region,
                target = "AWSCognitoIdentityProviderService.ForgotPassword",
                bodyJson = payload
            )
            "Password reset code sent to ${email.trim()}"
        }
    }

    suspend fun confirmForgotPassword(
        region: String,
        clientId: String,
        email: String,
        code: String,
        newPassword: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(
                CognitoConfirmForgotPasswordRequest(
                    clientId = clientId,
                    username = email.trim(),
                    confirmationCode = code.trim(),
                    password = newPassword
                )
            )
            executeCognitoTarget(
                region = region,
                target = "AWSCognitoIdentityProviderService.ConfirmForgotPassword",
                bodyJson = payload
            )
            "Password updated — you can log in now"
        }
    }

    private fun executeCognitoTarget(region: String, target: String, bodyJson: String): String {
        val cleanRegion = region.trim().ifBlank { "ap-south-1" }
        val req = Request.Builder()
            .url("https://cognito-idp.$cleanRegion.amazonaws.com/")
            .post(bodyJson.toRequestBody(COGNITO_JSON_TYPE))
            .header("Content-Type", "application/x-amz-json-1.1")
            .header("X-Amz-Target", target)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val err = runCatching { json.decodeFromString<CognitoErrorResponse>(raw) }.getOrNull()
                throw IllegalStateException(err?.message ?: err?.type ?: "Cognito HTTP ${resp.code}")
            }
            return raw
        }
    }

    companion object {
        private val COGNITO_JSON_TYPE = "application/x-amz-json-1.1; charset=utf-8".toMediaType()
    }
}
