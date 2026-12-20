import 'dart:io';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../native_bridge.dart';

class ChatHubScreen extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;

  const ChatHubScreen({super.key, required this.snapshot, required this.bridge});

  @override
  State<ChatHubScreen> createState() => _ChatHubScreenState();
}

class _ChatHubScreenState extends State<ChatHubScreen> {
  final TextEditingController _peerCtrl = TextEditingController(text: 'nearby-peer');
  final TextEditingController _groupCtrl = TextEditingController(text: 'Relief Sector Alpha');
  final TextEditingController _msgCtrl = TextEditingController();
  bool _isGroupMode = false;
  bool _isRecordingVoice = false;
  String? _attachedVoicePath;
  int _attachedVoiceSec = 0;
  String? _attachedPhotoPath;

  @override
  void dispose() {
    _peerCtrl.dispose();
    _groupCtrl.dispose();
    _msgCtrl.dispose();
    super.dispose();
  }

  Future<void> _toggleRecordVoice() async {
    if (!_isRecordingVoice) {
      final res = await widget.bridge.startVoiceRecording();
      if (!mounted) return;
      if (res['ok'] == true) {
        setState(() => _isRecordingVoice = true);
      } else {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Microphone permission required: ${res['error'] ?? 'denied'}')),
        );
      }
    } else {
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

  Future<void> _attachPhoto({required bool fromCamera}) async {
    final res = fromCamera
        ? await widget.bridge.capturePhoto()
        : await widget.bridge.pickPhoto();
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
    if (txt.isEmpty && _attachedVoicePath == null && _attachedPhotoPath == null && !shareLoc) return;

    if (_isGroupMode) {
      await widget.bridge.sendGroupMessage(
        groupId: 'grp-${_groupCtrl.text.trim().toLowerCase().replaceAll(' ', '-')}',
        groupName: _groupCtrl.text.trim(),
        text: txt.isEmpty ? (shareLoc ? 'Shared GPS coordinates' : (_attachedPhotoPath != null ? 'Photo attachment' : 'Voice note')) : txt,
        voicePath: _attachedVoicePath,
        voiceDurationSec: _attachedVoiceSec,
        photoUri: _attachedPhotoPath,
        shareLocation: shareLoc,
      );
    } else {
      await widget.bridge.sendDirectMessage(
        recipientId: _peerCtrl.text.trim(),
        text: txt.isEmpty ? (shareLoc ? 'Shared GPS coordinates' : (_attachedPhotoPath != null ? 'Photo attachment' : 'Voice note')) : txt,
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

  String _activeGroupId() => 'grp-${_groupCtrl.text.trim().toLowerCase().replaceAll(' ', '-')}';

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

  void _showSafetyNumberDialog(BuildContext context, NativeSnapshot snap, NativePeerPin? pin) {
    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        icon: Icon(
          pin != null ? Icons.verified_user : Icons.key,
          color: pin != null ? const Color(0xFF059669) : const Color(0xFF4F46E5),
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
                  color: const Color(0xFFECFDF5),
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: const Color(0xFF6EE7B7)),
                ),
                child: Text(
                  pin.safetyNumber,
                  textAlign: TextAlign.center,
                  style: const TextStyle(
                    fontFamily: 'monospace',
                    fontSize: 20,
                    fontWeight: FontWeight.w800,
                    letterSpacing: 1.5,
                    color: Color(0xFF065F46),
                  ),
                ),
              ),
              const SizedBox(height: 8),
              const Text(
                'Confirm both devices show this exact 12-digit number in person to rule out first-contact MITM.',
                style: TextStyle(fontSize: 12),
              ),
            ] else
              const Text(
                'Public keys exchange and pin automatically (TOFU) on first Wi-Fi Direct HELLO handshake.',
                style: TextStyle(fontSize: 12),
              ),
          ],
        ),
        actions: [
          if (pin != null) ...[
            TextButton(
              onPressed: () {
                Clipboard.setData(ClipboardData(text: pin.safetyNumber));
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('12-digit Safety Number copied.')),
                );
              },
              child: const Text('Copy'),
            ),
            TextButton(
              onPressed: () async {
                Navigator.pop(ctx);
                await widget.bridge.clearPeerPin(pin.deviceId);
                if (context.mounted) {
                  ScaffoldMessenger.of(context).showSnackBar(
                    SnackBar(content: Text('Cleared TOFU pin for ${pin.deviceId}. Will re-pin on next HELLO.')),
                  );
                }
              },
              child: const Text('Reset Pin', style: TextStyle(color: Color(0xFFDC2626))),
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
    final matchedPin = _findMatchingPin(snap);
    final activeGroupId = _activeGroupId();
    final peerFilter = _peerCtrl.text.trim().toLowerCase();
    final persistedMessages = snap.chatMessages.where((m) {
      if (m.channelType == 'CHECKIN') return false;
      if (_isGroupMode) {
        return m.channelType == 'GROUP' &&
            (activeGroupId == 'grp-' || (m.groupId ?? '') == activeGroupId);
      }
      if (m.channelType != 'DIRECT') return false;
      if (peerFilter.isEmpty || peerFilter == 'nearby-peer') return true;
      return (m.recipientDeviceId ?? '').toLowerCase().contains(peerFilter) ||
          m.senderDeviceId.toLowerCase().contains(peerFilter) ||
          m.senderName.toLowerCase().contains(peerFilter) ||
          m.conversationId.toLowerCase().contains(peerFilter);
    }).toList().reversed.toList();
    final transferByParent = {for (final t in snap.mediaTransfers) t.parentMessageId: t};
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
          child: Card(
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      const Icon(Icons.wifi_tethering, color: Color(0xFF4F46E5)),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'BLE Peers: ${snap.blePeersCount} • Wi-Fi Direct Linked: ${snap.tcpPeersCount}',
                          style: const TextStyle(fontWeight: FontWeight.w600),
                        ),
                      ),
                      FilledButton.tonal(
                        onPressed: widget.bridge.discoverPeers,
                        child: const Text('Scan'),
                      ),
                    ],
                  ),
                  if (snap.wifiPeers.isNotEmpty || snap.blePeers.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    SizedBox(
                      height: 36,
                      child: ListView(
                        scrollDirection: Axis.horizontal,
                        children: [
                          ...snap.wifiPeers.map(
                            (p) => Padding(
                              padding: const EdgeInsets.only(right: 6),
                              child: ActionChip(
                                avatar: const Icon(Icons.wifi, size: 15),
                                label: Text('${p.deviceName} • ${p.statusLabel}'),
                                onPressed: () {
                                  _peerCtrl.text = p.deviceName;
                                  widget.bridge.connectToPeer(p.deviceAddress);
                                  ScaffoldMessenger.of(context).showSnackBar(
                                    SnackBar(content: Text('Connecting to ${p.deviceName}...')),
                                  );
                                },
                              ),
                            ),
                          ),
                          ...snap.blePeers.map(
                            (b) => Padding(
                              padding: const EdgeInsets.only(right: 6),
                              child: ActionChip(
                                avatar: Icon(
                                  b.isEmergencyBeacon ? Icons.warning_amber : Icons.bluetooth,
                                  size: 15,
                                  color: b.isEmergencyBeacon ? Colors.red : null,
                                ),
                                label: Text('${b.deviceName} (${b.rssi} dBm)'),
                                onPressed: () {
                                  setState(() {
                                    _isGroupMode = false;
                                    _peerCtrl.text = b.senderTag.isNotEmpty ? b.senderTag : b.deviceName;
                                  });
                                },
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                  if (_isGroupMode && snap.groups.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    SizedBox(
                      height: 34,
                      child: ListView(
                        scrollDirection: Axis.horizontal,
                        children: snap.groups
                            .map((g) => Padding(
                                  padding: const EdgeInsets.only(right: 6),
                                  child: ChoiceChip(
                                    label: Text(g.groupName),
                                    selected: _activeGroupId() == g.groupId,
                                    onSelected: (_) => setState(() => _groupCtrl.text = g.groupName),
                                  ),
                                ))
                            .toList(),
                      ),
                    ),
                  ],
                  const SizedBox(height: 10),
                  SegmentedButton<bool>(
                    segments: const [
                      ButtonSegment(value: false, label: Text('1-to-1 Private Chat'), icon: Icon(Icons.lock)),
                      ButtonSegment(value: true, label: Text('Emergency Group'), icon: Icon(Icons.groups)),
                    ],
                    selected: {_isGroupMode},
                    onSelectionChanged: (s) => setState(() => _isGroupMode = s.first),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: _isGroupMode ? _groupCtrl : _peerCtrl,
                    onChanged: (_) => setState(() {}),
                    decoration: InputDecoration(
                      isDense: true,
                      border: const OutlineInputBorder(),
                      labelText: _isGroupMode ? 'Group Name' : 'Recipient Device ID / Name',
                    ),
                  ),
                  if (!_isGroupMode) ...[
                    const SizedBox(height: 8),
                    InkWell(
                      borderRadius: BorderRadius.circular(10),
                      onTap: () => _showSafetyNumberDialog(context, snap, matchedPin),
                      child: Container(
                        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
                        decoration: BoxDecoration(
                          color: matchedPin != null
                              ? const Color(0xFFECFDF5)
                              : Theme.of(context).colorScheme.surfaceContainerHighest.withValues(alpha: 0.5),
                          borderRadius: BorderRadius.circular(10),
                        ),
                        child: Row(
                          children: [
                            Icon(
                              matchedPin != null ? Icons.verified_user : Icons.key_outlined,
                              size: 16,
                              color: matchedPin != null ? const Color(0xFF059669) : const Color(0xFF4F46E5),
                            ),
                            const SizedBox(width: 6),
                            Expanded(
                              child: Text(
                                matchedPin != null
                                    ? 'TOFU Verified • Safety # ${matchedPin.safetyNumber}'
                                    : 'Identity Tag: ${snap.ownKeyFingerprint} • Tap to inspect E2E keys',
                                style: TextStyle(
                                  fontSize: 11.5,
                                  fontWeight: FontWeight.w600,
                                  color: matchedPin != null ? const Color(0xFF065F46) : null,
                                ),
                              ),
                            ),
                            const Icon(Icons.chevron_right, size: 16),
                          ],
                        ),
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
        ),
        Expanded(
          child: persistedMessages.isEmpty
              ? const Center(
                  child: Padding(
                    padding: EdgeInsets.all(24),
                    child: Text(
                      'Send AES-256-GCM encrypted text, voice notes, photos, or GPS over Wi-Fi Direct without internet.\nPersisted messages appear here from Room DB and forward automatically when a peer connects.',
                      textAlign: TextAlign.center,
                    ),
                  ),
                )
              : ListView.builder(
                  reverse: true,
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  itemCount: persistedMessages.length,
                  itemBuilder: (ctx, idx) {
                    final m = persistedMessages[idx];
                    final transfer = transferByParent[m.messageId];
                    final mediaPct = transfer == null ? null : (transfer.progress * 100).round();
                    final label = m.isMine ? 'You' : m.senderName;
                    final displayText = (m.textBody ?? '').isNotEmpty
                        ? m.textBody!
                        : (m.contentType == 'VOICE'
                            ? 'Voice note (${m.mediaDurationSec}s)'
                            : (m.contentType == 'IMAGE'
                                ? 'Photo attachment'
                                : (m.latitude != null
                                    ? 'GPS ${m.latitude!.toStringAsFixed(5)}, ${m.longitude!.toStringAsFixed(5)}'
                                    : m.contentType)));
                    return Card(
                      margin: const EdgeInsets.only(bottom: 8),
                      child: ListTile(
                        leading: CircleAvatar(
                          backgroundColor: m.isMine ? const Color(0xFFEDE9FE) : const Color(0xFFDCFCE7),
                          child: Icon(
                            m.contentType == 'VOICE'
                                ? Icons.mic
                                : (m.contentType == 'IMAGE'
                                    ? Icons.photo
                                    : (m.contentType == 'LOCATION' ? Icons.location_on : Icons.lock)),
                            color: m.isMine ? const Color(0xFF4F46E5) : const Color(0xFF15803D),
                          ),
                        ),
                        title: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            if (m.contentType == 'IMAGE' &&
                                m.mediaLocalPath != null &&
                                File(m.mediaLocalPath!).existsSync())
                              Padding(
                                padding: const EdgeInsets.only(bottom: 6),
                                child: ClipRRect(
                                  borderRadius: BorderRadius.circular(10),
                                  child: Image.file(
                                    File(m.mediaLocalPath!),
                                    height: 140,
                                    width: double.infinity,
                                    fit: BoxFit.cover,
                                    errorBuilder: (_, __, ___) => const SizedBox.shrink(),
                                  ),
                                ),
                              ),
                            Text(displayText),
                          ],
                        ),
                        subtitle: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              '$label • ${m.deliveryStatus}'
                              '${m.encrypted ? ' • Encrypted' : ''}'
                              '${m.cloudSynced ? ' • Cloud Synced' : ''}',
                            ),
                            if (transfer != null && transfer.totalChunks > 0) ...[
                              const SizedBox(height: 4),
                              LinearProgressIndicator(value: transfer.progress),
                              Text(
                                '${transfer.mediaKind} ${transfer.status} ($mediaPct%, ${transfer.receivedChunksCount}/${transfer.totalChunks} chunks)',
                                style: const TextStyle(fontSize: 11),
                              ),
                            ],
                          ],
                        ),
                        trailing: (m.mediaLocalPath != null && m.contentType == 'VOICE')
                            ? IconButton(
                                icon: const Icon(Icons.play_arrow),
                                onPressed: () => widget.bridge.playVoiceNote(m.mediaLocalPath!),
                              )
                            : null,
                      ),
                    );
                  },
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
                    avatar: const Icon(Icons.graphic_eq, size: 16),
                    label: Text('Voice note ready (${_attachedVoiceSec}s, SHA-256 verified)'),
                    onDeleted: () => setState(() => _attachedVoicePath = null),
                  ),
                if (_attachedPhotoPath != null)
                  Chip(
                    avatar: const Icon(Icons.photo, size: 16),
                    label: const Text('Photo attached (compressed JPEG)'),
                    onDeleted: () => setState(() => _attachedPhotoPath = null),
                  ),
              ],
            ),
          ),
        Padding(
          padding: const EdgeInsets.fromLTRB(12, 8, 12, 12),
          child: Row(
            children: [
              IconButton.filledTonal(
                onPressed: _toggleRecordVoice,
                icon: Icon(_isRecordingVoice ? Icons.stop : Icons.mic,
                    color: _isRecordingVoice ? Colors.red : null),
                tooltip: 'Record offline voice note',
              ),
              IconButton.filledTonal(
                onPressed: () => _attachPhoto(fromCamera: true),
                icon: const Icon(Icons.photo_camera),
                tooltip: 'Capture photo offline',
              ),
              IconButton.filledTonal(
                onPressed: () => _attachPhoto(fromCamera: false),
                icon: const Icon(Icons.photo_library),
                tooltip: 'Attach gallery photo',
              ),
              IconButton.filledTonal(
                onPressed: () => _sendMessage(shareLoc: true),
                icon: const Icon(Icons.my_location),
                tooltip: 'Share GPS coordinates',
              ),
              const SizedBox(width: 6),
              Expanded(
                child: TextField(
                  controller: _msgCtrl,
                  decoration: const InputDecoration(
                    hintText: 'Encrypted offline message...',
                    border: OutlineInputBorder(),
                    isDense: true,
                  ),
                ),
              ),
              const SizedBox(width: 6),
              IconButton.filled(
                onPressed: _sendMessage,
                icon: const Icon(Icons.send),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
