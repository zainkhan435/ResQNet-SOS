import 'package:flutter/material.dart';
import '../native_bridge.dart';
import '../theme/resqnet_theme.dart';
import '../widgets/motion.dart';

class NearbyScreen extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;
  final void Function(String peerId, String displayName) onOpenChatPeer;

  const NearbyScreen({
    super.key,
    required this.snapshot,
    required this.bridge,
    required this.onOpenChatPeer,
  });

  @override
  State<NearbyScreen> createState() => _NearbyScreenState();
}

class _NearbyScreenState extends State<NearbyScreen> {
  int _segment = 0; // 0 = Nearby People, 1 = Community Network
  final TextEditingController _communityNoteCtrl = TextEditingController();
  bool _sendingCommunity = false;
  bool _refreshingPresence = false;

  @override
  void dispose() {
    _communityNoteCtrl.dispose();
    super.dispose();
  }

  String _formatAge(int timestampMs) {
    if (timestampMs <= 0) return 'Never refreshed';
    final diffSec = ((DateTime.now().millisecondsSinceEpoch - timestampMs) / 1000).round();
    if (diffSec < 15) return 'Just now';
    if (diffSec < 60) return '${diffSec}s ago';
    final mins = (diffSec / 60).round();
    if (mins < 60) return '${mins}m ago';
    final hrs = (mins / 60).round();
    if (hrs < 24) return '${hrs}h ago';
    return '${(hrs / 24).round()}d ago';
  }

  String _distanceBandFromRssi(int rssi) {
    if (rssi >= -55) return 'Immediate (< 3 m)';
    if (rssi >= -72) return 'Near (3–15 m)';
    return 'In range (15 m+)';
  }

  Future<void> _sendCommunityUpdate() async {
    final text = _communityNoteCtrl.text.trim();
    if (text.isEmpty) return;
    setState(() => _sendingCommunity = true);
    await widget.bridge.sendGroupMessage(
      groupId: 'community-broadcast',
      groupName: 'Community Broadcast',
      text: text,
      shareLocation: true,
    );
    if (!mounted) return;
    setState(() {
      _sendingCommunity = false;
      _communityNoteCtrl.clear();
    });
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Community update queued for offline mesh relay.')),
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

    return ListView(
      padding: const EdgeInsets.fromLTRB(
        ResQNetSpacing.base,
        ResQNetSpacing.md,
        ResQNetSpacing.base,
        104,
      ),
      children: [
        Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Nearby & Mesh',
                    style: Theme.of(context).textTheme.headlineMedium?.copyWith(color: textPrimary),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    'BLE beacon radar + Wi-Fi Direct TCP links (no router required)',
                    style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: textSecondary),
                  ),
                ],
              ),
            ),
            IconButton.filledTonal(
              tooltip: 'Refresh Discovery',
              onPressed: () {
                widget.bridge.discoverPeers();
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('Scanning Wi-Fi Direct & BLE peers...')),
                );
              },
              icon: const Icon(Icons.refresh_rounded),
            ),
          ],
        ),
        const SizedBox(height: ResQNetSpacing.base),
        Container(
          padding: const EdgeInsets.all(4),
          decoration: BoxDecoration(
            color: subtle,
            borderRadius: BorderRadius.circular(ResQNetRadius.lg),
            border: Border.all(color: border),
          ),
          child: Row(
            children: [
              _SegmentTab(
                label: 'Nearby People (${snap.tcpPeersCount + snap.wifiPeers.length + snap.blePeersCount})',
                selected: _segment == 0,
                onTap: () => setState(() => _segment = 0),
              ),
              _SegmentTab(
                label: 'Community Network',
                selected: _segment == 1,
                onTap: () => setState(() => _segment = 1),
              ),
            ],
          ),
        ),
        const SizedBox(height: ResQNetSpacing.base),
        if (_segment == 0)
          ..._buildNearbyPeopleTab(context, snap, dark, textPrimary, textSecondary)
        else
          ..._buildCommunityTab(context, snap, dark, textPrimary, textSecondary),
      ],
    );
  }

  List<Widget> _buildNearbyPeopleTab(
    BuildContext context,
    NativeSnapshot snap,
    bool dark,
    Color textPrimary,
    Color textSecondary,
  ) {
    final missingRequirements = <Widget>[];
    if (!snap.hasP2pPermissions || !snap.hasBlePermissions || !snap.hasLocationPermission) {
      missingRequirements.add(
        ActionChip(
          avatar: const Icon(Icons.verified_user_outlined, size: 16),
          label: const Text('Grant Permissions'),
          onPressed: widget.bridge.requestAllConnectivityPermissions,
        ),
      );
    }
    if (!snap.isWifiEnabled) {
      missingRequirements.add(
        ActionChip(
          avatar: const Icon(Icons.wifi_off_rounded, size: 16),
          label: const Text('Open Wi-Fi'),
          onPressed: widget.bridge.openWifiSettings,
        ),
      );
    }
    if (!snap.isBluetoothEnabled) {
      missingRequirements.add(
        ActionChip(
          avatar: const Icon(Icons.bluetooth_disabled_rounded, size: 16),
          label: const Text('Open Bluetooth'),
          onPressed: widget.bridge.openBluetoothSettings,
        ),
      );
    }
    if (!snap.isLocationServiceEnabled) {
      missingRequirements.add(
        ActionChip(
          avatar: const Icon(Icons.location_off_outlined, size: 16),
          label: const Text('Enable GPS'),
          onPressed: widget.bridge.openLocationSettings,
        ),
      );
    }

    final noNearbyAtAll = snap.tcpConnectedPeers.isEmpty &&
        snap.wifiPeers.isEmpty &&
        snap.blePeers.isEmpty &&
        snap.bleBeacons.isEmpty;

    return [
      if (missingRequirements.isNotEmpty) ...[
        PremiumSurfaceCard(
          backgroundColor: dark ? ResQNetColors.directAmberDarkSoft : ResQNetColors.directAmberSoft,
          borderColor: ResQNetColors.directAmber.withValues(alpha: 0.4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  const Icon(Icons.tune_rounded, color: ResQNetColors.directAmber, size: 18),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      'Radio setup incomplete',
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              Text(
                'Wi-Fi Direct and BLE require Wi-Fi, Bluetooth, and system Location enabled (Android hardware requirement).',
                style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: textSecondary),
              ),
              const SizedBox(height: 10),
              Wrap(spacing: 8, runSpacing: 6, children: missingRequirements),
            ],
          ),
        ),
        const SizedBox(height: ResQNetSpacing.md),
      ],
      PremiumSurfaceCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                StatusPill(
                  label: snap.isDiscovering ? 'Discovering Peers' : 'Discovery ${snap.discoveryStatus}',
                  backgroundColor: snap.isDiscovering
                      ? ResQNetColors.safeGreenSoft
                      : (dark ? ResQNetColors.darkSubtle : ResQNetColors.lightSubtle),
                  textColor: snap.isDiscovering ? ResQNetColors.safeGreen : textSecondary,
                  animateDot: snap.isDiscovering,
                ),
                const Spacer(),
                Text(
                  snap.thisDeviceName.isNotEmpty ? snap.thisDeviceName : snap.deviceId,
                  style: Theme.of(context).textTheme.labelMedium?.copyWith(color: textSecondary),
                ),
              ],
            ),
            if (snap.lastTransportError != null && snap.lastTransportError!.trim().isNotEmpty) ...[
              const SizedBox(height: 8),
              Text(
                snap.lastTransportError!,
                style: Theme.of(context).textTheme.bodySmall?.copyWith(color: ResQNetColors.emergencyRed),
              ),
            ],
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: FilledButton.icon(
                    onPressed: widget.bridge.discoverPeers,
                    icon: const Icon(Icons.radar_rounded, size: 18),
                    label: const Text('Scan Nearby'),
                  ),
                ),
                const SizedBox(width: 8),
                OutlinedButton.icon(
                  onPressed: () async {
                    final loc = await widget.bridge.refreshLocationNow();
                    if (!context.mounted) return;
                    ScaffoldMessenger.of(context).showSnackBar(
                      SnackBar(
                        content: Text(
                          loc['ok'] == true
                              ? 'GPS refreshed (${(loc['lat'] as num?)?.toStringAsFixed(4)}, ${(loc['lng'] as num?)?.toStringAsFixed(4)})'
                              : 'Waiting for GNSS fix (${loc['error'] ?? 'enable GPS outdoors'})',
                        ),
                      ),
                    );
                  },
                  icon: const Icon(Icons.my_location_rounded, size: 18),
                  label: const Text('GPS Fix'),
                ),
              ],
            ),
          ],
        ),
      ),
      const SizedBox(height: ResQNetSpacing.lg),

      if (snap.bleBeacons.isNotEmpty) ...[
        const SectionHeader(title: 'Urgent BLE Emergency Beacons'),
        const SizedBox(height: ResQNetSpacing.sm),
        ...snap.bleBeacons.map((b) => Padding(
              padding: const EdgeInsets.only(bottom: ResQNetSpacing.sm),
              child: PremiumSurfaceCard(
                backgroundColor: dark ? ResQNetColors.emergencyRedDarkSoft : ResQNetColors.emergencyRedSoft,
                borderColor: ResQNetColors.emergencyRed.withValues(alpha: 0.35),
                child: Row(
                  children: [
                    CircleAvatar(
                      backgroundColor: ResQNetColors.emergencyRed,
                      child: const Icon(Icons.sos_rounded, color: Colors.white, size: 18),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '${b.matchedDeviceName ?? b.senderTag} • ${b.category} (P${b.priority})',
                            style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            '${_distanceBandFromRssi(b.rssi)} (${b.rssi} dBm) • TTL ${b.ttl}${b.isRelayed ? ' • Relayed' : ''}',
                            style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                          ),
                        ],
                      ),
                    ),
                    Text(_formatAge(b.detectedAtMs),
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(color: textSecondary)),
                  ],
                ),
              ),
            )),
        const SizedBox(height: ResQNetSpacing.md),
      ],

      if (snap.tcpConnectedPeers.isNotEmpty) ...[
        const SectionHeader(title: 'Wi-Fi Direct Active Links'),
        const SizedBox(height: ResQNetSpacing.sm),
        ...snap.tcpConnectedPeers.map((peer) => Padding(
              padding: const EdgeInsets.only(bottom: ResQNetSpacing.sm),
              child: PremiumSurfaceCard(
                child: Row(
                  children: [
                    InitialsAvatar(
                      name: peer.displayName ?? peer.deviceId ?? peer.remoteIp,
                      backgroundColor: ResQNetColors.safeGreenSoft,
                      textColor: ResQNetColors.safeGreen,
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            peer.displayName?.isNotEmpty == true
                                ? peer.displayName!
                                : (peer.deviceId ?? 'Linked Device'),
                            style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            '${peer.remoteIp}:8888 • E2E TCP Ready',
                            style: Theme.of(context).textTheme.bodySmall?.copyWith(color: ResQNetColors.safeGreen),
                          ),
                        ],
                      ),
                    ),
                    FilledButton.tonal(
                      onPressed: () => widget.onOpenChatPeer(
                        peer.deviceId ?? peer.remoteIp,
                        peer.displayName ?? peer.remoteIp,
                      ),
                      child: const Text('Chat'),
                    ),
                    const SizedBox(width: 6),
                    IconButton(
                      tooltip: 'Disconnect Peer',
                      onPressed: widget.bridge.disconnectPeer,
                      icon: const Icon(Icons.link_off_rounded),
                    ),
                  ],
                ),
              ),
            )),
        const SizedBox(height: ResQNetSpacing.md),
      ],

      if (snap.wifiPeers.isNotEmpty) ...[
        const SectionHeader(title: 'Discovered Wi-Fi Direct Devices'),
        const SizedBox(height: ResQNetSpacing.sm),
        ...snap.wifiPeers.map((p) {
          final isConnected = p.status == 0;
          return Padding(
            padding: const EdgeInsets.only(bottom: ResQNetSpacing.sm),
            child: PremiumSurfaceCard(
              child: Row(
                children: [
                  InitialsAvatar(name: p.deviceName),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(p.deviceName,
                            style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
                        const SizedBox(height: 2),
                        Text(
                          '${p.statusLabel} • ${p.deviceAddress}',
                          style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                        ),
                      ],
                    ),
                  ),
                  FilledButton(
                    onPressed: isConnected
                        ? () => widget.onOpenChatPeer(p.deviceName, p.deviceName)
                        : () {
                            widget.bridge.connectToPeer(p.deviceAddress);
                            ScaffoldMessenger.of(context).showSnackBar(
                              SnackBar(content: Text('Connecting to ${p.deviceName}...')),
                            );
                          },
                    child: Text(isConnected ? 'Message' : 'Connect'),
                  ),
                ],
              ),
            ),
          );
        }),
        const SizedBox(height: ResQNetSpacing.md),
      ],

      if (snap.blePeers.isNotEmpty) ...[
        const SectionHeader(title: 'Nearby BLE ResQNet Signals'),
        const SizedBox(height: ResQNetSpacing.sm),
        ...snap.blePeers.map((b) => Padding(
              padding: const EdgeInsets.only(bottom: ResQNetSpacing.sm),
              child: PremiumSurfaceCard(
                child: Row(
                  children: [
                    InitialsAvatar(
                      name: b.deviceName,
                      backgroundColor: b.isEmergencyBeacon
                          ? ResQNetColors.emergencyRedSoft
                          : ResQNetColors.cobalt.withValues(alpha: 0.12),
                      textColor: b.isEmergencyBeacon ? ResQNetColors.emergencyRed : ResQNetColors.cobalt,
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            b.deviceName,
                            style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            '${_distanceBandFromRssi(b.rssi)} • Seen ${_formatAge(b.lastSeenMs)}',
                            style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                          ),
                        ],
                      ),
                    ),
                    _RssiSignalBars(rssi: b.rssi),
                    const SizedBox(width: 8),
                    IconButton(
                      tooltip: 'Message / Select Peer',
                      onPressed: () => widget.onOpenChatPeer(
                        b.senderTag.isNotEmpty ? b.senderTag : b.deviceName,
                        b.deviceName,
                      ),
                      icon: const Icon(Icons.chat_bubble_outline_rounded),
                    ),
                  ],
                ),
              ),
            )),
      ],

      if (noNearbyAtAll)
        EmptyStateView(
          icon: Icons.wifi_tethering_rounded,
          title: 'No nearby devices detected yet',
          subtitle:
              'Keep ResQNet open on nearby phones with Wi-Fi and Bluetooth on. Emergency beacons trigger automatically over BLE without pairing.',
          action: FilledButton.icon(
            onPressed: widget.bridge.discoverPeers,
            icon: const Icon(Icons.radar_rounded, size: 18),
            label: const Text('Start Peer Scan'),
          ),
        ),
    ];
  }

  List<Widget> _buildCommunityTab(
    BuildContext context,
    NativeSnapshot snap,
    bool dark,
    Color textPrimary,
    Color textSecondary,
  ) {
    final missingPeers = snap.heartbeats.where((h) => h.reachabilityStatus == 'MISSING_ALERT').toList();
    final activePeers = snap.heartbeats.where((h) => h.reachabilityStatus != 'MISSING_ALERT').toList();

    return [
      PremiumSurfaceCard(
        child: Row(
          children: [
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: snap.disasterModeEnabled ? ResQNetColors.emergencyRedSoft : ResQNetColors.cobalt.withValues(alpha: 0.12),
                borderRadius: BorderRadius.circular(14),
              ),
              child: Icon(
                Icons.cell_tower_rounded,
                color: snap.disasterModeEnabled ? ResQNetColors.emergencyRed : ResQNetColors.cobalt,
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Disaster Mesh Mode',
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
                  const SizedBox(height: 2),
                  Text(
                    'Heartbeats, Missing Radar & multi-hop forwarding (TTL 4, max 6, 24h expiry, deduplicated).',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                  ),
                ],
              ),
            ),
            Switch(
              value: snap.disasterModeEnabled,
              onChanged: (v) => widget.bridge.setDisasterMode(v),
            ),
          ],
        ),
      ),
      const SizedBox(height: ResQNetSpacing.md),

      PremiumSurfaceCard(
        child: Row(
          children: [
            const Icon(Icons.schedule_rounded, size: 20, color: ResQNetColors.cobalt),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Community Presence Refresh',
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
                  const SizedBox(height: 2),
                  Text(
                    'Background schedule: every 30m • Last updated: ${_formatAge(snap.lastPresenceRefreshMs)}',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                  ),
                ],
              ),
            ),
            FilledButton.tonal(
              onPressed: _refreshingPresence
                  ? null
                  : () async {
                      setState(() => _refreshingPresence = true);
                      await widget.bridge.refreshPresenceNow();
                      if (!mounted) return;
                      setState(() => _refreshingPresence = false);
                    },
              child: Text(_refreshingPresence ? 'Refreshing...' : 'Refresh Presence'),
            ),
          ],
        ),
      ),
      const SizedBox(height: ResQNetSpacing.md),

      ScaleTap(
        onTap: () {
          widget.bridge.sendSafeCheckIn('I am safe and reachable via ResQNet mesh.');
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(content: Text('"I AM SAFE" broadcast queued for peers and cloud sync.')),
          );
        },
        child: PremiumSurfaceCard(
          backgroundColor: dark ? ResQNetColors.safeGreenDarkSoft : ResQNetColors.safeGreenSoft,
          borderColor: ResQNetColors.safeGreen.withValues(alpha: 0.4),
          child: Row(
            children: [
              const Icon(Icons.verified_user_rounded, color: ResQNetColors.safeGreen, size: 28),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('Broadcast "I AM SAFE"',
                        style: Theme.of(context).textTheme.titleMedium?.copyWith(color: ResQNetColors.safeGreen)),
                    Text(
                      'Share a calm check-in across linked peers without triggering emergency alarms.',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                    ),
                  ],
                ),
              ),
              const Icon(Icons.arrow_forward_ios_rounded, size: 16, color: ResQNetColors.safeGreen),
            ],
          ),
        ),
      ),
      const SizedBox(height: ResQNetSpacing.md),

      PremiumSurfaceCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Community Update',
                style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
            const SizedBox(height: 8),
            Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _communityNoteCtrl,
                    decoration: const InputDecoration(
                      hintText: 'Share shelter status, blocked road, or water point...',
                    ),
                  ),
                ),
                const SizedBox(width: 8),
                IconButton.filled(
                  onPressed: _sendingCommunity ? null : _sendCommunityUpdate,
                  icon: const Icon(Icons.send_rounded),
                ),
              ],
            ),
          ],
        ),
      ),
      const SizedBox(height: ResQNetSpacing.lg),

      if (missingPeers.isNotEmpty) ...[
        const SectionHeader(title: 'Missing Device Alerts (Last Known)'),
        const SizedBox(height: ResQNetSpacing.sm),
        ...missingPeers.map((h) => _HeartbeatTile(heartbeat: h, textPrimary: textPrimary, textSecondary: textSecondary)),
        const SizedBox(height: ResQNetSpacing.md),
      ],

      const SectionHeader(title: 'Community Heartbeat Roster'),
      const SizedBox(height: ResQNetSpacing.sm),
      if (activePeers.isEmpty && missingPeers.isEmpty)
        const EmptyStateView(
          icon: Icons.radar_outlined,
          title: 'No community heartbeats yet',
          subtitle: 'Enable Disaster Mesh Mode or connect with nearby ResQNet devices to view live member presence.',
        )
      else
        ...activePeers.map((h) => _HeartbeatTile(heartbeat: h, textPrimary: textPrimary, textSecondary: textSecondary)),

      if (snap.safeCheckIns.isNotEmpty) ...[
        const SizedBox(height: ResQNetSpacing.md),
        const SectionHeader(title: 'Recent Safety Check-Ins'),
        const SizedBox(height: ResQNetSpacing.sm),
        ...snap.safeCheckIns.take(6).map((c) => Padding(
              padding: const EdgeInsets.only(bottom: ResQNetSpacing.xs),
              child: PremiumSurfaceCard(
                padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                child: Row(
                  children: [
                    const Icon(Icons.check_circle_rounded, color: ResQNetColors.safeGreen, size: 18),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Text(
                        '${c.senderName}: ${c.textBody ?? 'I am safe'}',
                        style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: textPrimary),
                      ),
                    ),
                    Text(_formatAge(c.sentAtMs),
                        style: Theme.of(context).textTheme.labelSmall?.copyWith(color: textSecondary)),
                  ],
                ),
              ),
            )),
      ],
    ];
  }
}

class _SegmentTab extends StatelessWidget {
  final String label;
  final bool selected;
  final VoidCallback onTap;

  const _SegmentTab({required this.label, required this.selected, required this.onTap});

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    return Expanded(
      child: GestureDetector(
        onTap: onTap,
        child: AnimatedContainer(
          duration: ResQNetMotion.quick,
          curve: ResQNetMotion.easeOut,
          padding: const EdgeInsets.symmetric(vertical: 10, horizontal: 8),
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
              fontSize: 13,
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

class _RssiSignalBars extends StatelessWidget {
  final int rssi;

  const _RssiSignalBars({required this.rssi});

  @override
  Widget build(BuildContext context) {
    final bars = rssi >= -55 ? 4 : (rssi >= -68 ? 3 : (rssi >= -82 ? 2 : 1));
    final color = bars >= 3 ? ResQNetColors.safeGreen : (bars == 2 ? ResQNetColors.directAmber : ResQNetColors.emergencyRed);
    return Row(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.end,
      children: List.generate(4, (i) {
        final active = i < bars;
        return Container(
          width: 3.5,
          height: 6.0 + (i * 3.5),
          margin: const EdgeInsets.symmetric(horizontal: 1),
          decoration: BoxDecoration(
            color: active ? color : color.withValues(alpha: 0.2),
            borderRadius: BorderRadius.circular(2),
          ),
        );
      }),
    );
  }
}

class _HeartbeatTile extends StatelessWidget {
  final NativeDeviceHeartbeat heartbeat;
  final Color textPrimary;
  final Color textSecondary;

  const _HeartbeatTile({
    required this.heartbeat,
    required this.textPrimary,
    required this.textSecondary,
  });

  @override
  Widget build(BuildContext context) {
    final missing = heartbeat.reachabilityStatus == 'MISSING_ALERT';
    final safe = heartbeat.safetyStatus == 'SAFE';
    final gpsText = (heartbeat.lastLat != null && heartbeat.lastLng != null)
        ? ' • Last GPS ${heartbeat.lastLat!.toStringAsFixed(4)}, ${heartbeat.lastLng!.toStringAsFixed(4)}'
        : '';
    return Padding(
      padding: const EdgeInsets.only(bottom: ResQNetSpacing.sm),
      child: PremiumSurfaceCard(
        child: Row(
          children: [
            InitialsAvatar(
              name: heartbeat.displayName,
              backgroundColor: missing
                  ? ResQNetColors.emergencyRedSoft
                  : (safe ? ResQNetColors.safeGreenSoft : ResQNetColors.cobalt.withValues(alpha: 0.12)),
              textColor: missing ? ResQNetColors.emergencyRed : (safe ? ResQNetColors.safeGreen : ResQNetColors.cobalt),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(heartbeat.displayName,
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
                  const SizedBox(height: 2),
                  Text(
                    '${heartbeat.reachabilityStatus} • ${heartbeat.safetyStatus}'
                    '${heartbeat.batteryPercent != null ? ' • ${heartbeat.batteryPercent}%' : ''}$gpsText',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
