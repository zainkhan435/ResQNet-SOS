import 'dart:io';
import 'package:flutter/material.dart';
import 'l10n.dart';
import 'native_bridge.dart';
import 'screens/ai_assistant_sheet.dart';
import 'screens/chat_hub_screen.dart';
import 'screens/disaster_map_screen.dart';
import 'screens/home_screen.dart';
import 'screens/nearby_screen.dart';
import 'screens/onboarding_screen.dart';
import 'screens/profile_screen.dart';
import 'theme/resqnet_theme.dart';
import 'widgets/interactions.dart';
import 'widgets/motion.dart';
import 'widgets/navigation_chrome.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const ResQNetFlutterApp());
}

class ResQNetFlutterApp extends StatefulWidget {
  final NativeSnapshot? initialSnapshot;

  const ResQNetFlutterApp({super.key, this.initialSnapshot});

  @override
  State<ResQNetFlutterApp> createState() => _ResQNetFlutterAppState();
}

class _ResQNetFlutterAppState extends State<ResQNetFlutterApp> {
  final NativeBridgeClient _bridge = NativeBridgeClient();
  final PageController _pageCtrl = PageController();
  int _tabIndex = 0;
  bool _drawerOpen = false;
  bool _fabOpen = false;
  String? _selectedChatPeerId;
  String? _selectedChatPeerName;
  String? _focusedSosId;
  bool _handlingDeepLink = false;

  @override
  void initState() {
    super.initState();
    if (widget.initialSnapshot != null) {
      _bridge.state.value = widget.initialSnapshot!;
    }
    _bridge.startListening();
  }

  @override
  void dispose() {
    _pageCtrl.dispose();
    _bridge.dispose();
    super.dispose();
  }

  void _selectTab(int idx, {bool animate = true}) {
    final target = idx.clamp(0, 4);
    setState(() {
      _tabIndex = target;
      _drawerOpen = false;
      _fabOpen = false;
    });
    if (_pageCtrl.hasClients) {
      final reduced = ResQNetMotion.isReduced(context);
      if (!animate || reduced) {
        _pageCtrl.jumpToPage(target);
      } else {
        _pageCtrl.animateToPage(
          target,
          duration: ResQNetMotion.normal,
          curve: ResQNetMotion.easeOut,
        );
      }
    }
  }

  void _openAiScreen(BuildContext context, NativeSnapshot snap) {
    setState(() {
      _drawerOpen = false;
      _fabOpen = false;
    });
    pushExpandedScreen(
      context,
      builder: (_) => Material(
        color: Colors.transparent,
        child: SafeArea(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(8, 12, 8, 8),
            child: ClipRRect(
              borderRadius: BorderRadius.circular(28),
              child: AiAssistantSheet(snapshot: snap, bridge: _bridge),
            ),
          ),
        ),
      ),
    );
  }

  void _openReportDetailSheet(BuildContext context, NativeSnapshot snap, String sosId) {
    final match = snap.reports.where((r) => r.id == sosId).toList();
    if (match.isEmpty) {
      _focusedSosId = sosId;
      _selectTab(4);
      return;
    }
    final r = match.first;
    showModalBottomSheet(
      context: context,
      showDragHandle: true,
      builder: (ctx) => Padding(
        padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                StatusPill(
                  label: 'P${r.priority} ${r.category}',
                  backgroundColor: ResQNetColors.emergencyRedSoft,
                  textColor: ResQNetColors.emergencyRed,
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(r.senderName, style: Theme.of(ctx).textTheme.titleLarge),
                ),
              ],
            ),
            const SizedBox(height: 10),
            if (r.description.isNotEmpty)
              Text(r.description, style: Theme.of(ctx).textTheme.bodyLarge),
            const SizedBox(height: 10),
            Text(
              'Affected: ${r.peopleCount} • Injured: ${r.injuredCount}\n'
              'Mesh: ${r.localStatus} • Ack: ${r.ackStatus} • Cloud: ${r.cloudStatus}\n'
              'Reached devices: ${r.reachedDevices.length} (TTL ${r.ttl})',
              style: Theme.of(ctx).textTheme.bodySmall,
            ),
            const SizedBox(height: 14),
            Row(
              children: [
                Expanded(
                  child: SpinnerToCheckButton(
                    label: 'Acknowledge & Silence',
                    successLabel: 'Acknowledged',
                    icon: Icons.check_rounded,
                    onPressed: () async {
                      await _bridge.markSosReadAndSilence(r.id);
                      await _bridge.acknowledgeSos(r.id, 'Acknowledged & alert silenced');
                      return true;
                    },
                  ),
                ),
                const SizedBox(width: 8),
                OutlinedButton(
                  onPressed: () {
                    Navigator.pop(ctx);
                    _focusedSosId = r.id;
                    _selectTab(4);
                  },
                  child: const Text('Full Triage'),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  void _checkDeepLink(NativeSnapshot snap) {
    if (_handlingDeepLink) return;
    if (snap.deepLinkTab == null && (snap.deepLinkSosId == null || snap.deepLinkSosId!.isEmpty)) {
      return;
    }
    _handlingDeepLink = true;
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      if (!mounted) return;
      final targetTab = (snap.deepLinkTab ?? 4).clamp(0, 4);
      if (snap.deepLinkSosId != null && snap.deepLinkSosId!.isNotEmpty) {
        _focusedSosId = snap.deepLinkSosId;
      }
      _selectTab(targetTab, animate: false);
      await _bridge.consumeDeepLink();
      _handlingDeepLink = false;
    });
  }

  Widget _buildDrawer(BuildContext context, NativeSnapshot snap) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    final textPrimary = dark ? ResQNetColors.darkTextPrimary : ResQNetColors.lightTextPrimary;
    final textSecondary = dark ? ResQNetColors.darkTextSecondary : ResQNetColors.lightTextSecondary;
    final hasAvatar = snap.profilePhotoPath.isNotEmpty && File(snap.profilePhotoPath).existsSync();

    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 20, 14, 24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                hasAvatar
                    ? CircleAvatar(radius: 24, backgroundImage: FileImage(File(snap.profilePhotoPath)))
                    : InitialsAvatar(name: snap.displayName, size: 48),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(snap.displayName,
                          style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis),
                      Text(snap.role,
                          style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary)),
                    ],
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: Text(
                    'ID: ${snap.deviceId}',
                    style: const TextStyle(fontFamily: 'monospace', fontSize: 11),
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
                CopyFeedbackButton(value: snap.deviceId, label: 'Copy ID', iconOnly: true),
              ],
            ),
            const Divider(height: 24),
            _DrawerItem(Icons.home_rounded, 'Home Overview', () => _selectTab(0)),
            _DrawerItem(Icons.radar_rounded, 'Nearby & Community', () => _selectTab(1)),
            _DrawerItem(Icons.chat_bubble_rounded, 'Encrypted Messages', () => _selectTab(2)),
            _DrawerItem(Icons.map_rounded, 'Offline Disaster Map', () => _selectTab(3)),
            _DrawerItem(Icons.person_rounded, 'Profile & Triage', () => _selectTab(4)),
            _DrawerItem(Icons.auto_awesome_rounded, 'Gemini AI Guide', () => _openAiScreen(context, snap)),
            const Divider(height: 24),
            Row(
              children: [
                Icon(Icons.dark_mode_outlined, size: 20, color: textSecondary),
                const SizedBox(width: 12),
                Expanded(child: Text('Dark Mode', style: TextStyle(color: textPrimary, fontWeight: FontWeight.w500))),
                BouncySwitch(
                  value: snap.darkThemeEnabled,
                  onChanged: _bridge.setDarkTheme,
                  activeColor: Theme.of(context).colorScheme.primary,
                ),
              ],
            ),
            const Spacer(),
            ListTile(
              dense: true,
              contentPadding: EdgeInsets.zero,
              leading: Icon(Icons.build_circle_outlined, color: textSecondary),
              title: Text('Hardware Diagnostics', style: TextStyle(color: textSecondary, fontSize: 13)),
              onTap: () {
                setState(() => _drawerOpen = false);
                _bridge.switchToComposeUi();
              },
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return ValueListenableBuilder<NativeSnapshot>(
      valueListenable: _bridge.state,
      builder: (context, snap, _) {
        _checkDeepLink(snap);
        final lang = snap.preferredLanguage;
        final isDark = snap.darkThemeEnabled;

        return MaterialApp(
          debugShowCheckedModeBanner: false,
          title: 'ResQNet',
          theme: isDark ? ResQNetThemeData.dark() : ResQNetThemeData.light(),
          home: Builder(
            builder: (innerCtx) {
              if (!snap.onboardingCompleted) {
                return OnboardingFlowScreen(
                  snapshot: snap,
                  bridge: _bridge,
                  onCompleted: () {
                    final cur = _bridge.state.value;
                    _bridge.state.value = NativeSnapshot(
                      deviceId: cur.deviceId,
                      displayName: cur.displayName,
                      role: cur.role,
                      onboardingCompleted: true,
                      isSignedIn: cur.isSignedIn,
                      isGuestMode: !cur.isSignedIn,
                      rememberSession: cur.rememberSession,
                      authMode: cur.isSignedIn ? 'COGNITO' : 'GUEST',
                      cognitoEmail: cur.cognitoEmail,
                      cognitoConfigured: cur.cognitoConfigured,
                      profilePhotoPath: cur.profilePhotoPath,
                      authStatusMessage: cur.authStatusMessage,
                      lastSyncSummary: cur.lastSyncSummary,
                      isSyncingNow: cur.isSyncingNow,
                      lastPresenceRefreshMs: cur.lastPresenceRefreshMs,
                      currentLat: cur.currentLat,
                      currentLng: cur.currentLng,
                      currentLocAcc: cur.currentLocAcc,
                      currentLocAtMs: cur.currentLocAtMs,
                      disasterModeEnabled: cur.disasterModeEnabled,
                      darkThemeEnabled: cur.darkThemeEnabled,
                      autoForwardEnabled: cur.autoForwardEnabled,
                      autoCloudSyncEnabled: cur.autoCloudSyncEnabled,
                      notificationsEnabled: cur.notificationsEnabled,
                      preferredLanguage: cur.preferredLanguage,
                      cloudApiUrl: cur.cloudApiUrl,
                      springBootApiUrl: cur.springBootApiUrl,
                      ownKeyFingerprint: cur.ownKeyFingerprint,
                      isOnline: cur.isOnline,
                      isWifiEnabled: cur.isWifiEnabled,
                      isBluetoothEnabled: cur.isBluetoothEnabled,
                      isLocationServiceEnabled: cur.isLocationServiceEnabled,
                      hasP2pPermissions: cur.hasP2pPermissions,
                      hasBlePermissions: cur.hasBlePermissions,
                      hasLocationPermission: cur.hasLocationPermission,
                      hasNotificationPermission: cur.hasNotificationPermission,
                      hasCameraPermission: cur.hasCameraPermission,
                      hasMicPermission: cur.hasMicPermission,
                      isBatteryOptimizationIgnored: cur.isBatteryOptimizationIgnored,
                      isBleScanning: cur.isBleScanning,
                      isBleAdvertising: cur.isBleAdvertising,
                      isDiscovering: cur.isDiscovering,
                      discoveryStatus: cur.discoveryStatus,
                      thisDeviceName: cur.thisDeviceName,
                      lastTransportError: cur.lastTransportError,
                      isGroupFormed: cur.isGroupFormed,
                      tcpPeersCount: cur.tcpPeersCount,
                      blePeersCount: cur.blePeersCount,
                      bleEmergencyCount: cur.bleEmergencyCount,
                      packetsSent: cur.packetsSent,
                      packetsReceived: cur.packetsReceived,
                      packetsForwarded: cur.packetsForwarded,
                      reports: cur.reports,
                      bleBeacons: cur.bleBeacons,
                      blePeers: cur.blePeers,
                      wifiPeers: cur.wifiPeers,
                      tcpConnectedPeers: cur.tcpConnectedPeers,
                      chatMessages: cur.chatMessages,
                      groups: cur.groups,
                      safeCheckIns: cur.safeCheckIns,
                      mediaTransfers: cur.mediaTransfers,
                      heartbeats: cur.heartbeats,
                      emergencyCard: cur.emergencyCard,
                      locationHistory: cur.locationHistory,
                      peerPins: cur.peerPins,
                    );
                    _selectTab(0, animate: false);
                  },
                );
              }

              final pages = [
                HomeScreen(
                  snapshot: snap,
                  bridge: _bridge,
                  onNavigateTab: _selectTab,
                  onOpenAiAssistant: () => _openAiScreen(innerCtx, snap),
                  onOpenDrawer: () => setState(() => _drawerOpen = true),
                  onOpenReportDetails: (sosId) => _openReportDetailSheet(innerCtx, snap, sosId),
                ),
                NearbyScreen(
                  snapshot: snap,
                  bridge: _bridge,
                  onOpenChatPeer: (peerId, displayName) {
                    setState(() {
                      _selectedChatPeerId = peerId;
                      _selectedChatPeerName = displayName;
                    });
                    _selectTab(2);
                  },
                ),
                ChatHubScreen(
                  snapshot: snap,
                  bridge: _bridge,
                  initialPeerId: _selectedChatPeerId,
                  initialPeerName: _selectedChatPeerName,
                ),
                DisasterMapScreen(snapshot: snap, bridge: _bridge),
                ProfileScreen(
                  snapshot: snap,
                  bridge: _bridge,
                  onOpenAiAssistant: () => _openAiScreen(innerCtx, snap),
                  focusedSosId: _focusedSosId,
                ),
              ];

              final navDestinations = [
                PillNavDestination(
                  icon: Icons.home_outlined,
                  selectedIcon: Icons.home_rounded,
                  label: AppL10n.t(lang, 'tab_home'),
                ),
                PillNavDestination(
                  icon: Icons.radar_outlined,
                  selectedIcon: Icons.radar_rounded,
                  label: AppL10n.t(lang, 'tab_nearby'),
                ),
                PillNavDestination(
                  icon: Icons.chat_bubble_outline_rounded,
                  selectedIcon: Icons.chat_bubble_rounded,
                  label: AppL10n.t(lang, 'tab_chat'),
                ),
                PillNavDestination(
                  icon: Icons.map_outlined,
                  selectedIcon: Icons.map_rounded,
                  label: AppL10n.t(lang, 'tab_map'),
                ),
                PillNavDestination(
                  icon: Icons.person_outline_rounded,
                  selectedIcon: Icons.person_rounded,
                  label: AppL10n.t(lang, 'tab_profile'),
                ),
              ];

              final canPop = !_drawerOpen && !_fabOpen && _tabIndex == 0;

              return PopScope(
                canPop: canPop,
                onPopInvokedWithResult: (didPop, _) {
                  if (didPop) return;
                  if (_drawerOpen) {
                    setState(() => _drawerOpen = false);
                  } else if (_fabOpen) {
                    setState(() => _fabOpen = false);
                  } else if (_tabIndex != 0) {
                    _selectTab(0);
                  }
                },
                child: PushOverDrawerHost(
                  isOpen: _drawerOpen,
                  onClose: () => setState(() => _drawerOpen = false),
                  drawer: _buildDrawer(innerCtx, snap),
                  child: Scaffold(
                    extendBody: true,
                    body: Stack(
                      children: [
                        PageView(
                          controller: _pageCtrl,
                          physics: _tabIndex == 3
                              ? const NeverScrollableScrollPhysics()
                              : const BouncingScrollPhysics(),
                          onPageChanged: (i) {
                            setState(() {
                              _tabIndex = i;
                              _fabOpen = false;
                            });
                          },
                          children: pages,
                        ),
                        if (_tabIndex == 0)
                          Positioned.fill(
                            child: ExpandableActionMenu(
                              open: _fabOpen,
                              onToggle: () => setState(() => _fabOpen = !_fabOpen),
                              items: [
                                ExpandableActionItem(
                                  icon: Icons.emergency_share_rounded,
                                  label: 'SOS Emergency',
                                  color: ResQNetColors.emergencyRed,
                                  onTap: () => HomeScreen.showSosComposer(innerCtx, _bridge, lang),
                                ),
                                ExpandableActionItem(
                                  icon: Icons.wifi_tethering_rounded,
                                  label: 'Wi-Fi Direct Alert',
                                  color: ResQNetColors.directAmber,
                                  onTap: () => HomeScreen.showWifiDirectEmergency(innerCtx, snap, _bridge),
                                ),
                                ExpandableActionItem(
                                  icon: Icons.verified_user_rounded,
                                  label: 'I Am Safe',
                                  color: ResQNetColors.safeGreen,
                                  onTap: () {
                                    _bridge.sendSafeCheckIn(AppL10n.t(lang, 'tpl_safe'));
                                    ScaffoldMessenger.of(innerCtx).showSnackBar(
                                      const SnackBar(content: Text('I AM SAFE broadcast over community mesh.')),
                                    );
                                  },
                                ),
                                ExpandableActionItem(
                                  icon: Icons.auto_awesome_rounded,
                                  label: 'Gemini AI Guide',
                                  color: ResQNetColors.cobalt,
                                  onTap: () => _openAiScreen(innerCtx, snap),
                                ),
                              ],
                            ),
                          ),
                        Align(
                          alignment: Alignment.bottomCenter,
                          child: FloatingPillNavBar(
                            selectedIndex: _tabIndex,
                            onDestinationSelected: _selectTab,
                            destinations: navDestinations,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            },
          ),
        );
      },
    );
  }
}

class _DrawerItem extends StatelessWidget {
  final IconData icon;
  final String label;
  final VoidCallback onTap;

  const _DrawerItem(this.icon, this.label, this.onTap);

  @override
  Widget build(BuildContext context) {
    return ListTile(
      dense: true,
      contentPadding: EdgeInsets.zero,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
      leading: Icon(icon, size: 20, color: Theme.of(context).colorScheme.primary),
      title: Text(label, style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w600)),
      onTap: onTap,
    );
  }
}
