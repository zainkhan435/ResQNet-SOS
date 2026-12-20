package com.resqnet.app.data.network

import com.resqnet.app.domain.model.MessageType
import com.resqnet.app.domain.model.ProtocolCodec
import com.resqnet.app.domain.model.ProtocolConstants
import com.resqnet.app.domain.model.ProtocolMessage
import com.resqnet.app.security.OfflineSecurityManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class InboundPacket(
    val message: ProtocolMessage,
    val fromSocketId: String,
    val fromIp: String
)

data class TcpEngineStatus(
    val serverListening: Boolean = false,
    val connectedPeers: List<ConnectedTcpPeer> = emptyList(),
    val packetsSent: Long = 0,
    val packetsReceived: Long = 0,
    val packetsForwarded: Long = 0,
    val lastEvent: String = "TCP engine idle",
    val lastError: String? = null
)

class TcpTransportEngine(
    private val port: Int = ProtocolConstants.DEFAULT_TCP_PORT,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val deviceIdProvider: () -> String,
    private val displayNameProvider: () -> String,
    private val knownIdsProvider: suspend () -> List<String>,
    private val onHandshakeSyncNeeded: suspend (socketId: String, missingIds: List<String>) -> Unit = { _, _ -> },
    private val onRetryPendingNeeded: suspend () -> Unit = {},
    val routingPolicy: MeshRoutingPolicy = MeshRoutingPolicy()
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val sessions = ConcurrentHashMap<String, PeerSession>()
    private val scheduler = PriorityPacketScheduler()
    private val writerWake = Channel<Unit>(Channel.CONFLATED)
    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var clientConnectJob: Job? = null
    private var retryLoopJob: Job? = null
    private var writerJob: Job? = null

    private val _status = MutableStateFlow(TcpEngineStatus())
    val status: StateFlow<TcpEngineStatus> = _status.asStateFlow()

    private val _inboundPackets = MutableSharedFlow<InboundPacket>(extraBufferCapacity = 128)
    val inboundPackets: SharedFlow<InboundPacket> = _inboundPackets.asSharedFlow()

    init {
        writerJob = scope.launch {
            while (isActive) {
                var frame = scheduler.pollNext()
                if (frame == null) {
                    writerWake.receiveCatching()
                    frame = scheduler.pollNext() ?: continue
                }
                while (frame != null && isActive) {
                    dispatchFrameOnWire(frame)
                    frame = scheduler.pollNext()
                }
            }
        }
        retryLoopJob = scope.launch {
            while (isActive) {
                delay(15_000L)
                if (sessions.isNotEmpty()) {
                    runCatching { onRetryPendingNeeded() }
                }
            }
        }
    }

    private fun dispatchFrameOnWire(frame: PriorityPacketScheduler.PrioritizedFrame) {
        val line = ProtocolCodec.encodeNdjson(frame.message)
        val targetId = frame.targetSocketId
        if (targetId != null) {
            val session = sessions[targetId] ?: return
            if (session.writeLine(line)) {
                _status.update {
                    it.copy(
                        packetsSent = it.packetsSent + 1,
                        lastEvent = "Sent ${frame.message.type} to ${session.displayName ?: session.remoteIp}"
                    )
                }
            } else {
                sessions.remove(targetId)
                session.closeQuietly()
                publishPeers()
            }
            return
        }

        if (sessions.isEmpty()) return
        var sentCount = 0
        for ((id, session) in sessions.entries) {
            if (id == frame.excludeSocketId) continue
            if (session.writeLine(line)) {
                sentCount++
            } else {
                sessions.remove(id)
                session.closeQuietly()
            }
        }
        if (sentCount > 0) {
            _status.update {
                it.copy(
                    packetsSent = it.packetsSent + sentCount,
                    packetsForwarded = if (frame.isForward) it.packetsForwarded + sentCount else it.packetsForwarded,
                    lastEvent = "${if (frame.isForward) "Relayed" else "Sent"} ${frame.message.type} to $sentCount peer(s)"
                )
            }
        }
        publishPeers()
    }

    private class PeerSession(
        val socketId: String,
        val socket: Socket,
        val remoteIp: String,
        val writer: BufferedWriter,
        var deviceId: String? = null,
        var displayName: String? = null,
        val connectedAtMs: Long = System.currentTimeMillis()
    ) {
        val writeLock = Any()
        var readerJob: Job? = null

        fun writeLine(line: String): Boolean = synchronized(writeLock) {
            return try {
                writer.write(line)
                writer.flush()
                true
            } catch (_: Exception) {
                false
            }
        }

        fun closeQuietly() {
            runCatching { readerJob?.cancel() }
            runCatching { writer.close() }
            runCatching { socket.close() }
        }
    }

    fun startGroupOwnerServer() {
        stopClientConnector()
        if (serverJob?.isActive == true) return
        serverJob = scope.launch {
            var opened: ServerSocket? = null
            try {
                opened = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(port))
                }
                serverSocket = opened
                _status.update {
                    it.copy(
                        serverListening = true,
                        lastEvent = "TCP server listening on port $port",
                        lastError = null
                    )
                }
                while (isActive && !opened.isClosed) {
                    val client = opened.accept()
                    attachSocket(client)
                }
            } catch (e: Exception) {
                if (isActive) {
                    _status.update {
                        it.copy(
                            serverListening = false,
                            lastError = "TCP server error: ${e.message}"
                        )
                    }
                }
            } finally {
                runCatching { opened?.close() }
                serverSocket = null
                _status.update { it.copy(serverListening = false) }
            }
        }
    }

    fun connectToGroupOwner(host: String) {
        stopServer()
        stopClientConnector()
        clientConnectJob = scope.launch {
            var attempt = 0
            val backoffMs = longArrayOf(400L, 800L, 1500L, 2500L, 4000L)
            while (isActive) {
                if (sessions.isNotEmpty()) {
                    delay(2000L)
                    continue
                }
                try {
                    _status.update {
                        it.copy(lastEvent = "Connecting TCP to $host:$port (attempt ${attempt + 1})...", lastError = null)
                    }
                    val socket = Socket()
                    socket.soTimeout = 0
                    socket.tcpNoDelay = true
                    socket.keepAlive = true
                    socket.connect(InetSocketAddress(host, port), 5000)
                    attempt = 0
                    attachSocket(socket)
                } catch (e: Exception) {
                    val waitMs = backoffMs[attempt.coerceAtMost(backoffMs.lastIndex)]
                    attempt++
                    _status.update {
                        it.copy(lastError = "TCP connect waiting ($host:$port): ${e.message}")
                    }
                    delay(waitMs)
                }
            }
        }
    }

    fun stopAllConnections() {
        stopClientConnector()
        stopServer()
        closeAllSessions()
    }

    fun shutdown() {
        retryLoopJob?.cancel()
        writerJob?.cancel()
        writerWake.close()
        stopAllConnections()
        scope.cancel()
    }

    private fun stopServer() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        _status.update { it.copy(serverListening = false) }
    }

    private fun stopClientConnector() {
        clientConnectJob?.cancel()
        clientConnectJob = null
    }

    private fun closeAllSessions() {
        sessions.values.toList().forEach { session ->
            sessions.remove(session.socketId)
            session.closeQuietly()
        }
        publishPeers()
    }

    private fun attachSocket(socket: Socket) {
        val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"
        val socketId = UUID.randomUUID().toString()
        socket.tcpNoDelay = true
        socket.keepAlive = true
        val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
        val session = PeerSession(
            socketId = socketId,
            socket = socket,
            remoteIp = remoteIp,
            writer = writer
        )
        sessions[socketId] = session
        publishPeers()

        session.readerJob = scope.launch {
            sendHandshake(session)
            runCatching { onRetryPendingNeeded() }
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                while (isActive && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    handleRawLine(session, line)
                }
            } catch (e: Exception) {
                if (isActive) {
                    _status.update { it.copy(lastError = "Socket closed ($remoteIp): ${e.message}") }
                }
            } finally {
                sessions.remove(socketId)
                session.closeQuietly()
                publishPeers()
                _status.update { it.copy(lastEvent = "Peer disconnected ($remoteIp)") }
            }
        }
    }

    private suspend fun sendHandshake(session: PeerSession) {
        val origin = deviceIdProvider()
        val display = displayNameProvider()
        val ts = System.currentTimeMillis()
        val identity = OfflineSecurityManager.getOrCreateLocalIdentity()
        val pubKeyB64 = OfflineSecurityManager.encodePublicKey(identity.public)
        val nonce = OfflineSecurityManager.randomNonceB64()
        val handshakePayload = "$origin|$ts|$nonce|$pubKeyB64"
        val signature = OfflineSecurityManager.signEcdsa(handshakePayload, identity.private)

        val hello = ProtocolMessage(
            type = MessageType.HELLO.name,
            origin = origin,
            name = display,
            ts = ts,
            ttl = 0,
            senderPubKey = pubKeyB64,
            keyExchangeAlg = OfflineSecurityManager.ALG_ECDH_P256,
            nonce = nonce,
            signature = signature
        )
        session.writeLine(ProtocolCodec.encodeNdjson(hello))

        val knownIds = knownIdsProvider().take(200)
        val have = ProtocolMessage(
            type = MessageType.HAVE.name,
            origin = origin,
            name = display,
            ttl = 0,
            haveIds = knownIds
        )
        session.writeLine(ProtocolCodec.encodeNdjson(have))
    }

    private suspend fun handleRawLine(session: PeerSession, line: String) {
        val decoded = ProtocolCodec.decodeLine(line)
        val message = decoded.getOrElse { err ->
            _status.update { it.copy(lastError = "Rejected invalid frame: ${err.message}") }
            return
        }

        _status.update {
            it.copy(
                packetsReceived = it.packetsReceived + 1,
                lastEvent = "Received ${message.type} from ${message.name ?: session.remoteIp}"
            )
        }

        when (MessageType.fromWire(message.type)) {
            MessageType.HELLO -> {
                session.deviceId = message.origin
                session.displayName = message.name
                val pubKey = message.senderPubKey
                val alg = message.keyExchangeAlg
                val nonce = message.nonce
                val sig = message.signature
                if (!pubKey.isNullOrBlank() && !alg.isNullOrBlank() && !nonce.isNullOrBlank()) {
                    if (OfflineSecurityManager.validateNotReplay(nonce, message.ts)) {
                        val payload = "${message.origin}|${message.ts}|$nonce|$pubKey"
                        val ok = OfflineSecurityManager.registerAuthenticatedPeer(
                            peerDeviceId = message.origin,
                            peerPubKeyB64 = pubKey,
                            alg = alg,
                            handshakePayload = payload,
                            signatureB64 = sig
                        )
                        if (!ok) {
                            _status.update {
                                it.copy(lastError = "HELLO signature check failed for ${message.origin}")
                            }
                        }
                    }
                }
                publishPeers()
            }

            MessageType.HAVE -> {
                _inboundPackets.emit(
                    InboundPacket(
                        message = message,
                        fromSocketId = session.socketId,
                        fromIp = session.remoteIp
                    )
                )
                val remoteHas = message.haveIds.orEmpty().toSet()
                val localIds = knownIdsProvider()
                val missingOnRemote = localIds.filterNot { remoteHas.contains(it) }
                if (missingOnRemote.isNotEmpty()) {
                    onHandshakeSyncNeeded(session.socketId, missingOnRemote)
                }
            }

            MessageType.SOS,
            MessageType.ACK,
            MessageType.WIFI_DIRECT_EMERGENCY,
            MessageType.CHAT_DIRECT,
            MessageType.CHAT_GROUP,
            MessageType.SAFE_CHECKIN,
            MessageType.HEARTBEAT,
            MessageType.MISSING_ALERT,
            MessageType.RESPONDER_CLAIM,
            MessageType.MEDIA_HEADER,
            MessageType.MEDIA_CHUNK,
            MessageType.MEDIA_ACK -> {
                _inboundPackets.emit(
                    InboundPacket(
                        message = message,
                        fromSocketId = session.socketId,
                        fromIp = session.remoteIp
                    )
                )
            }

            null -> Unit
        }
    }

    fun sendBatchPrioritized(
        messages: List<ProtocolMessage>,
        excludeSocketId: String? = null,
        isForward: Boolean = false
    ): Int {
        val sorted = messages.sortedBy { PriorityPacketScheduler.rankFor(it) }
        var sentTotal = 0
        for (msg in sorted) {
            if (broadcast(msg, excludeSocketId = excludeSocketId, isForward = isForward) > 0) {
                sentTotal++
            }
        }
        return sentTotal
    }

    fun broadcast(message: ProtocolMessage, excludeSocketId: String? = null, isForward: Boolean = false): Int {
        if (sessions.isEmpty()) return 0
        if (isForward && !routingPolicy.shouldForwardFrame(message, deviceIdProvider())) {
            return 0
        }
        val targetCount = sessions.keys.count { it != excludeSocketId }
        if (targetCount <= 0) return 0
        scheduler.enqueue(
            message = message,
            targetSocketId = null,
            excludeSocketId = excludeSocketId,
            isForward = isForward
        )
        writerWake.trySend(Unit)
        return targetCount
    }

    fun sendToSocket(socketId: String, message: ProtocolMessage): Boolean {
        if (!sessions.containsKey(socketId)) return false
        scheduler.enqueue(
            message = message,
            targetSocketId = socketId,
            excludeSocketId = null,
            isForward = false
        )
        writerWake.trySend(Unit)
        return true
    }

    fun pendingQueueSize(): Int = scheduler.size()

    private fun publishPeers() {
        val peers = sessions.values.map {
            ConnectedTcpPeer(
                socketId = it.socketId,
                remoteIp = it.remoteIp,
                deviceId = it.deviceId,
                displayName = it.displayName,
                connectedAtMs = it.connectedAtMs
            )
        }
        _status.update { it.copy(connectedPeers = peers) }
    }
}
