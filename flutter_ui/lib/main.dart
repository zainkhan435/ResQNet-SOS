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
import 'widgets/motion.dart';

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
  String? _selectedChatPeerId;
  String? _selectedChatPeerName;
  String? _focusedSosId;
  bool _handlingDeepLink = false;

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

  void _openAiSheet(BuildContext context, NativeSnapshot snap) {
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      useSafeArea: true,
      backgroundColor: Colors.transparent,
      builder: (_) => AiAssistantSheet(snapshot: snap, bridge: _bridge),
    );
  }

  void _openReportDetailSheet(BuildContext context, NativeSnapshot snap, String sosId) {
    final match = snap.reports.where((r) => r.id == sosId).toList();
    if (match.isEmpty) {
      setState(() {
        _focusedSosId = sosId;
        _tabIndex = 4;
      });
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
                  child: FilledButton(
                    onPressed: () {
                      _bridge.acknowledgeSos(r.id, 'Acknowledged & alert silenced');
                      Navigator.pop(ctx);
                    },
                    child: const Text('Acknowledge & Silence'),
                  ),
                ),
                const SizedBox(width: 8),
                OutlinedButton(
                  onPressed: () {
                    Navigator.pop(ctx);
                    setState(() {
                      _focusedSosId = r.id;
                      _tabIndex = 4;
                    });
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
      setState(() {
        _tabIndex = targetTab;
        if (snap.deepLinkSosId != null && snap.deepLinkSosId!.isNotEmpty) {
          _focusedSosId = snap.deepLinkSosId;
        }
      });
      await _bridge.consumeDeepLink();
      _handlingDeepLink = false;
    });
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
                  onCompleted: () => setState(() => _tabIndex = 0),
                );
              }

              final pages = [
                HomeScreen(
                  snapshot: snap,
                  bridge: _bridge,
                  onNavigateTab: (idx) => setState(() => _tabIndex = idx),
                  onOpenAiAssistant: () => _openAiSheet(innerCtx, snap),
                  onOpenReportDetails: (sosId) => _openReportDetailSheet(innerCtx, snap, sosId),
                ),
                NearbyScreen(
                  snapshot: snap,
                  bridge: _bridge,
                  onOpenChatPeer: (peerId, displayName) => setState(() {
                    _selectedChatPeerId = peerId;
                    _selectedChatPeerName = displayName;
                    _tabIndex = 2;
                  }),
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
                  onOpenAiAssistant: () => _openAiSheet(innerCtx, snap),
                  focusedSosId: _focusedSosId,
                ),
              ];

              return Scaffold(
                body: SafeArea(
                  child: IndexedStack(
                    index: _tabIndex,
                    children: pages,
                  ),
                ),
                bottomNavigationBar: NavigationBar(
                  selectedIndex: _tabIndex,
                  onDestinationSelected: (i) => setState(() => _tabIndex = i),
                  destinations: [
                    NavigationDestination(
                      icon: const Icon(Icons.home_outlined),
                      selectedIcon: const Icon(Icons.home_rounded),
                      label: AppL10n.t(lang, 'tab_home'),
                    ),
                    NavigationDestination(
                      icon: const Icon(Icons.radar_outlined),
                      selectedIcon: const Icon(Icons.radar_rounded),
                      label: AppL10n.t(lang, 'tab_nearby'),
                    ),
                    NavigationDestination(
                      icon: const Icon(Icons.chat_bubble_outline_rounded),
                      selectedIcon: const Icon(Icons.chat_bubble_rounded),
                      label: AppL10n.t(lang, 'tab_chat'),
                    ),
                    NavigationDestination(
                      icon: const Icon(Icons.map_outlined),
                      selectedIcon: const Icon(Icons.map_rounded),
                      label: AppL10n.t(lang, 'tab_map'),
                    ),
                    NavigationDestination(
                      icon: const Icon(Icons.person_outline_rounded),
                      selectedIcon: const Icon(Icons.person_rounded),
                      label: AppL10n.t(lang, 'tab_profile'),
                    ),
                  ],
                ),
              );
            },
          ),
        );
      },
    );
  }
}
