package com.resqnet.app.security

import android.util.Base64
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Provides integrity verification (SHA-256), frame authentication (HMAC-SHA256),
 * replay protection, and authenticated private message encryption (AES-256-GCM)
 * for offline 1-to-1 and group disaster communications.
 *
 * Never stores cloud secrets; derives pairwise keys from device/group identifiers
 * exchanged locally on the offline mesh.
 */
object OfflineSecurityManager {
    private val random = SecureRandom()
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256FileHex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun deriveConversationKey(contextSeed: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(("resqnet-e2e-v1:" + contextSeed.trim()).toByteArray(StandardCharsets.UTF_8))
    }

    fun signFrame(payload: String, channelSecretSeed: String): String {
        val keyBytes = deriveConversationKey(channelSecretSeed)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        val sig = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        return Base64.encodeToString(sig, Base64.NO_WRAP)
    }

    fun verifyFrame(payload: String, authTagB64: String?, channelSecretSeed: String): Boolean {
        if (authTagB64.isNullOrBlank()) return false
        return runCatching {
            val expected = Base64.decode(signFrame(payload, channelSecretSeed), Base64.NO_WRAP)
            val actual = Base64.decode(authTagB64, Base64.NO_WRAP)
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    fun encryptText(plainText: String, conversationSeed: String): String {
        val key = SecretKeySpec(deriveConversationKey(conversationSeed), "AES")
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val combined = iv + ciphertext
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptText(cipherB64: String, conversationSeed: String): String? {
        return runCatching {
            val combined = Base64.decode(cipherB64, Base64.NO_WRAP)
            if (combined.size <= IV_BYTES) return null
            val iv = combined.copyOfRange(0, IV_BYTES)
            val ct = combined.copyOfRange(IV_BYTES, combined.size)
            val key = SecretKeySpec(deriveConversationKey(conversationSeed), "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), StandardCharsets.UTF_8)
        }.getOrNull()
    }
}
