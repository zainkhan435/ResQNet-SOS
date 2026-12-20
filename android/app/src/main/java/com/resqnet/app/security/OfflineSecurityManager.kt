package com.resqnet.app.security

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.NamedParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Provides integrity verification (SHA-256), frame authentication (HMAC-SHA256 & ECDSA),
 * authenticated ECDH key agreement (P-256 universally across Android API 26-35, plus X25519
 * helper on API 33+/JVM 11+), HKDF-SHA256 key derivation, AES-256-GCM encryption for messages
 * and media payloads, and nonce/timestamp replay protection.
 *
 * Never stores cloud secrets or exposes personal/medical metadata in BLE beacons.
 */
object OfflineSecurityManager {
    private val random = SecureRandom()
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    const val ALG_ECDH_P256 = "ECDH-P256"
    const val ALG_X25519 = "X25519"
    const val MAX_REPLAY_SKEW_MS = 10 * 60 * 1000L

    private val b64Enc = Base64.getEncoder()
    private val b64Dec = Base64.getDecoder()

    @Volatile
    private var localIdentityKeyPair: KeyPair? = null
    @Volatile
    private var securityPrefs: SharedPreferences? = null
    private val peerSessionKeys = ConcurrentHashMap<String, ByteArray>()
    private val peerPublicKeys = ConcurrentHashMap<String, String>()
    private val replayCache = ReplayProtectionCache()

    /**
     * Loads or persists this device's EC P-256 identity keypair and TOFU pinned peer
     * public keys in app-private storage (allowBackup="false"). Never stores cloud secrets.
     */
    fun initializePersistentIdentity(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences("resqnet_security_store", Context.MODE_PRIVATE)
        securityPrefs = prefs
        val pubB64 = prefs.getString("own_ec_pub", null)
        val privB64 = prefs.getString("own_ec_priv", null)
        if (!pubB64.isNullOrBlank() && !privB64.isNullOrBlank()) {
            val loaded = runCatching {
                val kf = KeyFactory.getInstance("EC")
                val pub = kf.generatePublic(X509EncodedKeySpec(b64Dec.decode(pubB64)))
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(b64Dec.decode(privB64)))
                KeyPair(pub, priv)
            }.getOrNull()
            if (loaded != null) {
                localIdentityKeyPair = loaded
            }
        }
        if (localIdentityKeyPair == null) {
            val created = generateEcdhP256KeyPair()
            localIdentityKeyPair = created
            prefs.edit()
                .putString("own_ec_pub", b64Enc.encodeToString(created.public.encoded))
                .putString("own_ec_priv", b64Enc.encodeToString(created.private.encoded))
                .apply()
        }
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("pin:") && v is String && v.isNotBlank()) {
                peerPublicKeys[k.removePrefix("pin:")] = v
            }
        }
    }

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

    fun randomNonceB64(byteCount: Int = 12): String {
        val bytes = ByteArray(byteCount).also { random.nextBytes(it) }
        return b64Enc.encodeToString(bytes)
    }

    fun getOrCreateLocalIdentity(): KeyPair {
        val existing = localIdentityKeyPair
        if (existing != null) return existing
        val created = generateEcdhP256KeyPair()
        localIdentityKeyPair = created
        return created
    }

    fun generateEcdhP256KeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), random)
        return kpg.generateKeyPair()
    }

    fun generateX25519KeyPairIfSupported(): KeyPair? = runCatching {
        val kpg = KeyPairGenerator.getInstance("XDH")
        kpg.initialize(NamedParameterSpec.X25519, random)
        kpg.generateKeyPair()
    }.getOrNull()

    fun encodePublicKey(key: PublicKey): String = b64Enc.encodeToString(key.encoded)

    fun decodePublicKey(b64: String, alg: String = ALG_ECDH_P256): PublicKey? = runCatching {
        val bytes = b64Dec.decode(b64)
        val kfAlg = if (alg.equals(ALG_X25519, ignoreCase = true)) "XDH" else "EC"
        KeyFactory.getInstance(kfAlg).generatePublic(X509EncodedKeySpec(bytes))
    }.getOrNull()

    fun deriveEcdhSharedSecret(ownPrivate: PrivateKey, peerPublic: PublicKey, alg: String = ALG_ECDH_P256): ByteArray {
        val kaAlg = if (alg.equals(ALG_X25519, ignoreCase = true)) "XDH" else "ECDH"
        val ka = KeyAgreement.getInstance(kaAlg)
        ka.init(ownPrivate)
        ka.doPhase(peerPublic, true)
        return ka.generateSecret()
    }

    fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray = "resqnet-hkdf-salt-v2".toByteArray(StandardCharsets.UTF_8),
        info: ByteArray = "resqnet-aes256gcm-key".toByteArray(StandardCharsets.UTF_8),
        length: Int = 32
    ): ByteArray {
        val prkMac = Mac.getInstance("HmacSHA256")
        prkMac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = prkMac.doFinal(ikm)

        val out = ByteArray(length)
        var offset = 0
        var block = ByteArray(0)
        var counter: Byte = 1
        while (offset < length) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(block)
            mac.update(info)
            mac.update(counter)
            block = mac.doFinal()
            val copyLen = minOf(block.size, length - offset)
            System.arraycopy(block, 0, out, offset, copyLen)
            offset += copyLen
            counter++
        }
        return out
    }

    fun signEcdsa(payload: String, ownPrivate: PrivateKey): String {
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initSign(ownPrivate, random)
        sig.update(payload.toByteArray(StandardCharsets.UTF_8))
        return b64Enc.encodeToString(sig.sign())
    }

    fun verifyEcdsa(payload: String, sigB64: String?, peerPublic: PublicKey): Boolean {
        if (sigB64.isNullOrBlank()) return false
        return runCatching {
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(peerPublic)
            sig.update(payload.toByteArray(StandardCharsets.UTF_8))
            sig.verify(b64Dec.decode(sigB64))
        }.getOrDefault(false)
    }

    fun registerAuthenticatedPeer(
        peerDeviceId: String,
        peerPubKeyB64: String,
        alg: String,
        handshakePayload: String,
        signatureB64: String?
    ): Boolean {
        if (!alg.equals(ALG_ECDH_P256, ignoreCase = true)) return false
        val peerPub = decodePublicKey(peerPubKeyB64, alg) ?: return false
        if (!verifyEcdsa(handshakePayload, signatureB64, peerPub)) return false

        // Trust-On-First-Use (TOFU) pinning: reject unexpected key changes for an already-known peer
        val existingPin = peerPublicKeys[peerDeviceId]
        if (existingPin != null && existingPin != peerPubKeyB64) {
            return false
        }

        val own = getOrCreateLocalIdentity()
        val shared = deriveEcdhSharedSecret(own.private, peerPub, alg)
        val sessionKey = hkdfSha256(shared, info = "resqnet-dm-v2".toByteArray(StandardCharsets.UTF_8))
        peerSessionKeys[peerDeviceId] = sessionKey
        peerPublicKeys[peerDeviceId] = peerPubKeyB64
        securityPrefs?.edit()?.putString("pin:$peerDeviceId", peerPubKeyB64)?.apply()
        return true
    }

    /**
     * Symmetric 12-digit verification fingerprint derived from both devices' public keys
     * so users/responders can confirm identity out-of-band against active first-contact MITM.
     */
    fun computeSafetyNumber(pubKeyAB64: String, pubKeyBB64: String): String {
        val sorted = listOf(pubKeyAB64.trim(), pubKeyBB64.trim()).sorted().joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(sorted.toByteArray(StandardCharsets.UTF_8))
        val digits = (0 until 12).joinToString("") { i -> ((digest[i].toInt() and 0xFF) % 10).toString() }
        return "${digits.substring(0, 4)}-${digits.substring(4, 8)}-${digits.substring(8, 12)}"
    }

    data class PinnedPeerSafetyInfo(
        val deviceId: String,
        val safetyNumber: String,
        val keyTag: String
    )

    fun getOwnPublicKeyB64(): String = encodePublicKey(getOrCreateLocalIdentity().public)

    fun getOwnKeyTag(): String =
        sha256Hex(getOrCreateLocalIdentity().public.encoded).take(12).uppercase()

    fun getSafetyNumberForPeer(peerDeviceId: String): String? {
        val peerPub = peerPublicKeys[peerDeviceId] ?: return null
        return computeSafetyNumber(getOwnPublicKeyB64(), peerPub)
    }

    fun getPinnedPeerSafetyEntries(): List<PinnedPeerSafetyInfo> {
        val ownPub = getOwnPublicKeyB64()
        return peerPublicKeys.entries
            .sortedBy { it.key }
            .map { (deviceId, peerPub) ->
                val safety = computeSafetyNumber(ownPub, peerPub)
                val keyTag = sha256Hex(b64Dec.decode(peerPub)).take(8).uppercase()
                PinnedPeerSafetyInfo(deviceId = deviceId, safetyNumber = safety, keyTag = keyTag)
            }
    }

    fun getPeerSessionKey(peerDeviceId: String): ByteArray? = peerSessionKeys[peerDeviceId]
    fun getPeerPublicKeyB64(peerDeviceId: String): String? = peerPublicKeys[peerDeviceId]

    fun clearPeerSession(peerDeviceId: String, removePin: Boolean = false) {
        peerSessionKeys.remove(peerDeviceId)
        if (removePin) {
            peerPublicKeys.remove(peerDeviceId)
            securityPrefs?.edit()?.remove("pin:$peerDeviceId")?.apply()
        }
    }

    fun validateNotReplay(nonce: String?, timestampMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        replayCache.checkAndRecord(nonce, timestampMs, nowMs)

    fun deriveConversationKey(contextSeed: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(("resqnet-e2e-v1:" + contextSeed.trim()).toByteArray(StandardCharsets.UTF_8))
    }

    fun signFrame(payload: String, channelSecretSeed: String): String {
        val keyBytes = deriveConversationKey(channelSecretSeed)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        val sig = mac.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
        return b64Enc.encodeToString(sig)
    }

    fun verifyFrame(payload: String, authTagB64: String?, channelSecretSeed: String): Boolean {
        if (authTagB64.isNullOrBlank()) return false
        return runCatching {
            val expected = b64Dec.decode(signFrame(payload, channelSecretSeed))
            val actual = b64Dec.decode(authTagB64)
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    fun encryptWithKey(plainText: String, keyBytes: ByteArray): String {
        val encrypted = encryptBytesGcm(plainText.toByteArray(StandardCharsets.UTF_8), keyBytes)
        return b64Enc.encodeToString(encrypted)
    }

    fun decryptWithKey(cipherB64: String, keyBytes: ByteArray): String? = runCatching {
        val raw = b64Dec.decode(cipherB64)
        val decrypted = decryptBytesGcm(raw, keyBytes) ?: return null
        String(decrypted, StandardCharsets.UTF_8)
    }.getOrNull()

    fun encryptBytesGcm(plainBytes: ByteArray, keyBytes: ByteArray): ByteArray {
        val key = SecretKeySpec(keyBytes.copyOf(32), "AES")
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainBytes)
        return iv + ciphertext
    }

    fun decryptBytesGcm(combined: ByteArray, keyBytes: ByteArray): ByteArray? = runCatching {
        if (combined.size <= IV_BYTES) return null
        val iv = combined.copyOfRange(0, IV_BYTES)
        val ct = combined.copyOfRange(IV_BYTES, combined.size)
        val key = SecretKeySpec(keyBytes.copyOf(32), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.doFinal(ct)
    }.getOrNull()

    fun encryptText(plainText: String, conversationSeed: String): String =
        encryptWithKey(plainText, deriveConversationKey(conversationSeed))

    fun decryptText(cipherB64: String, conversationSeed: String): String? =
        decryptWithKey(cipherB64, deriveConversationKey(conversationSeed))

    class ReplayProtectionCache(private val maxEntries: Int = 4096) {
        private val seen: MutableMap<String, Long> = Collections.synchronizedMap(
            object : LinkedHashMap<String, Long>(256, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
                    size > maxEntries
            }
        )

        fun checkAndRecord(
            nonce: String?,
            timestampMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            if (nonce.isNullOrBlank()) return false
            if (kotlin.math.abs(nowMs - timestampMs) > MAX_REPLAY_SKEW_MS) return false
            synchronized(seen) {
                if (seen.containsKey(nonce)) return false
                seen[nonce] = timestampMs
                return true
            }
        }
    }
}
