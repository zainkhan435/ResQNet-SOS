import 'dart:io';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'l10n.dart';
import 'native_bridge.dart';
import 'screens/chat_hub_screen.dart';
import 'screens/disaster_map_screen.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const ResQNetFlutterApp());
}

class ResQNetFlutterApp extends StatefulWidget {
  const ResQNetFlutterApp({super.key});

  @override
  State<ResQNetFlutterApp> createState() => _ResQNetFlutterAppState();
}

class _ResQNetFlutterAppState extends State<ResQNetFlutterApp> {
  final NativeBridgeClient _bridge = NativeBridgeClient();
  int _tabIndex = 0;

  @override
  void initState() {
    super.initState();
    _bridge.startListening();
  }

  @override
  void dispose() {
    _bridge.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return ValueListenableBuilder<NativeSnapshot>(
      valueListenable: _bridge.state,
      builder: (context, snap, _) {
        final lang = snap.preferredLanguage;
        final isDark = snap.darkThemeEnabled;

        final lightTheme = ThemeData(
          useMaterial3: true,
          brightness: Brightness.light,
          colorScheme: ColorScheme.fromSeed(
            seedColor: const Color(0xFF4F46E5),
            brightness: Brightness.light,
          ),
          scaffoldBackgroundColor: const Color(0xFFF6F7FB),
          cardTheme: CardThemeData(
            elevation: 0,
            color: Colors.white,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(color: Colors.grey.shade200),
            ),
          ),
        );

        final darkTheme = ThemeData(
          useMaterial3: true,
          brightness: Brightness.dark,
          colorScheme: ColorScheme.fromSeed(
            seedColor: const Color(0xFF6366F1),
            brightness: Brightness.dark,
          ),
          cardTheme: CardThemeData(
            elevation: 0,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(color: Colors.white.withValues(alpha: 0.08)),
            ),
          ),
        );

        final pages = [
          _HomeTab(snapshot: snap, bridge: _bridge),
          ChatHubScreen(snapshot: snap, bridge: _bridge),
          DisasterMapScreen(snapshot: snap, bridge: _bridge),
          _TriageTab(snapshot: snap, bridge: _bridge),
          _ProfileAndAiTab(snapshot: snap, bridge: _bridge),
        ];

        return MaterialApp(
          debugShowCheckedModeBanner: false,
          title: 'ResQNet',
          theme: isDark ? darkTheme : lightTheme,
          home: Scaffold(
            appBar: AppBar(
              title: Text(AppL10n.t(lang, 'app_title')),
              actions: [
                IconButton(
                  tooltip: 'Native Diagnostics / Compose',
                  icon: const Icon(Icons.build_circle_outlined),
                  onPressed: _bridge.switchToComposeUi,
                ),
              ],
            ),
            body: SafeArea(child: pages[_tabIndex]),
            bottomNavigationBar: NavigationBar(
              selectedIndex: _tabIndex,
              onDestinationSelected: (i) => setState(() => _tabIndex = i),
              destinations: [
                NavigationDestination(icon: const Icon(Icons.home_outlined), label: AppL10n.t(lang, 'tab_home')),
                NavigationDestination(icon: const Icon(Icons.chat_outlined), label: AppL10n.t(lang, 'tab_chat')),
                NavigationDestination(icon: const Icon(Icons.map_outlined), label: AppL10n.t(lang, 'tab_map')),
                NavigationDestination(icon: const Icon(Icons.assignment_late_outlined), label: AppL10n.t(lang, 'tab_history')),
                NavigationDestination(icon: const Icon(Icons.person_outline), label: AppL10n.t(lang, 'tab_profile')),
              ],
            ),
          ),
        );
      },
    );
  }
}

class _HomeTab extends StatelessWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;

  const _HomeTab({required this.snapshot, required this.bridge});

  @override
  Widget build(BuildContext context) {
    final lang = snapshot.preferredLanguage;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Container(
          padding: const EdgeInsets.all(18),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(22),
            gradient: const LinearGradient(
              colors: [Color(0xFF7C3AED), Color(0xFF4F46E5), Color(0xFF2563EB)],
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${snapshot.displayName} • ${snapshot.role}',
                style: const TextStyle(color: Colors.white, fontSize: 18, fontWeight: FontWeight.w700),
              ),
              const SizedBox(height: 6),
              Text(
                AppL10n.t(lang, 'offline_ready'),
                style: TextStyle(color: Colors.white.withValues(alpha: 0.9), fontSize: 12),
              ),
              const SizedBox(height: 12),
              Wrap(
                spacing: 8,
                runSpacing: 6,
                children: [
                  _statusBadge('BLE Monitor', snapshot.isBleScanning ? 'ON' : 'STANDBY'),
                  _statusBadge('Wi-Fi Direct', snapshot.isGroupFormed ? 'LINKED (${snapshot.tcpPeersCount})' : 'READY'),
                  _statusBadge('AWS Cloud', snapshot.isOnline ? 'ONLINE SYNC' : 'OFFLINE QUEUED'),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: SwitchListTile(
            value: snapshot.disasterModeEnabled,
            onChanged: bridge.setDisasterMode,
            title: Text(AppL10n.t(lang, 'disaster_mode'), style: const TextStyle(fontWeight: FontWeight.w600)),
            subtitle: const Text('Tracks device heartbeats, last-known GPS & missing-device alerts.'),
            secondary: const Icon(Icons.sensors, color: Color(0xFF4F46E5)),
          ),
        ),
        const SizedBox(height: 12),
        SizedBox(
          height: 58,
          child: FilledButton.icon(
            style: FilledButton.styleFrom(
              backgroundColor: const Color(0xFFDC2626),
              foregroundColor: Colors.white,
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
            ),
            onPressed: () => _openSosComposer(context),
            icon: const Icon(Icons.notifications_active),
            label: Text(AppL10n.t(lang, 'sos_btn'), style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
          ),
        ),
        const SizedBox(height: 10),
        Row(
          children: [
            Expanded(
              child: FilledButton.tonalIcon(
                onPressed: () async {
                  await bridge.sendSafeCheckIn(AppL10n.t(lang, 'tpl_safe'));
                  if (context.mounted) {
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(content: Text('I AM SAFE check-in broadcast offline & queued for cloud sync.')),
                    );
                  }
                },
                icon: const Icon(Icons.verified_user, color: Color(0xFF059669)),
                label: Text(AppL10n.t(lang, 'safe_btn')),
              ),
            ),
          ],
        ),
        const SizedBox(height: 16),
        if (snapshot.heartbeats.any((h) => h.reachabilityStatus == 'MISSING_ALERT')) ...[
          Card(
            color: const Color(0xFFFEF2F2),
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Row(
                    children: [
                      Icon(Icons.person_search, color: Color(0xFFDC2626)),
                      SizedBox(width: 6),
                      Text(
                        'Missing Device Alerts (Last Known)',
                        style: TextStyle(fontWeight: FontWeight.w700, color: Color(0xFF991B1B)),
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  ...snapshot.heartbeats
                      .where((h) => h.reachabilityStatus == 'MISSING_ALERT')
                      .take(3)
                      .map((h) => Text(
                            '${h.displayName} • Battery ${h.batteryPercent ?? '?'}% • '
                            '${h.lastLat != null ? '${h.lastLat!.toStringAsFixed(5)}, ${h.lastLng!.toStringAsFixed(5)}' : 'Location unavailable'}',
                            style: const TextStyle(fontSize: 12, color: Color(0xFF7F1D1D)),
                          )),
                ],
              ),
            ),
          ),
          const SizedBox(height: 10),
        ],
        if (snapshot.safeCheckIns.isNotEmpty) ...[
          Card(
            color: const Color(0xFFECFDF5),
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Recent Safe Check-ins (${snapshot.safeCheckIns.length})',
                    style: const TextStyle(fontWeight: FontWeight.w700, color: Color(0xFF065F46)),
                  ),
                  const SizedBox(height: 4),
                  ...snapshot.safeCheckIns.take(2).map(
                        (c) => Text(
                          '${c.senderName}: ${c.textBody ?? "I AM SAFE"} (${c.deliveryStatus})',
                          style: const TextStyle(fontSize: 12, color: Color(0xFF047857)),
                        ),
                      ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 10),
        ],
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            const Text('Recent SOS Reports', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
            Text('${snapshot.reports.length} local'),
          ],
        ),
        const SizedBox(height: 8),
        if (snapshot.reports.isEmpty)
          const Card(
            child: Padding(
              padding: EdgeInsets.all(16),
              child: Text('No SOS reports yet. Offline BLE + Wi-Fi Direct stays active 24/7.'),
            ),
          )
        else
          ...snapshot.reports.take(6).map((r) => _SosSummaryTile(report: r, bridge: bridge)),
      ],
    );
  }

  Widget _statusBadge(String k, String v) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.16),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Text('$k: $v', style: const TextStyle(color: Colors.white, fontSize: 11, fontWeight: FontWeight.w600)),
    );
  }

  void _openSosComposer(BuildContext context) {
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      builder: (_) => _SosComposerSheet(bridge: bridge, lang: snapshot.preferredLanguage),
    );
  }
}

class _SosComposerSheet extends StatefulWidget {
  final NativeBridgeClient bridge;
  final String lang;

  const _SosComposerSheet({required this.bridge, required this.lang});

  @override
  State<_SosComposerSheet> createState() => _SosComposerSheetState();
}

class _SosComposerSheetState extends State<_SosComposerSheet> {
  String _category = 'MEDICAL';
  int _priority = 4;
  int _people = 1;
  int _injured = 0;
  bool _includeLoc = true;
  bool _recording = false;
  String? _voicePath;
  int _voiceSec = 0;
  String? _photoUri;
  final _descCtrl = TextEditingController();

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.fromLTRB(20, 20, 20, MediaQuery.of(context).viewInsets.bottom + 20),
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Text('Create Offline Emergency SOS', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700)),
            const SizedBox(height: 10),
            Wrap(
              spacing: 8,
              children: ['MEDICAL', 'TRAPPED', 'FIRE', 'ACCIDENT', 'SUPPLIES', 'OTHER']
                  .map((c) => ChoiceChip(
                        label: Text(c),
                        selected: _category == c,
                        onSelected: (_) => setState(() => _category = c),
                      ))
                  .toList(),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: _descCtrl,
              maxLines: 3,
              decoration: const InputDecoration(
                border: OutlineInputBorder(),
                labelText: 'Emergency Description',
              ),
            ),
            const SizedBox(height: 8),
            Wrap(
              spacing: 6,
              children: [
                ActionChip(
                  label: const Text('Template: Trapped'),
                  onPressed: () => _descCtrl.text = AppL10n.t(widget.lang, 'tpl_trapped'),
                ),
                ActionChip(
                  label: const Text('Template: Medical'),
                  onPressed: () => _descCtrl.text = AppL10n.t(widget.lang, 'tpl_medical'),
                ),
              ],
            ),
            Row(
              children: [
                Text('Priority P$_priority'),
                Expanded(
                  child: Slider(
                    value: _priority.toDouble(),
                    min: 1,
                    max: 5,
                    divisions: 4,
                    onChanged: (v) => setState(() => _priority = v.round()),
                  ),
                ),
              ],
            ),
            Row(
              children: [
                Expanded(child: Text('Affected: $_people • Injured: $_injured')),
                IconButton(onPressed: () => setState(() => _people++), icon: const Icon(Icons.person_add)),
                IconButton(onPressed: () => setState(() => _injured++), icon: const Icon(Icons.healing)),
              ],
            ),
            SwitchListTile(
              value: _includeLoc,
              onChanged: (v) => setState(() => _includeLoc = v),
              title: const Text('Attach Offline GNSS / GPS'),
              contentPadding: EdgeInsets.zero,
            ),
            Wrap(
              spacing: 8,
              runSpacing: 6,
              children: [
                FilledButton.tonalIcon(
                  onPressed: () async {
                    if (!_recording) {
                      final r = await widget.bridge.startVoiceRecording();
                      if (r['ok'] == true && mounted) setState(() => _recording = true);
                    } else {
                      final r = await widget.bridge.stopVoiceRecording();
                      if (mounted) {
                        setState(() {
                          _recording = false;
                          _voicePath = r['path']?.toString();
                          _voiceSec = (r['durationSec'] as num?)?.toInt() ?? 1;
                        });
                      }
                    }
                  },
                  icon: Icon(_recording ? Icons.stop : Icons.mic),
                  label: Text(_recording
                      ? 'Stop Recording'
                      : (_voicePath == null ? 'Voice Note' : 'Voice ${_voiceSec}s')),
                ),
                FilledButton.tonalIcon(
                  onPressed: () async {
                    final r = await widget.bridge.capturePhoto();
                    if (r['ok'] == true && mounted) {
                      setState(() => _photoUri = r['path']?.toString());
                    }
                  },
                  icon: const Icon(Icons.photo_camera),
                  label: Text(_photoUri == null ? 'Camera' : 'Photo Ready'),
                ),
                OutlinedButton.icon(
                  onPressed: () async {
                    final r = await widget.bridge.pickPhoto();
                    if (r['ok'] == true && mounted) {
                      setState(() => _photoUri = r['path']?.toString());
                    }
                  },
                  icon: const Icon(Icons.photo_library),
                  label: const Text('Gallery'),
                ),
              ],
            ),
            if (_photoUri != null && File(_photoUri!).existsSync()) ...[
              const SizedBox(height: 10),
              ClipRRect(
                borderRadius: BorderRadius.circular(12),
                child: Image.file(
                  File(_photoUri!),
                  height: 110,
                  fit: BoxFit.cover,
                  errorBuilder: (_, __, ___) => const SizedBox.shrink(),
                ),
              ),
            ],
            const SizedBox(height: 14),
            FilledButton(
              style: FilledButton.styleFrom(backgroundColor: const Color(0xFFDC2626), foregroundColor: Colors.white),
              onPressed: () async {
                await widget.bridge.submitSos(
                  category: _category,
                  description: _descCtrl.text,
                  peopleCount: _people,
                  injuredCount: _injured,
                  priority: _priority,
                  includeLocation: _includeLoc,
                  voicePath: _voicePath,
                  voiceDurationSec: _voiceSec,
                  photoUri: _photoUri,
                );
                if (context.mounted) Navigator.pop(context);
              },
              child: const Text('Broadcast Offline & Queue AWS Sync'),
            ),
          ],
        ),
      ),
    );
  }
}

class _TriageTab extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;

  const _TriageTab({required this.snapshot, required this.bridge});

  @override
  State<_TriageTab> createState() => _TriageTabState();
}

class _TriageTabState extends State<_TriageTab> {
  String _filter = 'ALL'; // ALL | ACTIVE | RESOLVED

  @override
  Widget build(BuildContext context) {
    final filtered = widget.snapshot.reports.where((r) {
      if (_filter == 'ACTIVE') return r.ackStatus != 'RESOLVED';
      if (_filter == 'RESOLVED') return r.ackStatus == 'RESOLVED';
      return true;
    }).toList();

    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        const Text('Responder Triage & Message History', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700)),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          children: [
            ChoiceChip(
              label: Text('All (${widget.snapshot.reports.length})'),
              selected: _filter == 'ALL',
              onSelected: (_) => setState(() => _filter = 'ALL'),
            ),
            ChoiceChip(
              label: Text('Active (${widget.snapshot.reports.where((r) => r.ackStatus != 'RESOLVED').length})'),
              selected: _filter == 'ACTIVE',
              onSelected: (_) => setState(() => _filter = 'ACTIVE'),
            ),
            ChoiceChip(
              label: Text('Resolved (${widget.snapshot.reports.where((r) => r.ackStatus == 'RESOLVED').length})'),
              selected: _filter == 'RESOLVED',
              onSelected: (_) => setState(() => _filter = 'RESOLVED'),
            ),
          ],
        ),
        const SizedBox(height: 10),
        if (filtered.isEmpty)
          const Card(child: Padding(padding: EdgeInsets.all(16), child: Text('No incident history matching filter.')))
        else
          ...filtered.map((r) => _SosSummaryTile(report: r, bridge: widget.bridge, expandedControls: true)),
      ],
    );
  }
}

class _SosSummaryTile extends StatelessWidget {
  final NativeSosReport report;
  final NativeBridgeClient bridge;
  final bool expandedControls;

  const _SosSummaryTile({
    required this.report,
    required this.bridge,
    this.expandedControls = false,
  });

  @override
  Widget build(BuildContext context) {
    return Card(
      margin: const EdgeInsets.only(bottom: 10),
      child: Padding(
        padding: const EdgeInsets.all(12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Badge(
                  backgroundColor: report.priority >= 4 ? const Color(0xFFDC2626) : Colors.indigo,
                  label: Text('P${report.priority}'),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text('${report.category} • ${report.senderName}',
                      style: const TextStyle(fontWeight: FontWeight.w700)),
                ),
                Text(report.localStatus, style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600)),
              ],
            ),
            const SizedBox(height: 6),
            Text(report.description),
            const SizedBox(height: 8),
            Wrap(
              spacing: 6,
              runSpacing: 4,
              children: [
                _pill(
                  context,
                  report.cloudStatus,
                  report.cloudStatus == 'SYNCED_TO_AWS' ? const Color(0xFFDCFCE7) : const Color(0xFFFEF3C7),
                  report.cloudStatus == 'SYNCED_TO_AWS' ? const Color(0xFF166534) : const Color(0xFF92400E),
                ),
                _pill(
                  context,
                  'Ack: ${report.ackStatus}',
                  report.ackStatus == 'RESOLVED' ? const Color(0xFFDCFCE7) : const Color(0xFFEEF2FF),
                  report.ackStatus == 'RESOLVED' ? const Color(0xFF166534) : const Color(0xFF3730A3),
                ),
                if (report.claimedByResponderName != null)
                  _pill(
                    context,
                    'Claimed: ${report.claimedByResponderName}',
                    const Color(0xFFE0F2FE),
                    const Color(0xFF075985),
                  ),
              ],
            ),
            if (expandedControls) ...[
              const SizedBox(height: 8),
              Wrap(
                spacing: 8,
                children: [
                  OutlinedButton(
                    onPressed: () => bridge.markSosReadAndSilence(report.id),
                    child: const Text('Silence Alert'),
                  ),
                  FilledButton.tonal(
                    onPressed: () => bridge.claimSos(report.id, 'EN_ROUTE'),
                    child: const Text('Claim Rescue'),
                  ),
                  FilledButton.tonal(
                    onPressed: () => bridge.acknowledgeSos(report.id, 'Responder acknowledged'),
                    child: const Text('Acknowledge'),
                  ),
                  FilledButton(
                    onPressed: () => bridge.resolveSos(report.id, 'Incident resolved'),
                    child: const Text('Resolve'),
                  ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }

  Widget _pill(BuildContext context, String label, Color bg, Color fg) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(10)),
      child: Text(label, style: TextStyle(fontSize: 11, fontWeight: FontWeight.w600, color: fg)),
    );
  }
}

class _ProfileAndAiTab extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;

  const _ProfileAndAiTab({required this.snapshot, required this.bridge});

  @override
  State<_ProfileAndAiTab> createState() => _ProfileAndAiTabState();
}

class _ProfileAndAiTabState extends State<_ProfileAndAiTab> {
  final _aiPromptCtrl = TextEditingController();
  String _aiResponse = '';
  String _aiProvider = '';
  bool _aiLoading = false;

  final _bloodCtrl = TextEditingController();
  final _medCtrl = TextEditingController();
  final _contactCtrl = TextEditingController();
  final _springUrlCtrl = TextEditingController();
  bool _cardConsent = false;
  bool _cardHydrated = false;
  bool _springHydrated = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _hydrateEmergencyCard();
  }

  @override
  void didUpdateWidget(covariant _ProfileAndAiTab oldWidget) {
    super.didUpdateWidget(oldWidget);
    _hydrateEmergencyCard();
  }

  void _hydrateEmergencyCard() {
    final card = widget.snapshot.emergencyCard;
    if (card != null && !_cardHydrated) {
      _bloodCtrl.text = card.bloodGroup;
      _medCtrl.text = card.medicalConditions;
      _contactCtrl.text = card.emergencyContact;
      _cardConsent = card.shareConsent;
      _cardHydrated = true;
    }
    if (!_springHydrated && widget.snapshot.springBootApiUrl.isNotEmpty) {
      _springUrlCtrl.text = widget.snapshot.springBootApiUrl;
      _springHydrated = true;
    }
  }

  @override
  Widget build(BuildContext context) {
    final snap = widget.snapshot;
    final lang = snap.preferredLanguage;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(AppL10n.t(lang, 'ask_ai'), style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
                const SizedBox(height: 6),
                const Text(
                  'Uses Gemini / OpenAI via Java Spring Boot when online, and verified safety checklists automatically when offline.',
                  style: TextStyle(fontSize: 12),
                ),
                const SizedBox(height: 8),
                TextField(
                  controller: _aiPromptCtrl,
                  decoration: const InputDecoration(
                    border: OutlineInputBorder(),
                    hintText: 'Ask emergency guidance or describe situation...',
                    isDense: true,
                  ),
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  children: [
                    FilledButton(
                      onPressed: _aiLoading
                          ? null
                          : () async {
                              setState(() => _aiLoading = true);
                              final res = await widget.bridge.askAi(
                                task: 'ASSIST',
                                text: _aiPromptCtrl.text,
                                targetLanguage: lang,
                                provider: 'GEMINI',
                              );
                              if (mounted) {
                                setState(() {
                                  _aiLoading = false;
                                  _aiProvider = res['provider']?.toString() ?? 'Offline';
                                  _aiResponse = res['output']?.toString() ?? '';
                                });
                              }
                            },
                      child: Text(_aiLoading ? 'Querying...' : 'Ask Gemini / Offline'),
                    ),
                    OutlinedButton(
                      onPressed: _aiLoading
                          ? null
                          : () async {
                              setState(() => _aiLoading = true);
                              final res = await widget.bridge.askAi(
                                task: 'TRANSLATE',
                                text: _aiPromptCtrl.text,
                                targetLanguage: lang,
                                provider: 'OPENAI',
                              );
                              if (mounted) {
                                setState(() {
                                  _aiLoading = false;
                                  _aiProvider = res['provider']?.toString() ?? 'Offline';
                                  _aiResponse = res['output']?.toString() ?? '';
                                });
                              }
                            },
                      child: const Text('OpenAI / Translate'),
                    ),
                  ],
                ),
                if (_aiLoading) ...[
                  const SizedBox(height: 10),
                  const LinearProgressIndicator(),
                ],
                if (_aiResponse.isNotEmpty) ...[
                  const SizedBox(height: 10),
                  Text('Source: $_aiProvider', style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 12)),
                  const SizedBox(height: 4),
                  Text(_aiResponse),
                ],
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    const Icon(Icons.verified_user, color: Color(0xFF059669), size: 20),
                    const SizedBox(width: 6),
                    const Expanded(
                      child: Text('Offline E2E Security & TOFU Peer Keys',
                          style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700)),
                    ),
                    Text(snap.ownKeyFingerprint,
                        style: const TextStyle(fontFamily: 'monospace', fontSize: 11, fontWeight: FontWeight.w600)),
                  ],
                ),
                const SizedBox(height: 6),
                const Text(
                  'ECDH P-256 + ECDSA identity with AES-256-GCM encryption. Compare 12-digit Safety Numbers offline to prevent active first-contact MITM.',
                  style: TextStyle(fontSize: 12),
                ),
                if (snap.peerPins.isEmpty)
                  const Padding(
                    padding: EdgeInsets.only(top: 8),
                    child: Text('No pinned peer keys yet — exchange happens automatically on Wi-Fi Direct connect.',
                        style: TextStyle(fontSize: 12, fontStyle: FontStyle.italic)),
                  )
                else
                  ...snap.peerPins.map(
                    (p) => ListTile(
                      dense: true,
                      contentPadding: EdgeInsets.zero,
                      title: Text(p.deviceId, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13)),
                      subtitle: Text('Safety # ${p.safetyNumber} • Key ${p.keyTag}',
                          style: const TextStyle(fontFamily: 'monospace', fontSize: 12)),
                      trailing: IconButton(
                        tooltip: 'Copy Safety Number',
                        icon: const Icon(Icons.copy, size: 18),
                        onPressed: () {
                          Clipboard.setData(ClipboardData(text: p.safetyNumber));
                          ScaffoldMessenger.of(context).showSnackBar(
                            SnackBar(content: Text('Copied Safety # ${p.safetyNumber}')),
                          );
                        },
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text('Optional Emergency Information Card', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
                const SizedBox(height: 8),
                TextField(controller: _bloodCtrl, decoration: const InputDecoration(labelText: 'Blood Group', isDense: true)),
                TextField(controller: _medCtrl, decoration: const InputDecoration(labelText: 'Medical Notes / Allergies', isDense: true)),
                TextField(controller: _contactCtrl, decoration: const InputDecoration(labelText: 'Emergency Contact', isDense: true)),
                SwitchListTile(
                  value: _cardConsent,
                  onChanged: (v) => setState(() => _cardConsent = v),
                  title: const Text('Consent to share with authorized responders (never placed in BLE beacons)'),
                  contentPadding: EdgeInsets.zero,
                ),
                FilledButton.tonal(
                  onPressed: () async {
                    await widget.bridge.saveEmergencyCard(
                      bloodGroup: _bloodCtrl.text,
                      medicalConditions: _medCtrl.text,
                      emergencyContact: _contactCtrl.text,
                      specialAssistance: '',
                      preferredLanguage: lang,
                      shareConsent: _cardConsent,
                    );
                    if (context.mounted) {
                      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Emergency Card saved locally.')));
                    }
                  },
                  child: const Text('Save Emergency Card'),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        Card(
          child: Column(
            children: [
              ListTile(
                title: const Text('Role'),
                trailing: SegmentedButton<String>(
                  segments: const [
                    ButtonSegment(value: 'CITIZEN', label: Text('Citizen')),
                    ButtonSegment(value: 'RESPONDER', label: Text('Responder')),
                  ],
                  selected: {snap.role},
                  onSelectionChanged: (s) => widget.bridge.setRole(s.first),
                ),
              ),
              ListTile(
                title: const Text('Language'),
                trailing: DropdownButton<String>(
                  value: AppL10n.languageNames.containsKey(lang) ? lang : 'en',
                  items: AppL10n.languageNames.entries
                      .map((e) => DropdownMenuItem(value: e.key, child: Text(e.value)))
                      .toList(),
                  onChanged: (v) {
                    if (v != null) widget.bridge.setPreferredLanguage(v);
                  },
                ),
              ),
              SwitchListTile(
                title: const Text('Dark Theme'),
                value: snap.darkThemeEnabled,
                onChanged: widget.bridge.setDarkTheme,
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 8),
                child: Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: _springUrlCtrl,
                        decoration: const InputDecoration(
                          isDense: true,
                          border: OutlineInputBorder(),
                          labelText: 'Spring Boot Backend URL (optional)',
                          hintText: 'https://your-backend.example/v1',
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    FilledButton.tonal(
                      onPressed: () async {
                        await widget.bridge.setSpringBootApiUrl(_springUrlCtrl.text.trim());
                        if (context.mounted) {
                          ScaffoldMessenger.of(context).showSnackBar(
                            const SnackBar(content: Text('Spring Boot URL saved (API keys remain backend-only).')),
                          );
                        }
                      },
                      child: const Text('Save'),
                    ),
                  ],
                ),
              ),
              ListTile(
                title: const Text('Sync Pending Reports to AWS / Spring Boot'),
                trailing: FilledButton.tonal(
                  onPressed: widget.bridge.syncCloudNow,
                  child: const Text('Sync Now'),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
