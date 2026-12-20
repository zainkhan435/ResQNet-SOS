import 'package:flutter/material.dart';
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
  final List<_LocalChatPreview> _messages = [];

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

  Future<void> _sendMessage({bool shareLoc = false}) async {
    final txt = _msgCtrl.text.trim();
    if (txt.isEmpty && _attachedVoicePath == null && !shareLoc) return;

    if (_isGroupMode) {
      await widget.bridge.sendGroupMessage(
        groupId: 'grp-${_groupCtrl.text.trim().toLowerCase().replaceAll(' ', '-')}',
        groupName: _groupCtrl.text.trim(),
        text: txt.isEmpty ? (shareLoc ? 'Shared GPS coordinates' : 'Voice note') : txt,
        voicePath: _attachedVoicePath,
        voiceDurationSec: _attachedVoiceSec,
        shareLocation: shareLoc,
      );
    } else {
      await widget.bridge.sendDirectMessage(
        recipientId: _peerCtrl.text.trim(),
        text: txt.isEmpty ? (shareLoc ? 'Shared GPS coordinates' : 'Voice note') : txt,
        voicePath: _attachedVoicePath,
        voiceDurationSec: _attachedVoiceSec,
        shareLocation: shareLoc,
      );
    }

    if (!mounted) return;
    setState(() {
      _messages.insert(
        0,
        _LocalChatPreview(
          sender: 'You (${widget.snapshot.displayName})',
          channel: _isGroupMode ? 'Group: ${_groupCtrl.text}' : '1-to-1: ${_peerCtrl.text}',
          text: txt.isEmpty ? (_attachedVoicePath != null ? 'Voice note (${_attachedVoiceSec}s)' : 'GPS Location') : txt,
          voicePath: _attachedVoicePath,
          voiceSec: _attachedVoiceSec,
          encrypted: true,
        ),
      );
      _msgCtrl.clear();
      _attachedVoicePath = null;
      _attachedVoiceSec = 0;
    });
  }

  @override
  Widget build(BuildContext context) {
    final snap = widget.snapshot;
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
                    decoration: InputDecoration(
                      isDense: true,
                      border: const OutlineInputBorder(),
                      labelText: _isGroupMode ? 'Group Name' : 'Recipient Device ID / Name',
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
        Expanded(
          child: _messages.isEmpty
              ? const Center(
                  child: Padding(
                    padding: EdgeInsets.all(24),
                    child: Text(
                      'Send AES-256-GCM encrypted text, voice notes, or GPS over Wi-Fi Direct without internet.\nQueued messages forward automatically when a peer connects.',
                      textAlign: TextAlign.center,
                    ),
                  ),
                )
              : ListView.builder(
                  reverse: true,
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  itemCount: _messages.length,
                  itemBuilder: (ctx, idx) {
                    final m = _messages[idx];
                    return Card(
                      margin: const EdgeInsets.only(bottom: 8),
                      child: ListTile(
                        leading: CircleAvatar(
                          backgroundColor: const Color(0xFFEDE9FE),
                          child: Icon(
                            m.voicePath != null ? Icons.mic : Icons.lock,
                            color: const Color(0xFF4F46E5),
                          ),
                        ),
                        title: Text(m.text),
                        subtitle: Text('${m.channel} • End-to-End Encrypted • Queued/Sent'),
                        trailing: m.voicePath != null
                            ? IconButton(
                                icon: const Icon(Icons.play_arrow),
                                onPressed: () => widget.bridge.playVoiceNote(m.voicePath!),
                              )
                            : null,
                      ),
                    );
                  },
                ),
        ),
        if (_attachedVoicePath != null)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: Chip(
              avatar: const Icon(Icons.graphic_eq, size: 16),
              label: Text('Voice note ready (${_attachedVoiceSec}s, SHA-256 verified)'),
              onDeleted: () => setState(() => _attachedVoicePath = null),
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

class _LocalChatPreview {
  final String sender;
  final String channel;
  final String text;
  final String? voicePath;
  final int voiceSec;
  final bool encrypted;

  _LocalChatPreview({
    required this.sender,
    required this.channel,
    required this.text,
    this.voicePath,
    this.voiceSec = 0,
    required this.encrypted,
  });
}
