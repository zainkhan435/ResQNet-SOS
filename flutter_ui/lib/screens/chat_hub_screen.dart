import 'dart:async';
import 'dart:io';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../native_bridge.dart';
import '../theme/resqnet_theme.dart';
import '../widgets/interactions.dart';
import '../widgets/motion.dart';
import '../widgets/navigation_chrome.dart';

class ChatHubScreen extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;
  final String? initialPeerId;
  final String? initialPeerName;
  final int initialSegment;

  const ChatHubScreen({
    super.key,
    required this.snapshot,
    required this.bridge,
    this.initialPeerId,
    this.initialPeerName,
    this.initialSegment = 0,
  });

  @override
  State<ChatHubScreen> createState() => _ChatHubScreenState();
}

class _ChatHubScreenState extends State<ChatHubScreen> {
  late int _segment; // 0 = Private 1-to-1, 1 = Wi-Fi Direct Emergency, 2 = Groups
  final TextEditingController _peerCtrl = TextEditingController(text: 'nearby-peer');
  final TextEditingController _groupCtrl = TextEditingController(text: 'Relief Sector Alpha');
  final TextEditingController _msgCtrl = TextEditingController();

  bool _isRecordingVoice = false;
  double _recordingLevel = 0.25;
  Timer? _recordAmpTimer;
  String? _attachedVoicePath;
  int _attachedVoiceSec = 0;
  String? _attachedPhotoPath;

  String? _playingPath;
  bool _audioPlaying = false;
  bool _audioPaused = false;
  double _audioProgress = 0.0;
  Timer? _playbackPollTimer;

  final Map<String, String> _transcriptsByMsgId = {};
  final Set<String> _transcribingIds = {};
  String? _lastMarkedConvId;
  int _sendErrorTick = 0;
  bool _showSearch = false;
  final TextEditingController _searchCtrl = TextEditingController();

  @override
  void initState() {
    super.initState();
    _segment = widget.initialSegment;
    if (widget.initialPeerId != null && widget.initialPeerId!.trim().isNotEmpty) {
      _peerCtrl.text = widget.initialPeerId!.trim();
    }
    _markUnreadConversationIfAny();
  }

  @override
  void didUpdateWidget(covariant ChatHubScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.initialPeerId != oldWidget.initialPeerId &&
        widget.initialPeerId != null &&
        widget.initialPeerId!.trim().isNotEmpty) {
      setState(() {
        _segment = widget.initialSegment;
        _peerCtrl.text = widget.initialPeerId!.trim();
      });
    }
    _markUnreadConversationIfAny();
  }

  @override
  void dispose() {
    _recordAmpTimer?.cancel();
    _playbackPollTimer?.cancel();
    _peerCtrl.dispose();
    _groupCtrl.dispose();
    _msgCtrl.dispose();
    _searchCtrl.dispose();
    super.dispose();
  }

  String _activeGroupId() =>
      'grp-${_groupCtrl.text.trim().toLowerCase().replaceAll(RegExp(r'\s+'), '-')}';

  void _markUnreadConversationIfAny() {
    final msgs = _filteredMessages(widget.snapshot);
    final hasUnreadIncoming = msgs.any((m) => !m.isMine && m.deliveryStatus != 'READ');
    if (!hasUnreadIncoming) return;
    final convId = msgs.firstWhere((m) => !m.isMine && m.deliveryStatus != 'READ').conversationId;
    if (convId.isEmpty || convId == _lastMarkedConvId) return;
    _lastMarkedConvId = convId;
    widget.bridge.markConversationRead(convId);
  }

  List<NativeChatMessage> _filteredMessages(NativeSnapshot snap) {
    final peerFilter = _peerCtrl.text.trim().toLowerCase();
    final activeGroupId = _activeGroupId();
    final query = _searchCtrl.text.trim().toLowerCase();
    return snap.chatMessages.where((m) {
      if (m.channelType == 'CHECKIN') return false;
      if (query.isNotEmpty) {
        final hay = '${m.senderName} ${m.textBody ?? ''} ${m.contentType}'.toLowerCase();
        if (!hay.contains(query)) return false;
      }
      if (_segment == 2) {
        return m.channelType == 'GROUP' &&
            (activeGroupId == 'grp-' || (m.groupId ?? '') == activeGroupId || m.conversationId == activeGroupId);
      }
      if (_segment == 1) {
        return m.channelType == 'WIFI_DIRECT_EMERGENCY';
      }
      if (m.channelType != 'DIRECT') return false;
      if (peerFilter.isEmpty || peerFilter == 'nearby-peer') return true;
      return (m.recipientDeviceId ?? '').toLowerCase().contains(peerFilter) ||
          m.senderDeviceId.toLowerCase().contains(peerFilter) ||
          m.senderName.toLowerCase().contains(peerFilter) ||
          m.conversationId.toLowerCase().contains(peerFilter);
    }).toList().reversed.toList();
  }

  NativePeerPin? _findMatchingPin(NativeSnapshot snap) {
    final target = _peerCtrl.text.trim().toLowerCase();
    if (target.isEmpty || snap.peerPins.isEmpty) return null;
    for (final p in snap.peerPins) {
      if (p.deviceId.toLowerCase() == target || p.deviceId.toLowerCase().contains(target)) {
        return p;
      }
    }
    return snap.peerPins.length == 1 && target == 'nearby-peer' ? snap.peerPins.first : null;
  }

  Future<void> _toggleRecordVoice() async {
    if (!_isRecordingVoice) {
      final res = await widget.bridge.startVoiceRecording();
      if (!mounted) return;
      if (res['ok'] == true) {
        setState(() {
          _isRecordingVoice = true;
          _recordingLevel = 0.25;
        });
        _recordAmpTimer?.cancel();
        _recordAmpTimer = Timer.periodic(const Duration(milliseconds: 140), (_) async {
          final amp = await widget.bridge.getRecordingAmplitude();
          if (!mounted || !_isRecordingVoice) return;
          setState(() => _recordingLevel = amp);
        });
      } else {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Microphone permission required: ${res['error'] ?? 'denied'}')),
        );
      }
    } else {
      _recordAmpTimer?.cancel();
      final res = await widget.bridge.stopVoiceRecording();
      if (!mounted) return;
      setState(() {
        _isRecordingVoice = false;
        if (res['ok'] == true) {
          _attachedVoicePath = res['path']?.toString();
          _attachedVoiceSec = (res['durationSec'] as num?)?.toInt() ?? 1;
        }
      });
    }
  }

  Future<void> _toggleVoicePlayback(String path) async {
    if (_playingPath == path) {
      if (_audioPlaying && !_audioPaused) {
        await widget.bridge.pauseVoiceNote();
        if (!mounted) return;
        setState(() {
          _audioPlaying = false;
          _audioPaused = true;
        });
        return;
      }
      if (_audioPaused) {
        final ok = await widget.bridge.resumeVoiceNote();
        if (!mounted) return;
        if (ok) {
          setState(() {
            _audioPlaying = true;
            _audioPaused = false;
          });
          return;
        }
      }
    }
    await widget.bridge.playVoiceNote(path);
    if (!mounted) return;
    setState(() {
      _playingPath = path;
      _audioPlaying = true;
      _audioPaused = false;
      _audioProgress = 0.0;
    });
    _playbackPollTimer?.cancel();
    _playbackPollTimer = Timer.periodic(const Duration(milliseconds: 220), (_) async {
      final status = await widget.bridge.getAudioStatus();
      if (!mounted) return;
      final playing = status['playing'] == true;
      final paused = status['paused'] == true;
      final posMs = (status['positionMs'] as num?)?.toInt() ?? 0;
      final durMs = (status['durationMs'] as num?)?.toInt() ?? 0;
      setState(() {
        _audioPlaying = playing;
        _audioPaused = paused;
        if (durMs > 0) {
          _audioProgress = (posMs / durMs).clamp(0.0, 1.0);
        }
        if (!playing && !paused) {
          _audioProgress = 0.0;
          _playingPath = null;
          _playbackPollTimer?.cancel();
        }
      });
    });
  }

  Future<void> _transcribeAudio(NativeChatMessage msg) async {
    final path = msg.mediaLocalPath;
    if (path == null || path.isEmpty) return;
    setState(() => _transcribingIds.add(msg.messageId));
    final res = await widget.bridge.transcribeVoiceNote(path, widget.snapshot.preferredLanguage);
    if (!mounted) return;
    setState(() {
      _transcribingIds.remove(msg.messageId);
      final transcript = res['transcript']?.toString() ?? res['text']?.toString();
      if (transcript != null && transcript.trim().isNotEmpty) {
        _transcriptsByMsgId[msg.messageId] = transcript.trim();
      } else {
        _transcriptsByMsgId[msg.messageId] =
            res['note']?.toString() ?? res['error']?.toString() ?? 'Transcription unavailable offline.';
      }
    });
  }

  Future<void> _attachPhoto({required bool fromCamera}) async {
    final res = fromCamera ? await widget.bridge.capturePhoto() : await widget.bridge.pickPhoto();
    if (!mounted) return;
    if (res['ok'] == true && res['path'] != null) {
      setState(() => _attachedPhotoPath = res['path'].toString());
    } else if (res['error'] != null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Photo unavailable: ${res['error']}')),
      );
    }
  }

  Future<void> _sendMessage({bool shareLoc = false}) async {
    final txt = _msgCtrl.text.trim();
    if (_segment == 1) {
      if (txt.isEmpty) {
        setState(() => _sendErrorTick++);
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Enter an emergency text for Wi-Fi Direct TCP transfer.')),
        );
        return;
      }
      final res = await widget.bridge.sendWifiDirectEmergency(
        recipientId: _peerCtrl.text.trim() == 'nearby-peer' ? null : _peerCtrl.text.trim(),
        text: txt,
        includeLocation: true,
      );
      if (!mounted) return;
      if (res['ok'] == true) {
        setState(() => _msgCtrl.clear());
      } else {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Could not send: ${res['error'] ?? 'link required'}')),
        );
      }
      return;
    }

    if (txt.isEmpty && _attachedVoicePath == null && _attachedPhotoPath == null && !shareLoc) {
      setState(() => _sendErrorTick++);
      return;
    }
    final resolvedText = txt.isEmpty
        ? (shareLoc
            ? 'Shared GPS coordinates'
            : (_attachedPhotoPath != null ? 'Photo attachment' : 'Voice note'))
        : txt;

    if (_segment == 2) {
      await widget.bridge.sendGroupMessage(
        groupId: _activeGroupId(),
        groupName: _groupCtrl.text.trim().isEmpty ? 'Relief Sector Alpha' : _groupCtrl.text.trim(),
        text: resolvedText,
        voicePath: _attachedVoicePath,
        voiceDurationSec: _attachedVoiceSec,
        photoUri: _attachedPhotoPath,
        shareLocation: shareLoc,
      );
    } else {
      await widget.bridge.sendDirectMessage(
        recipientId: _peerCtrl.text.trim().isEmpty ? 'nearby-peer' : _peerCtrl.text.trim(),
        text: resolvedText,
        voicePath: _attachedVoicePath,
        voiceDurationSec: _attachedVoiceSec,
        photoUri: _attachedPhotoPath,
        shareLocation: shareLoc,
      );
    }
    if (!mounted) return;
    setState(() {
      _msgCtrl.clear();
      _attachedVoicePath = null;
      _attachedVoiceSec = 0;
      _attachedPhotoPath = null;
    });
  }

  void _showPhotoLightbox(BuildContext context, String path, String title) {
    showDialog(
      context: context,
      builder: (ctx) => Dialog(
        backgroundColor: Colors.black,
        insetPadding: const EdgeInsets.all(16),
        child: Stack(
          children: [
            InteractiveViewer(
              child: Center(
                child: Image.file(
                  File(path),
                  fit: BoxFit.contain,
                  errorBuilder: (_, _, _) => const Padding(
                    padding: EdgeInsets.all(24),
                    child: Text('Image file unavailable', style: TextStyle(color: Colors.white)),
                  ),
                ),
              ),
            ),
            Positioned(
              top: 8,
              left: 12,
              right: 8,
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      title,
                      style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w600),
                      overflow: TextOverflow.ellipsis,
                    ),
                  ),
                  IconButton(
                    icon: const Icon(Icons.close, color: Colors.white),
                    onPressed: () => Navigator.pop(ctx),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  void _showSafetyNumberDialog(BuildContext context, NativeSnapshot snap, NativePeerPin? pin) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        icon: Icon(
          pin != null ? Icons.verified_user_rounded : Icons.key_rounded,
          color: pin != null ? ResQNetColors.safeGreen : ResQNetColors.cobalt,
        ),
        title: Text(pin != null ? 'Verify Peer Safety Number' : 'Your Offline Identity Key'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Own EC P-256 Tag: ${snap.ownKeyFingerprint}',
              style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
            ),
            const SizedBox(height: 10),
            if (pin != null) ...[
              Text('Peer: ${pin.deviceId} (Key ${pin.keyTag})'),
              const SizedBox(height: 8),
              Container(
                width: double.infinity,
                padding: const EdgeInsets.symmetric(vertical: 12, horizontal: 14),
                decoration: BoxDecoration(
                  color: dark ? ResQNetColors.safeGreenDarkSoft : ResQNetColors.safeGreenSoft,
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: ResQNetColors.safeGreen.withValues(alpha: 0.4)),
                ),
                child: Text(
                  pin.safetyNumber,
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    fontFamily: 'monospace',
                    fontSize: 20,
                    fontWeight: FontWeight.w800,
                    letterSpacing: 1.5,
                    color: ResQNetColors.safeGreen,
                  ),
                ),
              ),
              const SizedBox(height: 8),
              const Text(
                'Confirm both phones show this exact 12-digit number in person to verify zero first-contact tampering.',
                style: TextStyle(fontSize: 12),
              ),
            ] else
              const Text(
                'ECDH P-256 keys exchange and pin (TOFU) automatically when a Wi-Fi Direct TCP session opens.',
                style: TextStyle(fontSize: 12),
              ),
          ],
        ),
        actions: [
          if (pin != null) ...[
            CopyFeedbackButton(
              value: pin.safetyNumber,
              label: 'Copy Safety #',
              snackbarMessage: '12-digit Safety Number copied.',
            ),
            TextButton(
              onPressed: () async {
                Navigator.pop(ctx);
                await widget.bridge.clearPeerPin(pin.deviceId);
              },
              child: const Text('Reset Pin', style: TextStyle(color: ResQNetColors.emergencyRed)),
            ),
          ],
          FilledButton(onPressed: () => Navigator.pop(ctx), child: const Text('Done')),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final snap = widget.snapshot;
    final dark = Theme.of(context).brightness == Brightness.dark;
    final textPrimary = dark ? ResQNetColors.darkTextPrimary : ResQNetColors.lightTextPrimary;
    final textSecondary = dark ? ResQNetColors.darkTextSecondary : ResQNetColors.lightTextSecondary;
    final border = dark ? ResQNetColors.darkBorder : ResQNetColors.lightBorder;
    final subtle = dark ? ResQNetColors.darkSubtle : ResQNetColors.lightSubtle;

    final matchedPin = _findMatchingPin(snap);
    final persistedMessages = _filteredMessages(snap);
    final transferByParent = {for (final t in snap.mediaTransfers) t.parentMessageId: t};

    return SafeArea(
      bottom: false,
      child: Column(
        children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(ResQNetSpacing.base, ResQNetSpacing.md, ResQNetSpacing.base, 8),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text('Messages',
                            style: Theme.of(context).textTheme.headlineMedium?.copyWith(color: textPrimary)),
                        Text(
                          _segment == 1
                              ? 'Direct Wi-Fi Emergency over TCP (no BLE beacon or alarm)'
                              : 'Offline Room-backed E2E threads (${snap.tcpPeersCount} Wi-Fi Direct linked)',
                          style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                        ),
                      ],
                    ),
                  ),
                  IconButton.filledTonal(
                    tooltip: 'Search messages',
                    onPressed: () => setState(() => _showSearch = !_showSearch),
                    icon: Icon(_showSearch ? Icons.close_rounded : Icons.search_rounded, size: 19),
                  ),
                  const SizedBox(width: 6),
                  FilledButton.tonalIcon(
                    onPressed: widget.bridge.discoverPeers,
                    icon: const Icon(Icons.radar_rounded, size: 17),
                    label: const Text('Scan'),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              Container(
                padding: const EdgeInsets.all(4),
                decoration: BoxDecoration(
                  color: subtle,
                  borderRadius: BorderRadius.circular(ResQNetRadius.lg),
                  border: Border.all(color: border),
                ),
                child: Row(
                  children: [
                    _ThreadSegment(
                      label: 'Private 1-to-1',
                      selected: _segment == 0,
                      onTap: () => setState(() => _segment = 0),
                    ),
                    _ThreadSegment(
                      label: 'Wi-Fi Emergency',
                      selected: _segment == 1,
                      onTap: () => setState(() => _segment = 1),
                    ),
                    _ThreadSegment(
                      label: 'Groups',
                      selected: _segment == 2,
                      onTap: () => setState(() => _segment = 2),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 8),
              if (snap.tcpConnectedPeers.isNotEmpty || snap.wifiPeers.isNotEmpty || snap.blePeers.isNotEmpty || (_segment == 2 && snap.groups.isNotEmpty))
                SizedBox(
                  height: 36,
                  child: ListView(
                    scrollDirection: Axis.horizontal,
                    children: [
                      if (_segment == 2)
                        ...snap.groups.map((g) => Padding(
                              padding: const EdgeInsets.only(right: 6),
                              child: ChoiceChip(
                                label: Text(g.groupName),
                                selected: _activeGroupId() == g.groupId,
                                onSelected: (_) => setState(() => _groupCtrl.text = g.groupName),
                              ),
                            )),
                      if (_segment != 2) ...[
                        ...snap.tcpConnectedPeers.map((p) {
                          final id = p.deviceId ?? p.remoteIp;
                          return Padding(
                            padding: const EdgeInsets.only(right: 6),
                            child: ChoiceChip(
                              avatar: const Icon(Icons.link_rounded, size: 15, color: ResQNetColors.safeGreen),
                              label: Text(p.displayName ?? id),
                              selected: _peerCtrl.text.trim() == id,
                              onSelected: (_) => setState(() => _peerCtrl.text = id),
                            ),
                          );
                        }),
                        ...snap.wifiPeers.map((p) => Padding(
                              padding: const EdgeInsets.only(right: 6),
                              child: ActionChip(
                                avatar: const Icon(Icons.wifi_rounded, size: 15),
                                label: Text('${p.deviceName} • ${p.statusLabel}'),
                                onPressed: () {
                                  setState(() => _peerCtrl.text = p.deviceName);
                                  if (p.status != 0) widget.bridge.connectToPeer(p.deviceAddress);
                                },
                              ),
                            )),
                        ...snap.blePeers.map((b) => Padding(
                              padding: const EdgeInsets.only(right: 6),
                              child: ActionChip(
                                avatar: Icon(Icons.bluetooth_rounded, size: 15,
                                    color: b.isEmergencyBeacon ? ResQNetColors.emergencyRed : ResQNetColors.cobalt),
                                label: Text(b.deviceName),
                                onPressed: () => setState(() {
                                  _peerCtrl.text = b.senderTag.isNotEmpty ? b.senderTag : b.deviceName;
                                }),
                              ),
                            )),
                      ],
                    ],
                  ),
                ),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _segment == 2 ? _groupCtrl : _peerCtrl,
                      onChanged: (_) => setState(() {}),
                      decoration: InputDecoration(
                        labelText: _segment == 2
                            ? 'Group Channel'
                            : (_segment == 1 ? 'Target Wi-Fi Direct Peer (optional)' : 'Peer Device ID / Name'),
                      ),
                    ),
                  ),
                  if (_segment == 0) ...[
                    const SizedBox(width: 8),
                    ScaleTap(
                      onTap: () => _showSafetyNumberDialog(context, snap, matchedPin),
                      child: Container(
                        padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 11),
                        decoration: BoxDecoration(
                          color: matchedPin != null
                              ? (dark ? ResQNetColors.safeGreenDarkSoft : ResQNetColors.safeGreenSoft)
                              : subtle,
                          borderRadius: BorderRadius.circular(14),
                          border: Border.all(
                            color: matchedPin != null ? ResQNetColors.safeGreen.withValues(alpha: 0.4) : border,
                          ),
                        ),
                        child: Icon(
                          matchedPin != null ? Icons.verified_user_rounded : Icons.key_outlined,
                          size: 20,
                          color: matchedPin != null ? ResQNetColors.safeGreen : ResQNetColors.cobalt,
                        ),
                      ),
                    ),
                  ],
                ],
              ),
              if (_segment == 0) ...[
                const SizedBox(height: 4),
                GestureDetector(
                  onTap: () => _showSafetyNumberDialog(context, snap, matchedPin),
                  child: Text(
                    matchedPin != null
                        ? 'TOFU E2E Verified • Safety # ${matchedPin.safetyNumber} (Tap to inspect)'
                        : 'ECDH-P256 Identity Tag: ${snap.ownKeyFingerprint} • Tap key icon to verify peer',
                    style: Theme.of(context).textTheme.labelSmall?.copyWith(
                          color: matchedPin != null ? ResQNetColors.safeGreen : textSecondary,
                        ),
                  ),
                ),
              ],
            ],
          ),
        ),
        Expanded(
          child: persistedMessages.isEmpty
              ? Center(
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.all(24),
                    child: EmptyStateView(
                      icon: _segment == 1 ? Icons.wifi_tethering_rounded : Icons.lock_outline_rounded,
                      title: _segment == 1 ? 'No Wi-Fi Direct Emergency threads' : 'No encrypted messages yet',
                      subtitle: _segment == 1
                          ? 'Use this mode for urgent direct Wi-Fi TCP alerts without sending a BLE emergency beacon or alarm.'
                          : 'Messages save in Room DB immediately and deliver automatically over Wi-Fi Direct when linked.',
                    ),
                  ),
                )
              : ListView.builder(
                  reverse: true,
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 12),
                  itemCount: persistedMessages.length,
                  itemBuilder: (ctx, idx) {
                    final m = persistedMessages[idx];
                    final txtToCopy = (m.textBody ?? '').isNotEmpty
                        ? m.textBody!
                        : (m.latitude != null ? '${m.latitude}, ${m.longitude}' : m.contentType);
                    return LongPressActionMenu(
                      title: m.isMine ? 'Your message' : m.senderName,
                      actions: [
                        LongPressShortcutAction(
                          icon: Icons.copy_rounded,
                          label: 'Copy message text',
                          onTap: () {
                            Clipboard.setData(ClipboardData(text: txtToCopy));
                            ScaffoldMessenger.of(context).showSnackBar(
                              const SnackBar(content: Text('Copied to clipboard.')),
                            );
                          },
                        ),
                        if (m.mediaLocalPath != null && m.contentType == 'VOICE')
                          LongPressShortcutAction(
                            icon: Icons.auto_awesome_rounded,
                            label: 'Transcribe voice note with AI',
                            onTap: () => _transcribeAudio(m),
                          ),
                        if (m.isMine && (m.deliveryStatus == 'QUEUED' || m.deliveryStatus == 'FAILED'))
                          LongPressShortcutAction(
                            icon: Icons.refresh_rounded,
                            label: 'Retry offline delivery',
                            onTap: () {
                              widget.bridge.refreshPresenceNow();
                              ScaffoldMessenger.of(context).showSnackBar(
                                const SnackBar(content: Text('Retrying queued offline delivery...')),
                              );
                            },
                          ),
                      ],
                      child: _MessageBubble(
                        message: m,
                        transfer: transferByParent[m.messageId],
                        isPlaying: _playingPath == m.mediaLocalPath && _audioPlaying,
                        isPaused: _playingPath == m.mediaLocalPath && _audioPaused,
                        playbackProgress: _playingPath == m.mediaLocalPath ? _audioProgress : 0.0,
                        transcript: _transcriptsByMsgId[m.messageId],
                        transcribing: _transcribingIds.contains(m.messageId),
                        onTogglePlay: m.mediaLocalPath != null ? () => _toggleVoicePlayback(m.mediaLocalPath!) : null,
                        onTranscribe: (m.mediaLocalPath != null && m.contentType == 'VOICE')
                            ? () => _transcribeAudio(m)
                            : null,
                        onOpenPhoto: (m.mediaLocalPath != null && m.contentType == 'IMAGE')
                            ? () => _showPhotoLightbox(context, m.mediaLocalPath!, m.senderName)
                            : null,
                        onRetry: () {
                          widget.bridge.refreshPresenceNow();
                          ScaffoldMessenger.of(context).showSnackBar(
                            const SnackBar(content: Text('Retrying queued offline delivery...')),
                          );
                        },
                      ),
                    );
                  },
                ),
        ),
        if (_isRecordingVoice)
          Container(
            margin: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
            decoration: BoxDecoration(
              color: dark ? ResQNetColors.emergencyRedDarkSoft : ResQNetColors.emergencyRedSoft,
              borderRadius: BorderRadius.circular(14),
            ),
            child: Row(
              children: [
                const BreathingStatusDot(color: ResQNetColors.emergencyRed, animate: true),
                const SizedBox(width: 8),
                const Text('Recording voice note', style: TextStyle(fontWeight: FontWeight.w600)),
                const Spacer(),
                AudioWaveformBars(
                  level: _recordingLevel,
                  active: true,
                  activeColor: ResQNetColors.emergencyRed,
                  inactiveColor: ResQNetColors.emergencyRed.withValues(alpha: 0.25),
                  barCount: 16,
                ),
              ],
            ),
          ),
        if (_attachedVoicePath != null || _attachedPhotoPath != null)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: Wrap(
              spacing: 8,
              children: [
                if (_attachedVoicePath != null)
                  Chip(
                    avatar: const Icon(Icons.graphic_eq_rounded, size: 16),
                    label: Text('Voice note (${_attachedVoiceSec}s)'),
                    onDeleted: () => setState(() => _attachedVoicePath = null),
                  ),
                if (_attachedPhotoPath != null)
                  Chip(
                    avatar: const Icon(Icons.photo_rounded, size: 16),
                    label: const Text('Photo attached'),
                    onDeleted: () => setState(() => _attachedPhotoPath = null),
                  ),
              ],
            ),
          ),
        if (_showSearch)
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 4, 12, 6),
            child: BottomSearchPill(
              controller: _searchCtrl,
              hintText: 'Search messages...',
              onChanged: (_) => setState(() {}),
              onClear: () => setState(() => _showSearch = false),
            ),
          ),
        // Bottom composer sits cleanly above the FloatingPillNavBar (76px clearance)
        SafeArea(
          top: false,
          child: Padding(
            padding: const EdgeInsets.fromLTRB(10, 6, 10, 82),
            child: ShakeOnError(
              errorCount: _sendErrorTick,
              child: LiquidGlassSurface(
                borderRadius: BorderRadius.circular(28),
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
                child: Row(
                  children: [
                    if (_segment != 1)
                      _isRecordingVoice
                          ? IconButton(
                              onPressed: _toggleRecordVoice,
                              icon: const Icon(Icons.stop_circle_rounded),
                              color: ResQNetColors.emergencyRed,
                              tooltip: 'Stop recording',
                            )
                          : ExpandablePlusMenu(
                              accentColor: ResQNetColors.cobalt,
                              items: [
                                PlusMenuItem(
                                  icon: Icons.mic_none_rounded,
                                  label: 'Record Voice Note',
                                  color: ResQNetColors.emergencyRed,
                                  onTap: _toggleRecordVoice,
                                ),
                                PlusMenuItem(
                                  icon: Icons.photo_camera_outlined,
                                  label: 'Capture Photo',
                                  color: ResQNetColors.cobalt,
                                  onTap: () => _attachPhoto(fromCamera: true),
                                ),
                                PlusMenuItem(
                                  icon: Icons.photo_library_outlined,
                                  label: 'Choose from Gallery',
                                  color: ResQNetColors.indigo,
                                  onTap: () => _attachPhoto(fromCamera: false),
                                ),
                                PlusMenuItem(
                                  icon: Icons.my_location_rounded,
                                  label: 'Share GPS Location',
                                  color: ResQNetColors.safeGreen,
                                  onTap: () => _sendMessage(shareLoc: true),
                                ),
                              ],
                            ),
                    Expanded(
                      child: TextField(
                        controller: _msgCtrl,
                        minLines: 1,
                        maxLines: 3,
                        decoration: InputDecoration(
                          filled: false,
                          border: InputBorder.none,
                          enabledBorder: InputBorder.none,
                          focusedBorder: InputBorder.none,
                          hintText: _segment == 1 ? 'Urgent Wi-Fi Direct TCP message...' : 'Message...',
                          contentPadding: const EdgeInsets.symmetric(horizontal: 10, vertical: 10),
                        ),
                      ),
                    ),
                    const SizedBox(width: 4),
                    IconButton.filled(
                      style: IconButton.styleFrom(
                        backgroundColor: _segment == 1 ? ResQNetColors.directAmber : ResQNetColors.cobalt,
                        foregroundColor: Colors.white,
                      ),
                      onPressed: _sendMessage,
                      icon: const Icon(Icons.arrow_upward_rounded, size: 20),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ],
      ),
    );
  }
}

class _ThreadSegment extends StatelessWidget {
  final String label;
  final bool selected;
  final VoidCallback onTap;

  const _ThreadSegment({required this.label, required this.selected, required this.onTap});

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    return Expanded(
      child: GestureDetector(
        onTap: onTap,
        child: AnimatedContainer(
          duration: ResQNetMotion.quick,
          padding: const EdgeInsets.symmetric(vertical: 8, horizontal: 6),
          decoration: BoxDecoration(
            color: selected ? (dark ? ResQNetColors.darkSurface : ResQNetColors.lightSurface) : Colors.transparent,
            borderRadius: BorderRadius.circular(ResQNetRadius.md),
          ),
          child: Text(
            label,
            textAlign: TextAlign.center,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              fontSize: 12,
              fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
              color: selected
                  ? (dark ? ResQNetColors.darkTextPrimary : ResQNetColors.lightTextPrimary)
                  : (dark ? ResQNetColors.darkTextSecondary : ResQNetColors.lightTextSecondary),
            ),
          ),
        ),
      ),
    );
  }
}

class _MessageBubble extends StatelessWidget {
  final NativeChatMessage message;
  final NativeMediaTransfer? transfer;
  final bool isPlaying;
  final bool isPaused;
  final double playbackProgress;
  final String? transcript;
  final bool transcribing;
  final VoidCallback? onTogglePlay;
  final VoidCallback? onTranscribe;
  final VoidCallback? onOpenPhoto;
  final VoidCallback onRetry;

  const _MessageBubble({
    required this.message,
    required this.transfer,
    required this.isPlaying,
    required this.isPaused,
    required this.playbackProgress,
    required this.transcript,
    required this.transcribing,
    required this.onTogglePlay,
    required this.onTranscribe,
    required this.onOpenPhoto,
    required this.onRetry,
  });

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    final mine = message.isMine;
    final isWifiEmerg = message.channelType == 'WIFI_DIRECT_EMERGENCY';
    final bubbleColor = isWifiEmerg
        ? (dark ? ResQNetColors.directAmberDarkSoft : ResQNetColors.directAmberSoft)
        : (mine
            ? ResQNetColors.cobalt
            : (dark ? ResQNetColors.darkSurface : ResQNetColors.lightSurface));
    final fgColor = isWifiEmerg
        ? (dark ? ResQNetColors.darkTextPrimary : ResQNetColors.lightTextPrimary)
        : (mine ? Colors.white : (dark ? ResQNetColors.darkTextPrimary : ResQNetColors.lightTextPrimary));
    final metaColor = mine && !isWifiEmerg
        ? Colors.white.withValues(alpha: 0.78)
        : (dark ? ResQNetColors.darkTextSecondary : ResQNetColors.lightTextSecondary);

    final hasPhoto = message.contentType == 'IMAGE' &&
        message.mediaLocalPath != null &&
        File(message.mediaLocalPath!).existsSync();
    final hasVoice = message.contentType == 'VOICE' && message.mediaLocalPath != null;

    return Align(
      alignment: mine ? Alignment.centerRight : Alignment.centerLeft,
      child: ConstrainedBox(
        constraints: BoxConstraints(maxWidth: MediaQuery.of(context).size.width * 0.78),
        child: Container(
          margin: const EdgeInsets.only(bottom: 10),
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: bubbleColor,
            borderRadius: BorderRadius.only(
              topLeft: const Radius.circular(18),
              topRight: const Radius.circular(18),
              bottomLeft: Radius.circular(mine ? 18 : 5),
              bottomRight: Radius.circular(mine ? 5 : 18),
            ),
            border: mine && !isWifiEmerg
                ? null
                : Border.all(
                    color: isWifiEmerg
                        ? ResQNetColors.directAmber.withValues(alpha: 0.45)
                        : (dark ? ResQNetColors.darkBorder : ResQNetColors.lightBorder),
                  ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (!mine || isWifiEmerg)
                Padding(
                  padding: const EdgeInsets.only(bottom: 4),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      if (isWifiEmerg) ...[
                        const Icon(Icons.wifi_tethering_rounded, size: 13, color: ResQNetColors.directAmber),
                        const SizedBox(width: 4),
                      ],
                      Text(
                        isWifiEmerg ? '${message.senderName} • Wi-Fi Direct Emergency' : message.senderName,
                        style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, color: metaColor),
                      ),
                    ],
                  ),
                ),
              if (hasPhoto)
                GestureDetector(
                  onTap: onOpenPhoto,
                  child: Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: ClipRRect(
                      borderRadius: BorderRadius.circular(12),
                      child: Image.file(
                        File(message.mediaLocalPath!),
                        height: 150,
                        width: double.infinity,
                        fit: BoxFit.cover,
                        errorBuilder: (_, _, _) => const SizedBox.shrink(),
                      ),
                    ),
                  ),
                ),
              if (hasVoice) ...[
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 6),
                  decoration: BoxDecoration(
                    color: mine ? Colors.white.withValues(alpha: 0.14) : Colors.black.withValues(alpha: 0.04),
                    borderRadius: BorderRadius.circular(12),
                  ),
                  child: Row(
                    children: [
                      IconButton(
                        visualDensity: VisualDensity.compact,
                        onPressed: onTogglePlay,
                        icon: Icon(
                          isPlaying
                              ? Icons.pause_circle_filled_rounded
                              : Icons.play_circle_filled_rounded,
                          color: fgColor,
                        ),
                      ),
                      Expanded(
                        child: AudioWaveformBars(
                          active: isPlaying,
                          progress: playbackProgress,
                          activeColor: fgColor,
                          inactiveColor: fgColor.withValues(alpha: 0.35),
                          barCount: 18,
                        ),
                      ),
                      const SizedBox(width: 6),
                      Text('${message.mediaDurationSec}s',
                          style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, color: fgColor)),
                    ],
                  ),
                ),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 8,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    if (isPaused)
                      Text('Paused', style: TextStyle(fontSize: 11, color: metaColor)),
                    GestureDetector(
                      onTap: transcribing ? null : onTranscribe,
                      child: Container(
                        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                        decoration: BoxDecoration(
                          color: mine ? Colors.white.withValues(alpha: 0.18) : ResQNetColors.cobalt.withValues(alpha: 0.1),
                          borderRadius: BorderRadius.circular(8),
                        ),
                        child: Text(
                          transcribing ? 'Transcribing...' : 'Transcribe with AI',
                          style: TextStyle(
                            fontSize: 11,
                            fontWeight: FontWeight.w600,
                            color: mine ? Colors.white : ResQNetColors.cobalt,
                          ),
                        ),
                      ),
                    ),
                  ],
                ),
                if (transcript != null) ...[
                  const SizedBox(height: 6),
                  Text('AI Transcript: $transcript',
                      style: TextStyle(fontSize: 12, fontStyle: FontStyle.italic, color: fgColor)),
                ],
              ],
              if ((message.textBody ?? '').isNotEmpty)
                Text(
                  message.textBody!,
                  style: TextStyle(fontSize: 14.5, height: 1.35, color: fgColor),
                ),
              if (message.latitude != null && message.longitude != null) ...[
                const SizedBox(height: 6),
                Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(Icons.location_on_outlined, size: 13, color: metaColor),
                    const SizedBox(width: 4),
                    Text(
                      '${message.latitude!.toStringAsFixed(5)}, ${message.longitude!.toStringAsFixed(5)}'
                      '${message.accuracyMeters != null ? ' (±${message.accuracyMeters!.round()}m)' : ''}',
                      style: TextStyle(fontSize: 11, color: metaColor),
                    ),
                  ],
                ),
              ],
              if (transfer != null && transfer!.totalChunks > 0) ...[
                const SizedBox(height: 6),
                LinearProgressIndicator(value: transfer!.progress),
                const SizedBox(height: 2),
                Text(
                  '${transfer!.mediaKind} ${transfer!.status} • ${transfer!.receivedChunksCount}/${transfer!.totalChunks} chunks',
                  style: TextStyle(fontSize: 10.5, color: metaColor),
                ),
              ],
              const SizedBox(height: 6),
              Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  if (message.encrypted) ...[
                    Icon(Icons.lock_outline_rounded, size: 11, color: metaColor),
                    const SizedBox(width: 3),
                  ],
                  Text(
                    message.deliveryStatus,
                    style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w600, color: metaColor),
                  ),
                  if (message.cloudSynced) ...[
                    const SizedBox(width: 6),
                    Text('• Cloud', style: TextStyle(fontSize: 10.5, color: metaColor)),
                  ],
                  if (mine && (message.deliveryStatus == 'QUEUED' || message.deliveryStatus == 'FAILED')) ...[
                    const SizedBox(width: 8),
                    GestureDetector(
                      onTap: onRetry,
                      child: Text(
                        'Retry',
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          decoration: TextDecoration.underline,
                          color: mine && !isWifiEmerg ? Colors.white : ResQNetColors.cobalt,
                        ),
                      ),
                    ),
                  ],
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}
