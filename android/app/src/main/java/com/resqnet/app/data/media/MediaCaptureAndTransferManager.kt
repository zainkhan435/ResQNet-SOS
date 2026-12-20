package com.resqnet.app.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.resqnet.app.data.local.MediaTransferEntity
import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolConstants
import com.resqnet.app.domain.model.ProtocolMessage
import com.resqnet.app.security.OfflineSecurityManager
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Handles battery-conscious voice note recording (AAC .m4a), playback,
 * photo compression (JPEG), SHA-256 integrity hashing, and 24 KB chunk slicing / reassembly
 * over Wi-Fi Direct TCP streams with resume support.
 */
class MediaCaptureAndTransferManager(context: Context) {
    private val appContext = context.applicationContext
    private val mediaDir = File(appContext.filesDir, "resqnet_media").apply { mkdirs() }
    private val chunkDir = File(appContext.filesDir, "resqnet_chunks").apply { mkdirs() }

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingStartMs: Long = 0L
    private var player: MediaPlayer? = null
    private var currentPlayingPath: String? = null
    private var playerPaused: Boolean = false

    fun getRecordingAmplitudeNormalized(): Float {
        val rec = recorder ?: return 0f
        return runCatching {
            (rec.maxAmplitude / 32767.0f).coerceIn(0.05f, 1.0f)
        }.getOrDefault(0.15f)
    }

    fun getPlaybackStatus(): Map<String, Any?> {
        val p = player
        val playing = runCatching { p?.isPlaying == true }.getOrDefault(false)
        val pos = runCatching { p?.currentPosition ?: 0 }.getOrDefault(0)
        val dur = runCatching { p?.duration ?: 0 }.getOrDefault(0)
        return mapOf(
            "activePath" to currentPlayingPath,
            "isPlaying" to playing,
            "isPaused" to (playerPaused && !playing && p != null),
            "positionMs" to pos,
            "durationMs" to dur
        )
    }

    fun pauseAudio(): Boolean = runCatching {
        val p = player ?: return false
        if (p.isPlaying) {
            p.pause()
            playerPaused = true
            true
        } else {
            false
        }
    }.getOrDefault(false)

    fun resumeAudio(): Boolean = runCatching {
        val p = player ?: return false
        if (playerPaused) {
            p.start()
            playerPaused = false
            true
        } else {
            false
        }
    }.getOrDefault(false)

    fun startVoiceRecording(): Result<String> = runCatching {
        stopVoiceRecordingInternal(discard = true)
        val outFile = File(mediaDir, "voice_${UUID.randomUUID().toString().take(8)}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        rec.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(24_000)
            setAudioSamplingRate(16_000)
            setAudioChannels(1)
            setOutputFile(outFile.absolutePath)
            prepare()
            start()
        }
        recorder = rec
        recordingFile = outFile
        recordingStartMs = System.currentTimeMillis()
        outFile.absolutePath
    }

    data class RecordedVoiceNote(
        val filePath: String,
        val durationSeconds: Int,
        val sizeBytes: Long,
        val sha256: String
    )

    fun stopVoiceRecording(): Result<RecordedVoiceNote> = runCatching {
        val rec = recorder ?: throw IllegalStateException("No active recording")
        val file = recordingFile ?: throw IllegalStateException("No recording file")
        val elapsedSec = ((System.currentTimeMillis() - recordingStartMs) / 1000L).toInt().coerceAtLeast(1)
        runCatching { rec.stop() }
        runCatching { rec.release() }
        recorder = null
        recordingFile = null

        val durationSec = runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(file.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.release()
            ((durMs / 1000L).toInt()).coerceAtLeast(1)
        }.getOrDefault(elapsedSec)

        RecordedVoiceNote(
            filePath = file.absolutePath,
            durationSeconds = durationSec,
            sizeBytes = file.length(),
            sha256 = OfflineSecurityManager.sha256FileHex(file)
        )
    }

    private fun stopVoiceRecordingInternal(discard: Boolean) {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        if (discard) {
            runCatching { recordingFile?.delete() }
        }
        recordingFile = null
    }

    fun playAudio(path: String, onCompleted: () -> Unit = {}): Result<Unit> = runCatching {
        if (currentPlayingPath == path && player != null && playerPaused) {
            resumeAudio()
            return@runCatching
        }
        stopAudio()
        val p = MediaPlayer().apply {
            setDataSource(path)
            setOnCompletionListener {
                onCompleted()
                stopAudio()
            }
            prepare()
            start()
        }
        player = p
        currentPlayingPath = path
        playerPaused = false
    }

    fun stopAudio() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        currentPlayingPath = null
        playerPaused = false
    }

    /**
     * Copies and compresses an image URI into app storage (max 1280px, JPEG 78%)
     * so offline P2P transfer stays fast and battery friendly while preserving clarity.
     */
    fun prepareCompressedPhoto(sourceUriStr: String): Result<File> = runCatching {
        val uri = Uri.parse(sourceUriStr)
        val outFile = File(mediaDir, "photo_${UUID.randomUUID().toString().take(8)}.jpg")
        val rawBytes = if (uri.scheme == "file" || uri.scheme == null) {
            File(uri.path ?: sourceUriStr).readBytes()
        } else {
            appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Cannot open image URI")
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
        if (decoded != null) {
            val maxDim = 1280
            val scale = minOf(1.0f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
            val scaled = if (scale < 0.99f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, fos)
            }
            if (scaled != decoded) scaled.recycle()
            decoded.recycle()
        } else {
            outFile.writeBytes(rawBytes)
        }
        outFile
    }

    fun buildMediaTransferFrames(
        parentMessageId: String,
        file: File,
        mediaKind: String,
        mimeType: String,
        durationSec: Int,
        originDeviceId: String,
        displayName: String,
        ttl: Int = ProtocolConstants.DEFAULT_TTL
    ): Pair<MediaTransferEntity, List<ProtocolMessage>> {
        val mediaId = UUID.randomUUID().toString()
        val bytes = file.readBytes()
        val sha256 = OfflineSecurityManager.sha256Hex(bytes)
        val chunkSize = CHUNK_SIZE_BYTES
        val totalChunks = ((bytes.size + chunkSize - 1) / chunkSize).coerceAtLeast(1)

        val header = ProtocolMessage(
            id = "mh-$mediaId",
            type = MessageType.MEDIA_HEADER.name,
            origin = originDeviceId,
            name = displayName,
            ttl = ttl,
            ref = parentMessageId,
            mediaId = mediaId,
            mediaKind = mediaKind,
            mimeType = mimeType,
            sha256 = sha256,
            totalBytes = bytes.size.toLong(),
            totalChunks = totalChunks,
            durationSec = durationSec
        )

        val frames = mutableListOf(header)
        for (idx in 0 until totalChunks) {
            val start = idx * chunkSize
            val end = minOf(bytes.size, start + chunkSize)
            val slice = bytes.copyOfRange(start, end)
            frames += ProtocolMessage(
                id = "mc-$mediaId-$idx",
                type = MessageType.MEDIA_CHUNK.name,
                origin = originDeviceId,
                name = displayName,
                ttl = ttl,
                ref = parentMessageId,
                mediaId = mediaId,
                chunkIndex = idx,
                totalChunks = totalChunks,
                chunkDataB64 = Base64.encodeToString(slice, Base64.NO_WRAP)
            )
        }

        val entity = MediaTransferEntity(
            mediaId = mediaId,
            parentMessageId = parentMessageId,
            mediaKind = mediaKind,
            mimeType = mimeType,
            localPath = file.absolutePath,
            sha256 = sha256,
            totalBytes = bytes.size.toLong(),
            chunkSize = chunkSize,
            totalChunks = totalChunks,
            receivedChunksCsv = (0 until totalChunks).joinToString(","),
            durationSec = durationSec,
            status = "VERIFIED"
        )
        return entity to frames
    }

    fun storeChunkAndTryAssemble(
        header: MediaTransferEntity,
        chunkIndex: Int,
        dataB64: String
    ): MediaTransferEntity {
        val transferFolder = File(chunkDir, header.mediaId).apply { mkdirs() }
        val chunkFile = File(transferFolder, "$chunkIndex.part")
        val raw = Base64.decode(dataB64, Base64.NO_WRAP)
        chunkFile.writeBytes(raw)

        val existingIndices = header.receivedChunksCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toMutableSet()
        existingIndices.add(chunkIndex)

        if (existingIndices.size >= header.totalChunks) {
            val ext = when {
                header.mimeType.contains("audio") -> "m4a"
                header.mimeType.contains("png") -> "png"
                else -> "jpg"
            }
            val destFile = File(mediaDir, "${header.mediaKind.lowercase()}_${header.mediaId.take(8)}.$ext")
            FileOutputStream(destFile).use { fos ->
                for (i in 0 until header.totalChunks) {
                    val part = File(transferFolder, "$i.part")
                    if (!part.exists()) {
                        return header.copy(
                            receivedChunksCsv = existingIndices.sorted().joinToString(","),
                            status = "TRANSFERRING",
                            updatedAtMs = System.currentTimeMillis()
                        )
                    }
                    fos.write(part.readBytes())
                }
            }
            val actualHash = OfflineSecurityManager.sha256FileHex(destFile)
            val verified = actualHash.equals(header.sha256, ignoreCase = true)
            if (verified) {
                runCatching { transferFolder.deleteRecursively() }
            }
            return header.copy(
                localPath = destFile.absolutePath,
                receivedChunksCsv = existingIndices.sorted().joinToString(","),
                status = if (verified) "VERIFIED" else "FAILED",
                updatedAtMs = System.currentTimeMillis()
            )
        }

        return header.copy(
            receivedChunksCsv = existingIndices.sorted().joinToString(","),
            status = "TRANSFERRING",
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun missingChunkIndices(header: MediaTransferEntity): List<Int> {
        val have = header.receivedChunksCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
        return (0 until header.totalChunks).filter { it !in have }
    }

    fun buildMissingChunkFrames(
        header: MediaTransferEntity,
        missingIndices: List<Int>,
        originDeviceId: String,
        displayName: String,
        ttl: Int = ProtocolConstants.DEFAULT_TTL
    ): List<ProtocolMessage> {
        val file = File(header.localPath)
        if (!file.exists()) return emptyList()
        val bytes = file.readBytes()
        val chunkSize = header.chunkSize.coerceAtLeast(1024)
        val targets = if (missingIndices.isEmpty()) {
            (0 until header.totalChunks).toList()
        } else {
            missingIndices.filter { it in 0 until header.totalChunks }
        }
        return targets.mapNotNull { idx ->
            val start = idx * chunkSize
            if (start >= bytes.size) return@mapNotNull null
            val end = minOf(bytes.size, start + chunkSize)
            val slice = bytes.copyOfRange(start, end)
            ProtocolMessage(
                id = "mc-${header.mediaId}-$idx",
                type = MessageType.MEDIA_CHUNK.name,
                origin = originDeviceId,
                name = displayName,
                ttl = ttl,
                ref = header.parentMessageId,
                mediaId = header.mediaId,
                chunkIndex = idx,
                totalChunks = header.totalChunks,
                chunkDataB64 = Base64.encodeToString(slice, Base64.NO_WRAP)
            )
        }
    }

    companion object {
        // 24 KB raw -> ~32 KB Base64 -> well within 64 KB NDJSON line cap
        const val CHUNK_SIZE_BYTES = 24 * 1024
    }
}
