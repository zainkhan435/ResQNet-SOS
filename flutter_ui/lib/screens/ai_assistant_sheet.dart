import 'package:flutter/material.dart';
import '../native_bridge.dart';
import '../theme/resqnet_theme.dart';
import '../widgets/interactions.dart';
import '../widgets/motion.dart';

class AiAssistantSheet extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;

  const AiAssistantSheet({super.key, required this.snapshot, required this.bridge});

  @override
  State<AiAssistantSheet> createState() => _AiAssistantSheetState();
}

class _AiAssistantSheetState extends State<AiAssistantSheet> {
  final TextEditingController _inputCtrl = TextEditingController();
  final List<_AiTurn> _turns = [];
  bool _loading = false;
  String _task = 'ASSIST';
  int _errorTick = 0;

  static const _suggestions = [
    'How do I send an SOS?',
    'How do I connect to another user?',
    'How do I send a message without internet?',
    'How does Wi-Fi Direct work?',
    'How do I use offline maps?',
    'What should I do during flooding?',
    'What should I do during an earthquake?',
  ];

  @override
  void dispose() {
    _inputCtrl.dispose();
    super.dispose();
  }

  Future<void> _sendQuery([String? preset]) async {
    final q = (preset ?? _inputCtrl.text).trim();
    if (_loading) return;
    if (q.isEmpty) {
      setState(() => _errorTick++);
      return;
    }
    if (preset == null) _inputCtrl.clear();

    setState(() {
      _turns.add(_AiTurn(isUser: true, text: q));
      _loading = true;
    });

    final localAppAnswer = _tryAnswerAppWorkflow(q);
    if (localAppAnswer != null && !widget.snapshot.isOnline) {
      setState(() {
        _loading = false;
        _turns.add(_AiTurn(
          isUser: false,
          text: localAppAnswer,
          source: 'ResQNet Guide (Offline Ready)',
        ));
      });
      return;
    }

    final res = await widget.bridge.askAi(
      task: _task,
      text: localAppAnswer != null ? '$q\n(Context: $localAppAnswer)' : q,
      targetLanguage: widget.snapshot.preferredLanguage,
      provider: 'GEMINI',
    );
    if (!mounted) return;
    final provider = res['provider']?.toString() ?? 'Offline Guidance';
    final answer = res['output']?.toString() ?? (localAppAnswer ?? 'Keep Bluetooth & Wi-Fi active and stay safe.');
    setState(() {
      _loading = false;
      _turns.add(_AiTurn(
        isUser: false,
        text: answer,
        source: widget.snapshot.isOnline ? provider : 'Offline Safety Fallback (Live AI unavailable)',
      ));
    });
  }

  String? _tryAnswerAppWorkflow(String q) {
    final low = q.toLowerCase();
    if (low.contains('send an sos') || low.contains('send sos')) {
      return 'Open Home and tap SOS Emergency. Choose category, priority, and description, then broadcast. ResQNet saves locally, emits an 18-byte BLE alert, and forwards over Wi-Fi Direct without internet.';
    }
    if (low.contains('connect to another') || low.contains('wi-fi direct work') || low.contains('wifi direct')) {
      return 'Open the Nearby tab to see discovered ResQNet users over BLE and Wi-Fi Direct. Tap Connect on a peer, accept the system prompt if shown, then exchange direct emergency messages or private encrypted chat over TCP port 8888 (192.168.49.1).';
    }
    if (low.contains('without internet')) {
      return 'Use Private Nearby Chat, Community Network (TTL 4 store-and-forward), or Wi-Fi Direct Emergency on Home. Messages save in Room and deliver directly peer-to-peer whenever linked.';
    }
    if (low.contains('offline maps')) {
      return 'Open Map, tap the offline packs menu while online to save a regional MBTiles sector, then view SOS pins, shelters, hospitals, and 25m search rings anytime offline.';
    }
    return null;
  }

  @override
  Widget build(BuildContext context) {
    final snap = widget.snapshot;
    final bottomInset = MediaQuery.of(context).viewInsets.bottom;
    return Container(
      height: MediaQuery.of(context).size.height * 0.88,
      decoration: BoxDecoration(
        color: Theme.of(context).colorScheme.surface,
        borderRadius: BorderRadius.circular(28),
      ),
      padding: EdgeInsets.fromLTRB(16, 12, 16, bottomInset + 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Center(
            child: Container(
              width: 36,
              height: 4,
              decoration: BoxDecoration(
                color: Theme.of(context).dividerColor,
                borderRadius: BorderRadius.circular(4),
              ),
            ),
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              Container(
                width: 38,
                height: 38,
                decoration: BoxDecoration(
                  color: Theme.of(context).colorScheme.primary.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Icon(Icons.auto_awesome_rounded, color: Theme.of(context).colorScheme.primary, size: 20),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text('Gemini AI Assistant', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w700)),
                    Text(
                      snap.isOnline
                          ? 'Gemini primary • Never delays SOS transmission'
                          : 'Offline mode • Verified local safety instructions active',
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 12),
                    ),
                  ],
                ),
              ),
              DropdownButton<String>(
                value: _task,
                underline: const SizedBox.shrink(),
                items: const [
                  DropdownMenuItem(value: 'ASSIST', child: Text('Guide')),
                  DropdownMenuItem(value: 'TRANSLATE', child: Text('Translate')),
                  DropdownMenuItem(value: 'SUMMARIZE', child: Text('Summarize')),
                ],
                onChanged: (v) {
                  if (v != null) setState(() => _task = v);
                },
              ),
              IconButton(
                tooltip: 'Close',
                icon: const Icon(Icons.close_rounded),
                onPressed: () => Navigator.of(context).maybePop(),
              ),
            ],
          ),
          const SizedBox(height: 10),
          SizedBox(
            height: 36,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: _suggestions.length,
              separatorBuilder: (_, _) => const SizedBox(width: 6),
              itemBuilder: (_, idx) => ActionChip(
                label: Text(_suggestions[idx], style: const TextStyle(fontSize: 12)),
                onPressed: () => _sendQuery(_suggestions[idx]),
              ),
            ),
          ),
          const SizedBox(height: 10),
          Expanded(
            child: _turns.isEmpty
                ? const EmptyStateView(
                    icon: Icons.support_agent_outlined,
                    title: 'Ask anything about ResQNet or safety',
                    subtitle: 'Online requests go securely through Java Spring Boot + Gemini. When offline, verified safety instructions load instantly.',
                  )
                : ListView.separated(
                    itemCount: _turns.length,
                    separatorBuilder: (_, _) => const SizedBox(height: 8),
                    itemBuilder: (ctx, i) {
                      final t = _turns[i];
                      return Align(
                        alignment: t.isUser ? Alignment.centerRight : Alignment.centerLeft,
                        child: Container(
                          constraints: BoxConstraints(maxWidth: MediaQuery.of(context).size.width * 0.8),
                          padding: const EdgeInsets.all(12),
                          decoration: BoxDecoration(
                            color: t.isUser
                                ? Theme.of(context).colorScheme.primary
                                : Theme.of(context).colorScheme.surfaceContainerHighest,
                            borderRadius: BorderRadius.circular(ResQNetRadius.md),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                t.text,
                                style: TextStyle(
                                  fontSize: 14,
                                  color: t.isUser ? Colors.white : Theme.of(context).colorScheme.onSurface,
                                ),
                              ),
                              if (t.source != null) ...[
                                const SizedBox(height: 5),
                                Row(
                                  children: [
                                    Expanded(
                                      child: Text(
                                        t.source!,
                                        style: TextStyle(
                                          fontSize: 10.5,
                                          fontWeight: FontWeight.w600,
                                          color: Theme.of(context).colorScheme.primary,
                                        ),
                                      ),
                                    ),
                                    CopyFeedbackButton(
                                      value: t.text,
                                      label: 'Copy answer',
                                      iconOnly: true,
                                    ),
                                  ],
                                ),
                              ],
                            ],
                          ),
                        ),
                      );
                    },
                  ),
          ),
          if (_loading) ...[
            const SizedBox(height: 6),
            const LinearProgressIndicator(),
          ],
          const SizedBox(height: 10),
          ShakeOnError(
            errorCount: _errorTick,
            child: LiquidGlassSurface(
              borderRadius: BorderRadius.circular(26),
              padding: const EdgeInsets.fromLTRB(14, 4, 6, 4),
              child: Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _inputCtrl,
                      onSubmitted: (_) => _sendQuery(),
                      decoration: const InputDecoration(
                        filled: false,
                        border: InputBorder.none,
                        enabledBorder: InputBorder.none,
                        focusedBorder: InputBorder.none,
                        hintText: 'Ask emergency guidance or app help...',
                        isDense: true,
                      ),
                    ),
                  ),
                  const SizedBox(width: 6),
                  IconButton.filled(
                    onPressed: _loading ? null : () => _sendQuery(),
                    icon: const Icon(Icons.arrow_upward_rounded, size: 19),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _AiTurn {
  final bool isUser;
  final String text;
  final String? source;
  _AiTurn({required this.isUser, required this.text, this.source});
}
