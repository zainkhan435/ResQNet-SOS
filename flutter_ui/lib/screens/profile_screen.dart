import 'dart:io';
import 'package:flutter/material.dart';
import '../l10n.dart';
import '../native_bridge.dart';
import '../theme/resqnet_theme.dart';
import '../widgets/interactions.dart';
import '../widgets/motion.dart';
import '../widgets/navigation_chrome.dart';
import 'onboarding_screen.dart';

class ProfileScreen extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;
  final VoidCallback onOpenAiAssistant;
  final String? focusedSosId;

  const ProfileScreen({
    super.key,
    required this.snapshot,
    required this.bridge,
    required this.onOpenAiAssistant,
    this.focusedSosId,
  });

  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {
  final _nameCtrl = TextEditingController();
  final _bloodCtrl = TextEditingController();
  final _medCtrl = TextEditingController();
  final _contactCtrl = TextEditingController();
  final _springUrlCtrl = TextEditingController();

  bool _nameHydrated = false;
  bool _cardHydrated = false;
  bool _cardConsent = false;
  bool _springHydrated = false;
  String _historyFilter = 'ALL'; // ALL, ACTIVE, RESOLVED

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _hydrateFields();
  }

  @override
  void didUpdateWidget(covariant ProfileScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    _hydrateFields();
  }

  @override
  void dispose() {
    _nameCtrl.dispose();
    _bloodCtrl.dispose();
    _medCtrl.dispose();
    _contactCtrl.dispose();
    _springUrlCtrl.dispose();
    super.dispose();
  }

  void _hydrateFields() {
    final s = widget.snapshot;
    if (!_nameHydrated && s.displayName.isNotEmpty) {
      _nameCtrl.text = s.displayName;
      _nameHydrated = true;
    }
    final card = s.emergencyCard;
    if (card != null && !_cardHydrated) {
      _bloodCtrl.text = card.bloodGroup;
      _medCtrl.text = card.medicalConditions;
      _contactCtrl.text = card.emergencyContact;
      _cardConsent = card.shareConsent;
      _cardHydrated = true;
    }
    if (!_springHydrated && s.springBootApiUrl.isNotEmpty) {
      _springUrlCtrl.text = s.springBootApiUrl;
      _springHydrated = true;
    }
  }

  Future<void> _pickAvatar({required bool fromCamera}) async {
    final res = fromCamera ? await widget.bridge.capturePhoto() : await widget.bridge.pickPhoto();
    if (!mounted) return;
    if (res['ok'] == true && res['path'] != null) {
      await widget.bridge.saveProfilePhoto(res['path'].toString());
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Profile photo updated.')),
      );
    } else if (res['error'] != null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Photo unavailable: ${res['error']}')),
      );
    }
  }

  void _saveProfileSettings({
    String? displayName,
    String? role,
    bool? autoForward,
    bool? autoCloudSync,
    bool? bleEnabled,
    bool? notificationsEnabled,
  }) {
    final s = widget.snapshot;
    widget.bridge.updateProfileQuick(
      displayName: (displayName ?? _nameCtrl.text).trim().isEmpty
          ? s.displayName
          : (displayName ?? _nameCtrl.text).trim(),
      role: role ?? s.role,
      autoForward: autoForward ?? s.autoForwardEnabled,
      ttl: 4,
      autoCloudSync: autoCloudSync ?? s.autoCloudSyncEnabled,
      bleEnabled: bleEnabled ?? true,
      notificationsEnabled: notificationsEnabled ?? s.notificationsEnabled,
    );
  }

  @override
  Widget build(BuildContext context) {
    final snap = widget.snapshot;
    final dark = Theme.of(context).brightness == Brightness.dark;
    final textPrimary = dark ? ResQNetColors.darkTextPrimary : ResQNetColors.lightTextPrimary;
    final textSecondary = dark ? ResQNetColors.darkTextSecondary : ResQNetColors.lightTextSecondary;
    final lang = snap.preferredLanguage;

    final filteredReports = snap.reports.where((r) {
      if (_historyFilter == 'ACTIVE') return r.ackStatus != 'RESOLVED';
      if (_historyFilter == 'RESOLVED') return r.ackStatus == 'RESOLVED';
      return true;
    }).toList();

    final hasAvatarFile = snap.profilePhotoPath.isNotEmpty && File(snap.profilePhotoPath).existsSync();

    return CustomScrollView(
      slivers: [
        ResQNetSliverHeader(
          title: 'Profile & Triage',
          subtitle: 'Identity, incident resolution, security keys, and diagnostics',
          expandedHeight: 102,
        ),
        SliverPadding(
          padding: const EdgeInsets.fromLTRB(
            ResQNetSpacing.base,
            ResQNetSpacing.sm,
            ResQNetSpacing.base,
            124,
          ),
          sliver: SliverList(
            delegate: SliverChildListDelegate([

        // Profile Identity Card
        PremiumSurfaceCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  GestureDetector(
                    onTap: () => _pickAvatar(fromCamera: false),
                    child: hasAvatarFile
                        ? CircleAvatar(
                            radius: 30,
                            backgroundImage: FileImage(File(snap.profilePhotoPath)),
                          )
                        : InitialsAvatar(name: snap.displayName, size: 60),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(snap.displayName,
                            style: Theme.of(context).textTheme.titleLarge?.copyWith(color: textPrimary)),
                        const SizedBox(height: 2),
                        Text('Device ID: ${snap.deviceId}',
                            style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary)),
                        const SizedBox(height: 6),
                        Wrap(
                          spacing: 6,
                          children: [
                            StatusPill(
                              label: snap.role,
                              backgroundColor: ResQNetColors.cobalt.withValues(alpha: 0.12),
                              textColor: ResQNetColors.cobalt,
                            ),
                            StatusPill(
                              label: snap.isSignedIn ? 'Cognito Verified' : 'Guest Mode (Offline)',
                              backgroundColor:
                                  snap.isSignedIn ? ResQNetColors.safeGreenSoft : ResQNetColors.directAmberSoft,
                              textColor:
                                  snap.isSignedIn ? ResQNetColors.safeGreen : ResQNetColors.directAmber,
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  OutlinedButton.icon(
                    onPressed: () => _pickAvatar(fromCamera: true),
                    icon: const Icon(Icons.photo_camera_outlined, size: 17),
                    label: const Text('Camera Photo'),
                  ),
                  OutlinedButton.icon(
                    onPressed: () => _pickAvatar(fromCamera: false),
                    icon: const Icon(Icons.photo_library_outlined, size: 17),
                    label: const Text('Gallery'),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _nameCtrl,
                      decoration: const InputDecoration(labelText: 'Display Name'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  FilledButton.tonal(
                    onPressed: () {
                      _saveProfileSettings(displayName: _nameCtrl.text);
                      ScaffoldMessenger.of(context).showSnackBar(
                        const SnackBar(content: Text('Display name updated.')),
                      );
                    },
                    child: const Text('Save'),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              SegmentedButton<String>(
                segments: const [
                  ButtonSegment(value: 'CITIZEN', label: Text('Citizen'), icon: Icon(Icons.person_outline_rounded)),
                  ButtonSegment(value: 'RESPONDER', label: Text('Responder'), icon: Icon(Icons.medical_services_outlined)),
                ],
                selected: {snap.role},
                onSelectionChanged: (s) => widget.bridge.setRole(s.first),
              ),
            ],
          ),
        ),
        const SizedBox(height: ResQNetSpacing.md),

        // Account & Guest Upgrade Card (opens Midnight Navy Welcome/Auth flow preserving local data)
        PremiumSurfaceCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Icon(
                    snap.isSignedIn ? Icons.verified_user_outlined : Icons.cloud_outlined,
                    size: 20,
                    color: snap.isSignedIn ? ResQNetColors.safeGreen : ResQNetColors.electricBlue,
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      snap.isSignedIn ? 'ResQNet Cloud Account' : 'Guest Access (Local First)',
                      style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              Text(
                snap.isSignedIn
                    ? 'Signed in as ${snap.cognitoEmail}. Offline SOS, discovery, and local Room data stay available anytime.'
                    : 'Using Guest Mode (${snap.deviceId}). All offline SOS, nearby discovery, and encrypted chat features work without login. Sign in or upgrade when online to sync with AWS.',
                style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
              ),
              if (snap.authStatusMessage != null && snap.authStatusMessage!.isNotEmpty) ...[
                const SizedBox(height: 6),
                Text(
                  snap.authStatusMessage!,
                  style: Theme.of(context).textTheme.bodySmall?.copyWith(color: ResQNetColors.electricBlue),
                ),
              ],
              const SizedBox(height: 12),
              if (snap.isSignedIn)
                OutlinedButton.icon(
                  onPressed: widget.bridge.signOutCognito,
                  icon: const Icon(Icons.logout_rounded, size: 17, color: ResQNetColors.emergencyRed),
                  label: const Text('Sign Out to Guest Mode',
                      style: TextStyle(color: ResQNetColors.emergencyRed)),
                )
              else
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    FilledButton.icon(
                      style: FilledButton.styleFrom(backgroundColor: ResQNetColors.electricBlue),
                      onPressed: () => pushExpandedScreen(
                        context,
                        builder: (ctx) => ValueListenableBuilder<NativeSnapshot>(
                          valueListenable: widget.bridge.state,
                          builder: (_, liveSnap, _) => OnboardingFlowScreen(
                            snapshot: liveSnap,
                            bridge: widget.bridge,
                            initialMode: AuthEntryMode.login,
                            onCompleted: () => Navigator.of(ctx).maybePop(),
                            onClose: () => Navigator.of(ctx).maybePop(),
                          ),
                        ),
                      ),
                      icon: const Icon(Icons.login_rounded, size: 17),
                      label: const Text('Log In'),
                    ),
                    OutlinedButton.icon(
                      onPressed: () => pushExpandedScreen(
                        context,
                        builder: (ctx) => ValueListenableBuilder<NativeSnapshot>(
                          valueListenable: widget.bridge.state,
                          builder: (_, liveSnap, _) => OnboardingFlowScreen(
                            snapshot: liveSnap,
                            bridge: widget.bridge,
                            initialMode: AuthEntryMode.createAccount,
                            onCompleted: () => Navigator.of(ctx).maybePop(),
                            onClose: () => Navigator.of(ctx).maybePop(),
                          ),
                        ),
                      ),
                      icon: const Icon(Icons.person_add_alt_1_rounded, size: 17),
                      label: const Text('Upgrade Guest to Account'),
                    ),
                  ],
                ),
            ],
          ),
        ),
        const SizedBox(height: ResQNetSpacing.md),

        // Gemini AI Assistant Shortcut
        ScaleTap(
          onTap: widget.onOpenAiAssistant,
          child: PremiumSurfaceCard(
            backgroundColor: dark ? ResQNetColors.darkSubtle : ResQNetColors.cobalt.withValues(alpha: 0.06),
            borderColor: ResQNetColors.cobalt.withValues(alpha: 0.28),
            child: Row(
              children: [
                Container(
                  width: 44,
                  height: 44,
                  decoration: BoxDecoration(
                    color: ResQNetColors.cobalt,
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: const Icon(Icons.auto_awesome_rounded, color: Colors.white),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text('Emergency AI Guide',
                          style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
                      Text(
                        'Gemini online triage & verified offline first-aid guidance',
                        style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                      ),
                    ],
                  ),
                ),
                const Icon(Icons.arrow_forward_ios_rounded, size: 15, color: ResQNetColors.cobalt),
              ],
            ),
          ),
        ),
        const SizedBox(height: ResQNetSpacing.lg),

        // Incident Triage & History
        SectionHeader(
          title: 'Incident Triage & History (${snap.reports.length})',
          trailing: _historyFilter == 'ALL' ? null : 'Show All',
          onTrailingTap: () => setState(() => _historyFilter = 'ALL'),
        ),
        const SizedBox(height: 8),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: ['ALL', 'ACTIVE', 'RESOLVED']
                .map((f) => Padding(
                      padding: const EdgeInsets.only(right: 8),
                      child: ChoiceChip(
                        label: Text(f == 'ALL' ? 'All' : (f == 'ACTIVE' ? 'Active' : 'Resolved')),
                        selected: _historyFilter == f,
                        onSelected: (_) => setState(() => _historyFilter = f),
                      ),
                    ))
                .toList(),
          ),
        ),
        const SizedBox(height: 8),
        if (filteredReports.isEmpty)
          const EmptyStateView(
            icon: Icons.assignment_turned_in_outlined,
            title: 'No SOS reports in this filter',
            subtitle: 'Emergency alerts created or received over BLE/Wi-Fi Direct appear here and stay persisted in Room DB.',
          )
        else
          ...filteredReports.map((r) {
            final isFocused = widget.focusedSosId != null && widget.focusedSosId == r.id;
            return Padding(
              padding: const EdgeInsets.only(bottom: ResQNetSpacing.sm),
              child: PremiumSurfaceCard(
                borderColor: isFocused ? ResQNetColors.emergencyRed : null,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        StatusPill(
                          label: 'P${r.priority} ${r.category}',
                          backgroundColor: r.ackStatus == 'RESOLVED'
                              ? ResQNetColors.safeGreenSoft
                              : ResQNetColors.emergencyRedSoft,
                          textColor: r.ackStatus == 'RESOLVED'
                              ? ResQNetColors.safeGreen
                              : ResQNetColors.emergencyRed,
                        ),
                        const SizedBox(width: 6),
                        Expanded(
                          child: Text(
                            r.isMine ? 'Sent by You' : r.senderName,
                            style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary),
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                        Text(
                          'TTL ${r.ttl}',
                          style: Theme.of(context).textTheme.labelSmall?.copyWith(color: textSecondary),
                        ),
                      ],
                    ),
                    if (r.description.isNotEmpty) ...[
                      const SizedBox(height: 6),
                      Text(r.description,
                          style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: textPrimary)),
                    ],
                    const SizedBox(height: 6),
                    Text(
                      '${r.peopleCount} affected • ${r.injuredCount} injured • Reached ${r.reachedDevices.length} peer(s)',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                    ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        StatusPill(
                          label: 'Mesh: ${r.localStatus}',
                          backgroundColor: ResQNetColors.cobalt.withValues(alpha: 0.1),
                          textColor: ResQNetColors.cobalt,
                        ),
                        StatusPill(
                          label: 'Ack: ${r.ackStatus}',
                          backgroundColor: r.ackStatus == 'RESOLVED' || r.ackStatus == 'RESPONDER_ACK'
                              ? ResQNetColors.safeGreenSoft
                              : ResQNetColors.directAmberSoft,
                          textColor: r.ackStatus == 'RESOLVED' || r.ackStatus == 'RESPONDER_ACK'
                              ? ResQNetColors.safeGreen
                              : ResQNetColors.directAmber,
                        ),
                        StatusPill(
                          label: 'AWS: ${r.cloudStatus}',
                          backgroundColor: r.cloudStatus == 'SYNCED'
                              ? ResQNetColors.safeGreenSoft
                              : ResQNetColors.directAmberSoft,
                          textColor: r.cloudStatus == 'SYNCED'
                              ? ResQNetColors.safeGreen
                              : ResQNetColors.directAmber,
                        ),
                      ],
                    ),
                    const SizedBox(height: 10),
                    Wrap(
                      spacing: 8,
                      runSpacing: 6,
                      children: [
                        OutlinedButton(
                          onPressed: () => widget.bridge.markSosReadAndSilence(r.id),
                          child: const Text('Silence'),
                        ),
                        FilledButton.tonal(
                          onPressed: () => widget.bridge.claimSos(r.id, 'EN_ROUTE'),
                          child: const Text('Claim Rescue'),
                        ),
                        FilledButton.tonal(
                          onPressed: () => widget.bridge.acknowledgeSos(r.id, 'Acknowledged'),
                          child: const Text('Acknowledge'),
                        ),
                        FilledButton(
                          onPressed: () => widget.bridge.resolveSos(r.id, 'Resolved'),
                          child: const Text('Resolve'),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            );
          }),
        const SizedBox(height: ResQNetSpacing.lg),

        // Offline E2E Security & TOFU Peer Keys
        PremiumSurfaceCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  const Icon(Icons.verified_user_rounded, color: ResQNetColors.safeGreen, size: 20),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text('Offline E2E Security & TOFU Peer Keys',
                        style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
                  ),
                  Text(snap.ownKeyFingerprint,
                      style: const TextStyle(fontFamily: 'monospace', fontSize: 11, fontWeight: FontWeight.w600)),
                ],
              ),
              const SizedBox(height: 6),
              Text(
                'ECDH P-256 + ECDSA identity with AES-256-GCM encryption. Verify 12-digit Safety Numbers in person.',
                style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
              ),
              if (snap.peerPins.isEmpty)
                Padding(
                  padding: const EdgeInsets.only(top: 8),
                  child: Text(
                    'No pinned peer keys yet — exchange happens automatically on Wi-Fi Direct HELLO.',
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary, fontStyle: FontStyle.italic),
                  ),
                )
              else
                ...snap.peerPins.map(
                  (p) => ListTile(
                    dense: true,
                    contentPadding: EdgeInsets.zero,
                    title: Text(p.deviceId, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13)),
                    subtitle: Text('Safety # ${p.safetyNumber} • Key ${p.keyTag}',
                        style: const TextStyle(fontFamily: 'monospace', fontSize: 12)),
                    trailing: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        CopyFeedbackButton(
                          value: p.safetyNumber,
                          label: 'Copy Safety Number',
                          iconOnly: true,
                          snackbarMessage: 'Copied Safety # ${p.safetyNumber}',
                        ),
                        IconButton(
                          tooltip: 'Clear Peer Pin',
                          icon: const Icon(Icons.delete_outline_rounded, size: 18, color: ResQNetColors.emergencyRed),
                          onPressed: () => widget.bridge.clearPeerPin(p.deviceId),
                        ),
                      ],
                    ),
                  ),
                ),
            ],
          ),
        ),
        const SizedBox(height: ResQNetSpacing.md),

        // Optional Emergency Information Card
        PremiumSurfaceCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Optional Emergency Information Card',
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
              const SizedBox(height: 10),
              TextField(controller: _bloodCtrl, decoration: const InputDecoration(labelText: 'Blood Group')),
              const SizedBox(height: 8),
              TextField(controller: _medCtrl, decoration: const InputDecoration(labelText: 'Medical Notes / Allergies')),
              const SizedBox(height: 8),
              TextField(controller: _contactCtrl, decoration: const InputDecoration(labelText: 'Emergency Contact')),
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 8),
                child: Row(
                  children: [
                    const Expanded(
                      child: Text(
                        'Consent to share with responders (never sent in BLE beacons)',
                        style: TextStyle(fontSize: 13.5),
                      ),
                    ),
                    const SizedBox(width: 8),
                    BouncySwitch(
                      value: _cardConsent,
                      onChanged: (v) => setState(() => _cardConsent = v),
                    ),
                  ],
                ),
              ),
              SizedBox(
                width: 196,
                child: SpinnerToCheckButton(
                  label: 'Save Emergency Card',
                  successLabel: 'Saved Locally',
                  tonal: true,
                  compact: true,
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
                      ScaffoldMessenger.of(context).showSnackBar(
                        const SnackBar(content: Text('Emergency Card saved locally.')),
                      );
                    }
                    return true;
                  },
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: ResQNetSpacing.md),

        // Settings & Diagnostics
        PremiumSurfaceCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Settings & Diagnostics',
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
              const SizedBox(height: 4),
              _BouncySettingRow(
                title: 'Dark Theme',
                value: snap.darkThemeEnabled,
                onChanged: widget.bridge.setDarkTheme,
                activeColor: Theme.of(context).colorScheme.primary,
              ),
              _BouncySettingRow(
                title: 'Multi-Hop Relay Forwarding',
                subtitle: 'TTL 4 (max 6), 24h expiry, deduplicated',
                value: snap.autoForwardEnabled,
                onChanged: (v) => _saveProfileSettings(autoForward: v),
              ),
              _BouncySettingRow(
                title: 'Automatic AWS Cloud Sync',
                value: snap.autoCloudSyncEnabled,
                onChanged: (v) => _saveProfileSettings(autoCloudSync: v),
              ),
              _BouncySettingRow(
                title: 'Emergency Sound & Notifications',
                value: snap.notificationsEnabled,
                onChanged: (v) => _saveProfileSettings(notificationsEnabled: v),
              ),
              ListTile(
                contentPadding: EdgeInsets.zero,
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
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _springUrlCtrl,
                      decoration: const InputDecoration(
                        labelText: 'Spring Boot Backend URL',
                        hintText: 'https://your-backend.example/v1',
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  SizedBox(
                    width: 82,
                    child: SpinnerToCheckButton(
                      label: 'Save',
                      successLabel: 'Saved',
                      tonal: true,
                      compact: true,
                      onPressed: () async {
                        await widget.bridge.setSpringBootApiUrl(_springUrlCtrl.text.trim());
                        if (context.mounted) {
                          ScaffoldMessenger.of(context).showSnackBar(
                            const SnackBar(content: Text('Backend URL saved (API keys remain server-side only).')),
                          );
                        }
                        return true;
                      },
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              ListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Cloud Sync Status'),
                subtitle: Text(snap.isSyncingNow ? 'Synchronizing with cloud...' : snap.lastSyncSummary),
                trailing: SizedBox(
                  width: 104,
                  child: SpinnerToCheckButton(
                    label: 'Sync Now',
                    successLabel: 'Queued',
                    tonal: true,
                    compact: true,
                    disabledReason: 'Cloud synchronization is already running.',
                    onPressed: snap.isSyncingNow
                        ? null
                        : () async {
                            await widget.bridge.syncCloudNow();
                            return true;
                          },
                  ),
                ),
              ),
              const Divider(height: 20),
              Wrap(
                spacing: 8,
                runSpacing: 8,
                children: [
                  OutlinedButton.icon(
                    onPressed: widget.bridge.requestAllConnectivityPermissions,
                    icon: const Icon(Icons.verified_user_outlined, size: 17),
                    label: const Text('Grant Permissions'),
                  ),
                  if (!snap.isBatteryOptimizationIgnored)
                    OutlinedButton.icon(
                      onPressed: widget.bridge.openBatterySettings,
                      icon: const Icon(Icons.battery_saver_rounded, size: 17),
                      label: const Text('Battery Optimization'),
                    ),
                  OutlinedButton.icon(
                    onPressed: widget.bridge.switchToComposeUi,
                    icon: const Icon(Icons.build_circle_outlined, size: 17),
                    label: const Text('Hardware Diagnostics (Compose)'),
                  ),
                ],
              ),
            ],
          ),
        ),
            ]),
          ),
        ),
      ],
    );
  }
}

class _BouncySettingRow extends StatelessWidget {
  final String title;
  final String? subtitle;
  final bool value;
  final ValueChanged<bool> onChanged;
  final Color? activeColor;

  const _BouncySettingRow({
    required this.title,
    this.subtitle,
    required this.value,
    required this.onChanged,
    this.activeColor,
  });

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: const TextStyle(fontSize: 14.5, fontWeight: FontWeight.w500)),
                if (subtitle != null)
                  Text(subtitle!, style: Theme.of(context).textTheme.bodySmall),
              ],
            ),
          ),
          const SizedBox(width: 10),
          BouncySwitch(
            value: value,
            onChanged: onChanged,
            activeColor: activeColor,
          ),
        ],
      ),
    );
  }
}
