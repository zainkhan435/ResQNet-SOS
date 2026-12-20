import 'dart:async';
import 'dart:io';
import 'package:flutter/material.dart';
import '../l10n.dart';
import '../native_bridge.dart';
import '../theme/resqnet_theme.dart';
import '../widgets/motion.dart';

class HomeScreen extends StatelessWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;
  final ValueChanged<int> onNavigateTab;
  final VoidCallback onOpenAiAssistant;
  final ValueChanged<String>? onOpenReportDetails;

  const HomeScreen({
    super.key,
    required this.snapshot,
    required this.bridge,
    required this.onNavigateTab,
    required this.onOpenAiAssistant,
    this.onOpenReportDetails,
  });

  String _greetingText() {
    final hour = DateTime.now().hour;
    if (hour < 12) return 'Good morning';
    if (hour < 17) return 'Good afternoon';
    return 'Good evening';
  }

  @override
  Widget build(BuildContext context) {
    final lang = snapshot.preferredLanguage;
    final activeIncomingSos = snapshot.reports
        .where((r) => !r.isMine && r.ackStatus == 'NONE' && r.notificationState != 'ACKNOWLEDGED' && r.notificationState != 'READ')
        .toList();
    final recentChats = snapshot.chatMessages.where((c) => c.channelType != 'CHECKIN').toList().reversed.take(3).toList();
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
      children: [
        // Calm editorial header with avatar + identity state
        Row(
          children: [
            ScaleTap(
              onTap: () => onNavigateTab(4),
              child: snapshot.profilePhotoPath.isNotEmpty && File(snapshot.profilePhotoPath).existsSync()
                  ? CircleAvatar(radius: 22, backgroundImage: FileImage(File(snapshot.profilePhotoPath)))
                  : InitialsAvatar(name: snapshot.displayName, size: 44),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    '${_greetingText()}, ${snapshot.displayName}',
                    style: Theme.of(context).textTheme.titleLarge,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                  const SizedBox(height: 2),
                  Text(
                    snapshot.isSignedIn
                        ? 'Verified Cloud Account (${snapshot.cognitoEmail})'
                        : 'Offline Emergency Identity • ${snapshot.role}',
                    style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 12.5),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ],
              ),
            ),
            ScaleTap(
              onTap: onOpenAiAssistant,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 7),
                decoration: BoxDecoration(
                  color: Theme.of(context).colorScheme.surfaceContainerHighest,
                  borderRadius: BorderRadius.circular(ResQNetRadius.pill),
                  border: Border.all(color: Theme.of(context).dividerColor),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(Icons.auto_awesome, size: 15, color: Theme.of(context).colorScheme.primary),
                    const SizedBox(width: 5),
                    const Text('Gemini AI', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600)),
                  ],
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 14),

        // Honest connectivity strip (BLE, Wi-Fi Direct, GPS, Cloud)
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: [
              StatusPill(
                label: snapshot.isBleScanning
                    ? 'BLE Monitor On (${snapshot.blePeersCount})'
                    : (snapshot.isBluetoothEnabled ? 'BLE Standby' : 'Bluetooth Off'),
                backgroundColor: snapshot.isBleScanning
                    ? (isDark ? ResQNetColors.safeGreenDarkSoft : ResQNetColors.safeGreenSoft)
                    : Theme.of(context).colorScheme.surfaceContainerHighest,
                textColor: snapshot.isBleScanning ? ResQNetColors.safeGreen : Theme.of(context).textTheme.bodyMedium!.color!,
                animateDot: snapshot.isBleScanning,
              ),
              const SizedBox(width: 8),
              StatusPill(
                label: snapshot.tcpPeersCount > 0
                    ? 'Wi-Fi Direct Linked (${snapshot.tcpPeersCount})'
                    : (snapshot.isWifiEnabled ? 'Wi-Fi Direct Standby' : 'Wi-Fi Off'),
                backgroundColor: snapshot.tcpPeersCount > 0
                    ? (isDark ? ResQNetColors.safeGreenDarkSoft : ResQNetColors.safeGreenSoft)
                    : Theme.of(context).colorScheme.surfaceContainerHighest,
                textColor: snapshot.tcpPeersCount > 0 ? ResQNetColors.safeGreen : Theme.of(context).textTheme.bodyMedium!.color!,
              ),
              const SizedBox(width: 8),
              StatusPill(
                label: snapshot.currentLat != null
                    ? 'GPS ±${(snapshot.currentLocAcc ?? 0).round()}m'
                    : 'GPS Waiting',
                backgroundColor: Theme.of(context).colorScheme.surfaceContainerHighest,
                textColor: Theme.of(context).textTheme.bodyMedium!.color!,
                icon: Icons.my_location,
              ),
              const SizedBox(width: 8),
              StatusPill(
                label: snapshot.isOnline ? 'Cloud Ready' : 'Offline Queue',
                backgroundColor: snapshot.isOnline
                    ? Theme.of(context).colorScheme.surfaceContainerHighest
                    : (isDark ? ResQNetColors.directAmberDarkSoft : ResQNetColors.directAmberSoft),
                textColor: snapshot.isOnline ? Theme.of(context).colorScheme.primary : ResQNetColors.directAmber,
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),

        // Inbound BLE / Complete SOS Alert Banner (ONLY for another peer's alert)
        if (snapshot.bleBeacons.isNotEmpty || activeIncomingSos.isNotEmpty) ...[
          _UrgentInboundAlertCard(
            beacons: snapshot.bleBeacons,
            unackedReports: activeIncomingSos,
            bridge: bridge,
            onOpenNearby: () => onNavigateTab(1),
            onOpenReportDetails: onOpenReportDetails,
          ),
          const SizedBox(height: 16),
        ],

        // MODE A: SOS Emergency Primary Trigger (BLE Beacon + Alarm + Mesh)
        ScaleTap(
          onTap: () => _openSosComposer(context),
          child: Container(
            padding: const EdgeInsets.all(18),
            decoration: BoxDecoration(
              color: ResQNetColors.emergencyRed,
              borderRadius: BorderRadius.circular(ResQNetRadius.xl),
            ),
            child: Row(
              children: [
                Container(
                  width: 50,
                  height: 50,
                  decoration: BoxDecoration(
                    color: Colors.white.withValues(alpha: 0.18),
                    borderRadius: BorderRadius.circular(15),
                  ),
                  child: const Icon(Icons.emergency_share, color: Colors.white, size: 26),
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        AppL10n.t(lang, 'sos_btn'),
                        style: const TextStyle(color: Colors.white, fontSize: 16.5, fontWeight: FontWeight.w700),
                      ),
                      const SizedBox(height: 3),
                      Text(
                        'BLE SOS beacon • Emergency alert sound • Multi-hop mesh',
                        style: TextStyle(color: Colors.white.withValues(alpha: 0.88), fontSize: 12),
                      ),
                    ],
                  ),
                ),
                const Icon(Icons.arrow_forward_ios, color: Colors.white, size: 16),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),

        // Strict Mode B & Mode C Separation Row
        Row(
          children: [
            Expanded(
              child: PremiumSurfaceCard(
                padding: const EdgeInsets.all(14),
                onTap: () => _openWifiDirectEmergencySheet(context),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Container(
                      width: 36,
                      height: 36,
                      decoration: BoxDecoration(
                        color: isDark ? ResQNetColors.directAmberDarkSoft : ResQNetColors.directAmberSoft,
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: const Icon(Icons.wifi_tethering, color: ResQNetColors.directAmber, size: 20),
                    ),
                    const SizedBox(height: 10),
                    const Text('Wi-Fi Direct\nEmergency', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14, height: 1.2)),
                    const SizedBox(height: 4),
                    Text(
                      'Direct TCP text • No BLE SOS alarm',
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 11.5),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: PremiumSurfaceCard(
                padding: const EdgeInsets.all(14),
                onTap: () => onNavigateTab(1),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Container(
                      width: 36,
                      height: 36,
                      decoration: BoxDecoration(
                        color: Theme.of(context).colorScheme.primary.withValues(alpha: 0.12),
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: Icon(Icons.chat_bubble_outline, color: Theme.of(context).colorScheme.primary, size: 19),
                    ),
                    const SizedBox(height: 10),
                    const Text('Quick Private\nChat', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14, height: 1.2)),
                    const SizedBox(height: 4),
                    Text(
                      'Find nearby users • E2E encrypted',
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 11.5),
                    ),
                  ],
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 12),

        // Quick Check-in + Community Network Summary Card
        PremiumSurfaceCard(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text('Community Network', style: TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                    const SizedBox(height: 2),
                    Text(
                      '${snapshot.blePeersCount} BLE nearby • ${snapshot.heartbeats.length} tracked • ${snapshot.safeCheckIns.length} safe',
                      style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 12),
                    ),
                  ],
                ),
              ),
              FilledButton.tonal(
                onPressed: () async {
                  await bridge.sendSafeCheckIn(AppL10n.t(lang, 'tpl_safe'));
                  if (context.mounted) {
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(content: Text('I AM SAFE broadcast over community mesh.')),
                    );
                  }
                },
                child: const Text('I Am Safe'),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        // Recent Conversations
        SectionHeader(
          title: 'Recent Conversations',
          trailing: recentChats.isEmpty ? null : 'All Messages',
          onTrailingTap: () => onNavigateTab(2),
        ),
        const SizedBox(height: 10),
        if (recentChats.isEmpty)
          PremiumSurfaceCard(
            onTap: () => onNavigateTab(1),
            padding: const EdgeInsets.all(14),
            child: Row(
              children: [
                Icon(Icons.forum_outlined, color: Theme.of(context).colorScheme.primary),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    'No conversations yet. Discover a nearby peer to start private offline chat.',
                    style: Theme.of(context).textTheme.bodyMedium,
                  ),
                ),
                const Icon(Icons.chevron_right, size: 18),
              ],
            ),
          )
        else
          ...recentChats.map((m) => Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: PremiumSurfaceCard(
                  onTap: () => onNavigateTab(2),
                  padding: const EdgeInsets.all(12),
                  child: Row(
                    children: [
                      InitialsAvatar(name: m.isMine ? (m.recipientDeviceId ?? 'Group') : m.senderName, size: 38),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                Expanded(
                                  child: Text(
                                    m.channelType == 'WIFI_DIRECT_EMERGENCY'
                                        ? 'Wi-Fi Direct • ${m.isMine ? (m.recipientDeviceId ?? 'All Peers') : m.senderName}'
                                        : (m.isMine ? 'To ${m.recipientDeviceId ?? m.groupId ?? 'Group'}' : m.senderName),
                                    style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13.5),
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                  ),
                                ),
                                StatusPill(
                                  label: m.deliveryStatus,
                                  backgroundColor: Theme.of(context).colorScheme.surfaceContainerHighest,
                                  textColor: Theme.of(context).textTheme.bodyMedium!.color!,
                                ),
                              ],
                            ),
                            const SizedBox(height: 2),
                            Text(
                              m.textBody ?? m.contentType,
                              style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 12.5),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
              )),

        const SizedBox(height: 16),

        // Recent SOS Activity
        SectionHeader(
          title: 'Recent SOS Activity',
          trailing: snapshot.reports.isEmpty ? null : 'Triage All',
          onTrailingTap: () => onNavigateTab(4),
        ),
        const SizedBox(height: 10),
        if (snapshot.reports.isEmpty)
          PremiumSurfaceCard(
            padding: const EdgeInsets.all(16),
            child: Text(
              'No emergency SOS logs yet. BLE monitoring and offline storage stay active.',
              style: Theme.of(context).textTheme.bodyMedium,
            ),
          )
        else
          ...snapshot.reports.take(4).map((r) => Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: _HomeSosCard(report: r, bridge: bridge),
              )),
      ],
    );
  }

  void _openSosComposer(BuildContext context) {
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => _SosComposerModal(bridge: bridge, lang: snapshot.preferredLanguage),
    );
  }

  void _openWifiDirectEmergencySheet(BuildContext context) {
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      builder: (_) => _WifiDirectEmergencyModal(snapshot: snapshot, bridge: bridge),
    );
  }
}

class _UrgentInboundAlertCard extends StatelessWidget {
  final List<NativeBleBeacon> beacons;
  final List<NativeSosReport> unackedReports;
  final NativeBridgeClient bridge;
  final VoidCallback onOpenNearby;
  final ValueChanged<String>? onOpenReportDetails;

  const _UrgentInboundAlertCard({
    required this.beacons,
    required this.unackedReports,
    required this.bridge,
    required this.onOpenNearby,
    this.onOpenReportDetails,
  });

  @override
  Widget build(BuildContext context) {
    final topReport = unackedReports.isNotEmpty ? unackedReports.first : null;
    final topBeacon = beacons.isNotEmpty ? beacons.first : null;
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: Theme.of(context).brightness == Brightness.dark
            ? ResQNetColors.emergencyRedDarkSoft
            : ResQNetColors.emergencyRedSoft,
        borderRadius: BorderRadius.circular(ResQNetRadius.lg),
        border: Border.all(color: ResQNetColors.emergencyRed.withValues(alpha: 0.45)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              const BreathingStatusDot(color: ResQNetColors.emergencyRed, size: 9, animate: true),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  topReport != null
                      ? 'INCOMING SOS • P${topReport.priority} ${topReport.category}'
                      : 'NEARBY SOS BEACON • P${topBeacon!.priority} ${topBeacon.category}',
                  style: const TextStyle(color: ResQNetColors.emergencyRed, fontWeight: FontWeight.w700, fontSize: 13.5),
                ),
              ),
            ],
          ),
          const SizedBox(height: 6),
          Text(
            topReport != null
                ? '${topReport.senderName}: ${topReport.description}'
                : 'Detected BLE beacon ${topBeacon!.senderTag} (${topBeacon.rssi} dBm). Connect via Wi-Fi Direct to receive complete SOS.',
            style: Theme.of(context).textTheme.bodyLarge?.copyWith(fontSize: 13.5),
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            children: [
              if (topReport != null)
                FilledButton(
                  style: FilledButton.styleFrom(backgroundColor: ResQNetColors.emergencyRed),
                  onPressed: () async {
                    await bridge.markSosReadAndSilence(topReport.id);
                    await bridge.acknowledgeSos(topReport.id, 'Acknowledged');
                  },
                  child: const Text('Acknowledge & Silence'),
                )
              else
                FilledButton(
                  style: FilledButton.styleFrom(backgroundColor: ResQNetColors.emergencyRed),
                  onPressed: onOpenNearby,
                  child: const Text('Open Nearby to Receive'),
                ),
              if (topReport != null && onOpenReportDetails != null)
                OutlinedButton(
                  onPressed: () => onOpenReportDetails!(topReport.id),
                  child: const Text('Details'),
                ),
            ],
          ),
        ],
      ),
    );
  }
}

class _HomeSosCard extends StatelessWidget {
  final NativeSosReport report;
  final NativeBridgeClient bridge;
  const _HomeSosCard({required this.report, required this.bridge});

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final ackDone = report.ackStatus == 'RESOLVED' || report.ackStatus == 'RESPONDER_ACK';
    return PremiumSurfaceCard(
      padding: const EdgeInsets.all(14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              StatusPill(
                label: 'P${report.priority} ${report.category}',
                backgroundColor: report.priority >= 4
                    ? (isDark ? ResQNetColors.emergencyRedDarkSoft : ResQNetColors.emergencyRedSoft)
                    : Theme.of(context).colorScheme.surfaceContainerHighest,
                textColor: report.priority >= 4 ? ResQNetColors.emergencyRed : Theme.of(context).colorScheme.primary,
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  report.isMine ? 'Your SOS' : report.senderName,
                  style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13.5),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
              ),
              Text(
                report.localStatus,
                style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 11.5, fontWeight: FontWeight.w600),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Text(report.description, maxLines: 2, overflow: TextOverflow.ellipsis),
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 4,
            children: [
              StatusPill(
                label: report.reachedDevices.isEmpty
                    ? '0 peers reached'
                    : 'Reached: ${report.reachedDevices.join(", ")}',
                backgroundColor: report.reachedDevices.isNotEmpty
                    ? (isDark ? ResQNetColors.safeGreenDarkSoft : ResQNetColors.safeGreenSoft)
                    : Theme.of(context).colorScheme.surfaceContainerHighest,
                textColor: report.reachedDevices.isNotEmpty
                    ? ResQNetColors.safeGreen
                    : Theme.of(context).textTheme.bodyMedium!.color!,
              ),
              StatusPill(
                label: ackDone ? report.ackStatus : report.cloudStatus,
                backgroundColor: ackDone
                    ? (isDark ? ResQNetColors.safeGreenDarkSoft : ResQNetColors.safeGreenSoft)
                    : Theme.of(context).colorScheme.surfaceContainerHighest,
                textColor: ackDone ? ResQNetColors.safeGreen : Theme.of(context).textTheme.bodyMedium!.color!,
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _WifiDirectEmergencyModal extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;
  const _WifiDirectEmergencyModal({required this.snapshot, required this.bridge});

  @override
  State<_WifiDirectEmergencyModal> createState() => _WifiDirectEmergencyModalState();
}

class _WifiDirectEmergencyModalState extends State<_WifiDirectEmergencyModal> {
  final _msgCtrl = TextEditingController();
  String? _selectedPeer;
  bool _includeLoc = true;
  bool _sending = false;

  @override
  void dispose() {
    _msgCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final peers = widget.snapshot.wifiPeers;
    return Padding(
      padding: EdgeInsets.fromLTRB(20, 16, 20, MediaQuery.of(context).viewInsets.bottom + 24),
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                const Icon(Icons.wifi_tethering, color: ResQNetColors.directAmber),
                const SizedBox(width: 8),
                const Expanded(
                  child: Text('Wi-Fi Direct Emergency', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700)),
                ),
                FilledButton.tonal(
                  onPressed: widget.bridge.discoverPeers,
                  child: const Text('Discover'),
                ),
              ],
            ),
            const SizedBox(height: 6),
            Text(
              'Sends urgent text directly over Wi-Fi Direct TCP (port 8888, host 192.168.49.1). Does NOT broadcast BLE SOS beacons or trigger alarm vibration.',
              style: Theme.of(context).textTheme.bodyMedium,
            ),
            const SizedBox(height: 12),
            if (peers.isEmpty)
              PremiumSurfaceCard(
                padding: const EdgeInsets.all(12),
                child: Text(
                  'No Wi-Fi Direct peers discovered yet. Tap Discover above or send to currently linked TCP peer (${widget.snapshot.tcpPeersCount} connected).',
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
              )
            else
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: peers.map((p) {
                  final selected = _selectedPeer == p.deviceName;
                  return ChoiceChip(
                    label: Text('${p.deviceName} (${p.statusLabel})'),
                    selected: selected,
                    onSelected: (_) {
                      setState(() => _selectedPeer = p.deviceName);
                      if (p.statusLabel != 'Connected') {
                        widget.bridge.connectToPeer(p.deviceAddress);
                      }
                    },
                  );
                }).toList(),
              ),
            const SizedBox(height: 12),
            TextField(
              controller: _msgCtrl,
              maxLines: 3,
              decoration: const InputDecoration(
                labelText: 'Emergency Message Text',
                hintText: 'State exact location, hazard, or assistance required...',
              ),
            ),
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              value: _includeLoc,
              onChanged: (v) => setState(() => _includeLoc = v),
              title: const Text('Include GPS coordinates if available'),
            ),
            const SizedBox(height: 8),
            FilledButton(
              style: FilledButton.styleFrom(backgroundColor: ResQNetColors.directAmber),
              onPressed: _sending
                  ? null
                  : () async {
                      final txt = _msgCtrl.text.trim();
                      if (txt.isEmpty) return;
                      setState(() => _sending = true);
                      await widget.bridge.sendWifiDirectEmergency(
                        recipientId: _selectedPeer,
                        text: txt,
                        includeLocation: _includeLoc,
                      );
                      if (context.mounted) {
                        Navigator.pop(context);
                        ScaffoldMessenger.of(context).showSnackBar(
                          const SnackBar(content: Text('Wi-Fi Direct emergency text queued/sent (no BLE beacon).')),
                        );
                      }
                    },
              child: Text(_sending ? 'Sending...' : 'Send Wi-Fi Direct Emergency'),
            ),
          ],
        ),
      ),
    );
  }
}

class _SosComposerModal extends StatefulWidget {
  final NativeBridgeClient bridge;
  final String lang;
  const _SosComposerModal({required this.bridge, required this.lang});

  @override
  State<_SosComposerModal> createState() => _SosComposerModalState();
}

class _SosComposerModalState extends State<_SosComposerModal> {
  String _category = 'MEDICAL';
  int _priority = 4;
  int _people = 1;
  int _injured = 0;
  bool _includeLoc = true;
  bool _recording = false;
  double _ampLevel = 0.25;
  Timer? _ampTimer;
  String? _voicePath;
  int _voiceSec = 0;
  String? _photoUri;
  final _descCtrl = TextEditingController();

  @override
  void dispose() {
    _ampTimer?.cancel();
    _descCtrl.dispose();
    super.dispose();
  }

  Future<void> _toggleVoice() async {
    if (!_recording) {
      final r = await widget.bridge.startVoiceRecording();
      if (r['ok'] == true && mounted) {
        setState(() => _recording = true);
        _ampTimer = Timer.periodic(const Duration(milliseconds: 140), (_) async {
          final a = await widget.bridge.getRecordingAmplitude();
          if (mounted && _recording) setState(() => _ampLevel = a);
        });
      }
    } else {
      _ampTimer?.cancel();
      final r = await widget.bridge.stopVoiceRecording();
      if (mounted) {
        setState(() {
          _recording = false;
          _voicePath = r['path']?.toString();
          _voiceSec = (r['durationSec'] as num?)?.toInt() ?? 1;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.fromLTRB(20, 16, 20, MediaQuery.of(context).viewInsets.bottom + 24),
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Text('Broadcast Emergency SOS', style: TextStyle(fontSize: 19, fontWeight: FontWeight.w700)),
            const SizedBox(height: 4),
            Text(
              'Emits compact BLE emergency beacon + propagates across offline mesh & Wi-Fi Direct.',
              style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 12),
            ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              runSpacing: 6,
              children: ['MEDICAL', 'TRAPPED', 'FIRE', 'ACCIDENT', 'SUPPLIES', 'OTHER']
                  .map((c) => ChoiceChip(
                        label: Text(c),
                        selected: _category == c,
                        onSelected: (_) => setState(() => _category = c),
                      ))
                  .toList(),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _descCtrl,
              maxLines: 3,
              decoration: const InputDecoration(labelText: 'What happened? (optional details)'),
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
                Text('Priority P$_priority', style: const TextStyle(fontWeight: FontWeight.w600)),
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
                IconButton(onPressed: () => setState(() => _people++), icon: const Icon(Icons.person_add_outlined)),
                IconButton(onPressed: () => setState(() => _injured++), icon: const Icon(Icons.healing_outlined)),
              ],
            ),
            SwitchListTile(
              value: _includeLoc,
              onChanged: (v) => setState(() => _includeLoc = v),
              title: const Text('Include Offline GPS'),
              contentPadding: EdgeInsets.zero,
            ),
            if (_recording)
              Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: PremiumSurfaceCard(
                  padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                  child: Row(
                    children: [
                      const BreathingStatusDot(color: ResQNetColors.emergencyRed, size: 9, animate: true),
                      const SizedBox(width: 8),
                      const Text('Recording... ', style: TextStyle(fontWeight: FontWeight.w600, fontSize: 12.5)),
                      const SizedBox(width: 6),
                      Expanded(
                        child: AudioWaveformBars(
                          level: _ampLevel,
                          active: true,
                          activeColor: ResQNetColors.emergencyRed,
                          inactiveColor: Theme.of(context).dividerColor,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            Wrap(
              spacing: 8,
              runSpacing: 6,
              children: [
                FilledButton.tonalIcon(
                  onPressed: _toggleVoice,
                  icon: Icon(_recording ? Icons.stop : Icons.mic_none),
                  label: Text(_recording ? 'Stop' : (_voicePath == null ? 'Voice Note' : 'Voice ${_voiceSec}s')),
                ),
                FilledButton.tonalIcon(
                  onPressed: () async {
                    final r = await widget.bridge.capturePhoto();
                    if (r['ok'] == true && mounted) setState(() => _photoUri = r['path']?.toString());
                  },
                  icon: const Icon(Icons.photo_camera_outlined),
                  label: Text(_photoUri == null ? 'Camera' : 'Photo Ready'),
                ),
                OutlinedButton.icon(
                  onPressed: () async {
                    final r = await widget.bridge.pickPhoto();
                    if (r['ok'] == true && mounted) setState(() => _photoUri = r['path']?.toString());
                  },
                  icon: const Icon(Icons.photo_library_outlined),
                  label: const Text('Gallery'),
                ),
              ],
            ),
            if (_photoUri != null && File(_photoUri!).existsSync()) ...[
              const SizedBox(height: 10),
              ClipRRect(
                borderRadius: BorderRadius.circular(12),
                child: Image.file(File(_photoUri!), height: 110, fit: BoxFit.cover),
              ),
            ],
            const SizedBox(height: 16),
            SizedBox(
              height: 50,
              child: FilledButton(
                style: FilledButton.styleFrom(backgroundColor: ResQNetColors.emergencyRed, foregroundColor: Colors.white),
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
                child: const Text('Send Offline SOS'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
