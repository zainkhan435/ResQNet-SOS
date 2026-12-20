import 'dart:io';
import 'package:flutter/material.dart';
import '../native_bridge.dart';
import '../theme/resqnet_theme.dart';
import '../widgets/interactions.dart';
import '../widgets/motion.dart';

class OnboardingFlowScreen extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;
  final VoidCallback? onCompleted;

  const OnboardingFlowScreen({
    super.key,
    required this.snapshot,
    required this.bridge,
    this.onCompleted,
  });

  @override
  State<OnboardingFlowScreen> createState() => _OnboardingFlowScreenState();
}

class _OnboardingFlowScreenState extends State<OnboardingFlowScreen> {
  final PageController _pageCtrl = PageController();
  int _page = 0;

  late final TextEditingController _nameCtrl;
  final TextEditingController _emailCtrl = TextEditingController();
  final TextEditingController _passCtrl = TextEditingController();
  final TextEditingController _codeCtrl = TextEditingController();
  String? _photoPath;
  bool _isSignUpMode = false;
  bool _needsConfirmCode = false;
  bool _busy = false;
  int _authErrorTick = 0;

  @override
  void initState() {
    super.initState();
    _nameCtrl = TextEditingController(
      text: widget.snapshot.displayName == 'ResQNet Unit' ? '' : widget.snapshot.displayName,
    );
    if (widget.snapshot.profilePhotoPath.isNotEmpty) {
      _photoPath = widget.snapshot.profilePhotoPath;
    }
  }

  @override
  void dispose() {
    _pageCtrl.dispose();
    _nameCtrl.dispose();
    _emailCtrl.dispose();
    _passCtrl.dispose();
    _codeCtrl.dispose();
    super.dispose();
  }

  void _goToPage(int p) {
    setState(() => _page = p);
    _pageCtrl.animateToPage(p, duration: ResQNetMotion.smooth, curve: ResQNetMotion.easeOut);
  }

  Future<void> _pickAvatar() async {
    final res = await widget.bridge.pickPhoto();
    if (!mounted) return;
    if (res['ok'] == true && res['path'] != null) {
      final path = res['path'].toString();
      setState(() => _photoPath = path);
      await widget.bridge.saveProfilePhoto(path);
    }
  }

  Future<void> _finishOfflineIdentity() async {
    final cleanName = _nameCtrl.text.trim();
    if (cleanName.isNotEmpty) {
      await widget.bridge.completeOnboarding(displayName: cleanName);
    } else {
      await widget.bridge.completeOnboarding();
    }
    widget.onCompleted?.call();
  }

  Future<void> _submitCognito() async {
    final email = _emailCtrl.text.trim();
    final pass = _passCtrl.text;
    if (email.isEmpty || pass.length < 6) {
      setState(() => _authErrorTick++);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Enter a valid email and password (min 6 characters).')),
      );
      return;
    }
    setState(() => _busy = true);
    if (_needsConfirmCode) {
      await widget.bridge.confirmCognito(email, _codeCtrl.text.trim());
      setState(() {
        _needsConfirmCode = false;
        _isSignUpMode = false;
      });
    } else if (_isSignUpMode) {
      await widget.bridge.signUpCognito(email, pass);
      setState(() => _needsConfirmCode = true);
    } else {
      await widget.bridge.signInCognito(email, pass);
      final cleanName = _nameCtrl.text.trim();
      await widget.bridge.completeOnboarding(displayName: cleanName.isNotEmpty ? cleanName : null);
      widget.onCompleted?.call();
    }
    if (mounted) setState(() => _busy = false);
  }

  @override
  Widget build(BuildContext context) {
    final snap = widget.snapshot;
    final primary = Theme.of(context).colorScheme.primary;
    return Scaffold(
      body: SafeArea(
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 14, 20, 8),
              child: Row(
                children: [
                  Row(
                    children: List.generate(3, (i) {
                      final active = i <= _page;
                      return AnimatedContainer(
                        duration: ResQNetMotion.normal,
                        curve: ResQNetMotion.easeOut,
                        margin: const EdgeInsets.only(right: 6),
                        width: i == _page ? 28 : 10,
                        height: 6,
                        decoration: BoxDecoration(
                          color: active ? primary : Theme.of(context).dividerColor,
                          borderRadius: BorderRadius.circular(99),
                        ),
                      );
                    }),
                  ),
                  const Spacer(),
                  if (_page < 2)
                    TextButton(
                      onPressed: () => _goToPage(2),
                      child: const Text('Skip to Sign In'),
                    ),
                ],
              ),
            ),
            Expanded(
              child: PageView(
                controller: _pageCtrl,
                onPageChanged: (i) => setState(() => _page = i),
                children: [
                  _buildWelcomeStep(context, primary),
                  _buildPermissionsStep(context, snap, primary),
                  _buildIdentityStep(context, snap, primary),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildWelcomeStep(BuildContext context, Color primary) {
    return ListView(
      padding: const EdgeInsets.fromLTRB(24, 24, 24, 32),
      children: [
        const SizedBox(height: 16),
        Center(
          child: Container(
            width: 88,
            height: 88,
            decoration: BoxDecoration(
              color: ResQNetColors.emergencyRed,
              borderRadius: BorderRadius.circular(26),
            ),
            child: const Icon(Icons.radar, color: Colors.white, size: 44),
          ),
        ),
        const SizedBox(height: 28),
        Text(
          'Emergency help,\neven off the grid.',
          style: Theme.of(context).textTheme.headlineMedium?.copyWith(fontSize: 30),
          textAlign: TextAlign.center,
        ),
        const SizedBox(height: 12),
        Text(
          'ResQNet connects nearby people over Bluetooth Low Energy, Wi-Fi Direct, and multi-hop mesh when mobile networks go down.',
          style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 15),
          textAlign: TextAlign.center,
        ),
        const SizedBox(height: 28),
        _featureRow(
          context,
          Icons.crisis_alert,
          ResQNetColors.emergencyRed,
          'SOS Emergency Broadcast',
          'Instant BLE proximity alert and multi-hop mesh delivery without internet.',
        ),
        const SizedBox(height: 12),
        _featureRow(
          context,
          Icons.wifi_tethering,
          ResQNetColors.directAmber,
          'Wi-Fi Direct Messaging',
          'Send direct emergency texts, voice notes, and photos directly device-to-device.',
        ),
        const SizedBox(height: 12),
        _featureRow(
          context,
          Icons.lock_outline,
          ResQNetColors.safeGreen,
          'Private & Encrypted',
          'Authenticated P-256 ECDH & AES-256-GCM encryption for private nearby chat.',
        ),
        const SizedBox(height: 32),
        SizedBox(
          height: 52,
          child: FilledButton(
            onPressed: () => _goToPage(1),
            style: FilledButton.styleFrom(
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(ResQNetRadius.md)),
            ),
            child: const Text('Get Started', style: TextStyle(fontSize: 15, fontWeight: FontWeight.w600)),
          ),
        ),
      ],
    );
  }

  Widget _featureRow(BuildContext context, IconData icon, Color tint, String title, String subtitle) {
    return PremiumSurfaceCard(
      padding: const EdgeInsets.all(14),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 40,
            height: 40,
            decoration: BoxDecoration(
              color: tint.withValues(alpha: 0.12),
              borderRadius: BorderRadius.circular(12),
            ),
            child: Icon(icon, color: tint, size: 20),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5)),
                const SizedBox(height: 3),
                Text(subtitle, style: Theme.of(context).textTheme.bodyMedium),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildPermissionsStep(BuildContext context, NativeSnapshot snap, Color primary) {
    return ListView(
      padding: const EdgeInsets.fromLTRB(24, 16, 24, 32),
      children: [
        Text('Permissions for offline rescue', style: Theme.of(context).textTheme.headlineMedium),
        const SizedBox(height: 8),
        Text(
          'ResQNet requests only permissions required by Android hardware radios. You can review or adjust these anytime.',
          style: Theme.of(context).textTheme.bodyMedium,
        ),
        const SizedBox(height: 20),
        _permTile(
          context,
          Icons.bluetooth_searching,
          'Bluetooth & Nearby Devices',
          'Detects compact 18-byte BLE SOS alerts from nearby ResQNet phones automatically.',
          snap.hasBlePermissions,
        ),
        const SizedBox(height: 10),
        _permTile(
          context,
          Icons.wifi,
          'Wi-Fi Direct & Nearby Wi-Fi',
          'Creates direct peer links without a router or mobile data for full SOS, voice, and photos.',
          snap.hasP2pPermissions,
        ),
        const SizedBox(height: 10),
        _permTile(
          context,
          Icons.location_on_outlined,
          'Location (GPS / GNSS)',
          'Required by Android for Wi-Fi Direct peer discovery and attaches GPS coordinates only when authorized.',
          snap.hasLocationPermission,
        ),
        const SizedBox(height: 10),
        _permTile(
          context,
          Icons.notifications_active_outlined,
          'Emergency Notifications',
          'Notifies you immediately when someone nearby requests urgent help.',
          snap.hasNotificationPermission,
        ),
        const SizedBox(height: 22),
        SizedBox(
          height: 50,
          child: FilledButton.tonalIcon(
            onPressed: () async {
              await widget.bridge.requestAllConnectivityPermissions();
            },
            icon: const Icon(Icons.verified_user_outlined),
            label: const Text('Enable Required Permissions'),
          ),
        ),
        const SizedBox(height: 10),
        SizedBox(
          height: 52,
          child: FilledButton(
            onPressed: () => _goToPage(2),
            style: FilledButton.styleFrom(
              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(ResQNetRadius.md)),
            ),
            child: const Text('Continue'),
          ),
        ),
      ],
    );
  }

  Widget _permTile(BuildContext context, IconData icon, String title, String subtitle, bool granted) {
    return PremiumSurfaceCard(
      padding: const EdgeInsets.all(14),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, size: 22, color: Theme.of(context).colorScheme.primary),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                const SizedBox(height: 2),
                Text(subtitle, style: Theme.of(context).textTheme.bodyMedium),
              ],
            ),
          ),
          const SizedBox(width: 8),
          StatusPill(
            label: granted ? 'Granted' : 'Needed',
            backgroundColor: granted ? ResQNetColors.safeGreenSoft : ResQNetColors.directAmberSoft,
            textColor: granted ? ResQNetColors.safeGreen : ResQNetColors.directAmber,
          ),
        ],
      ),
    );
  }

  Widget _buildIdentityStep(BuildContext context, NativeSnapshot snap, Color primary) {
    return ListView(
      padding: const EdgeInsets.fromLTRB(24, 16, 24, 32),
      children: [
        Text('Your Identity', style: Theme.of(context).textTheme.headlineMedium),
        const SizedBox(height: 6),
        Text(
          'Sign in with Cognito when online so responders verify your account, or continue with a local offline device identity.',
          style: Theme.of(context).textTheme.bodyMedium,
        ),
        const SizedBox(height: 18),
        Center(
          child: ScaleTap(
            onTap: _pickAvatar,
            child: Stack(
              children: [
                _photoPath != null && File(_photoPath!).existsSync()
                    ? CircleAvatar(radius: 38, backgroundImage: FileImage(File(_photoPath!)))
                    : InitialsAvatar(
                        name: _nameCtrl.text.isEmpty ? snap.displayName : _nameCtrl.text,
                        size: 76,
                      ),
                Positioned(
                  right: 0,
                  bottom: 0,
                  child: Container(
                    width: 26,
                    height: 26,
                    decoration: BoxDecoration(
                      color: primary,
                      shape: BoxShape.circle,
                      border: Border.all(color: Theme.of(context).colorScheme.surface, width: 2),
                    ),
                    child: const Icon(Icons.camera_alt, color: Colors.white, size: 13),
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        TextField(
          controller: _nameCtrl,
          onChanged: (_) => setState(() {}),
          decoration: const InputDecoration(
            labelText: 'Display Name (shown to nearby peers)',
            hintText: 'e.g. Zain Khan',
          ),
        ),
        const SizedBox(height: 16),
        PremiumSurfaceCard(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  const Icon(Icons.cloud_outlined, size: 18),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      _needsConfirmCode
                          ? 'Verify Email Code'
                          : (_isSignUpMode ? 'Create Cloud Account' : 'Cloud Sign In (Cognito)'),
                      style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              ShakeOnError(
                errorCount: _authErrorTick,
                child: Column(
                  children: [
                    TextField(
                      controller: _emailCtrl,
                      keyboardType: TextInputType.emailAddress,
                      decoration: const InputDecoration(labelText: 'Email Address'),
                    ),
                    const SizedBox(height: 10),
                    if (!_needsConfirmCode)
                      TextField(
                        controller: _passCtrl,
                        obscureText: true,
                        decoration: const InputDecoration(labelText: 'Password'),
                      )
                    else
                      TextField(
                        controller: _codeCtrl,
                        keyboardType: TextInputType.number,
                        decoration: const InputDecoration(labelText: '6-digit Verification Code'),
                      ),
                  ],
                ),
              ),
              if (snap.authStatusMessage != null && snap.authStatusMessage!.isNotEmpty) ...[
                const SizedBox(height: 8),
                Text(
                  snap.authStatusMessage!,
                  style: TextStyle(fontSize: 12.5, color: primary, fontWeight: FontWeight.w500),
                ),
              ],
              const SizedBox(height: 12),
              FilledButton(
                onPressed: _busy ? null : _submitCognito,
                child: Text(
                  _busy
                      ? 'Please wait...'
                      : (_needsConfirmCode ? 'Confirm Account' : (_isSignUpMode ? 'Create Account' : 'Sign In & Continue')),
                ),
              ),
              TextButton(
                onPressed: () => setState(() {
                  _needsConfirmCode = false;
                  _isSignUpMode = !_isSignUpMode;
                }),
                child: Text(_isSignUpMode ? 'Already have an account? Sign In' : 'New user? Create Cognito account'),
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),
        SizedBox(
          height: 50,
          child: OutlinedButton.icon(
            onPressed: _finishOfflineIdentity,
            icon: const Icon(Icons.offline_bolt_outlined),
            label: const Text('Continue with Offline Emergency Identity'),
          ),
        ),
        const SizedBox(height: 6),
        Text(
          'Device ID ${snap.deviceId} • Local key ${snap.ownKeyFingerprint}. Cloud account remains unauthenticated until you sign in online.',
          style: Theme.of(context).textTheme.bodyMedium?.copyWith(fontSize: 11.5),
          textAlign: TextAlign.center,
        ),
      ],
    );
  }
}
