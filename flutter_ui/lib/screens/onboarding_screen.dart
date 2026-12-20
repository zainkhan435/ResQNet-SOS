import 'package:flutter/material.dart';
import '../native_bridge.dart';
import '../theme/resqnet_theme.dart';
import '../widgets/interactions.dart';
import '../widgets/motion.dart';

enum AuthEntryMode { welcome, login, createAccount, verifyEmail, forgotPassword }

class OnboardingFlowScreen extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient bridge;
  final AuthEntryMode initialMode;
  final VoidCallback? onCompleted;
  final VoidCallback? onClose;

  const OnboardingFlowScreen({
    super.key,
    required this.snapshot,
    required this.bridge,
    this.initialMode = AuthEntryMode.welcome,
    this.onCompleted,
    this.onClose,
  });

  @override
  State<OnboardingFlowScreen> createState() => _OnboardingFlowScreenState();
}

class _OnboardingFlowScreenState extends State<OnboardingFlowScreen> {
  late AuthEntryMode _mode;

  final _fullNameCtrl = TextEditingController();
  final _emailCtrl = TextEditingController();
  final _passCtrl = TextEditingController();
  final _confirmPassCtrl = TextEditingController();
  final _codeCtrl = TextEditingController();
  final _newPassCtrl = TextEditingController();

  bool _obscurePass = true;
  bool _obscureConfirm = true;
  bool _rememberSession = true;
  bool _acceptedTerms = false;
  bool _resetCodeSent = false;

  String? _errorMsg;
  String? _successMsg;
  int _errorTick = 0;

  @override
  void initState() {
    super.initState();
    _mode = widget.initialMode;
    _rememberSession = widget.snapshot.rememberSession;
    if (widget.snapshot.displayName.isNotEmpty &&
        widget.snapshot.displayName != 'ResQNet Unit' &&
        widget.snapshot.displayName != 'ResQNet User') {
      _fullNameCtrl.text = widget.snapshot.displayName;
    }
    if (widget.snapshot.cognitoEmail.isNotEmpty) {
      _emailCtrl.text = widget.snapshot.cognitoEmail;
    }
  }

  @override
  void dispose() {
    _fullNameCtrl.dispose();
    _emailCtrl.dispose();
    _passCtrl.dispose();
    _confirmPassCtrl.dispose();
    _codeCtrl.dispose();
    _newPassCtrl.dispose();
    super.dispose();
  }

  void _switchMode(AuthEntryMode mode) {
    setState(() {
      _mode = mode;
      _errorMsg = null;
      _successMsg = null;
      if (mode != AuthEntryMode.forgotPassword) {
        _resetCodeSent = false;
      }
    });
  }

  void _fail(String message) {
    setState(() {
      _errorMsg = message;
      _successMsg = null;
      _errorTick++;
    });
  }

  bool _isValidEmail(String email) =>
      RegExp(r'^[^@\s]+@[^@\s]+\.[^@\s]+$').hasMatch(email.trim());

  Future<void> _continueAsGuest() async {
    final name = _fullNameCtrl.text.trim();
    await widget.bridge.completeOnboarding(
      displayName: name.isNotEmpty ? name : null,
      asGuest: true,
    );
    if (!mounted) return;
    widget.onCompleted?.call();
  }

  Future<bool> _handleLogin() async {
    final email = _emailCtrl.text.trim();
    final password = _passCtrl.text;
    if (!_isValidEmail(email)) {
      _fail('Enter a valid email address.');
      return false;
    }
    if (password.isEmpty) {
      _fail('Enter your password.');
      return false;
    }
    if (!widget.snapshot.isOnline) {
      _fail('No internet connection. Cloud login cannot verify right now — use Guest Mode to stay connected offline.');
      return false;
    }
    setState(() {
      _errorMsg = null;
      _successMsg = null;
    });
    final res = await widget.bridge.signInCognito(
      email,
      password,
      rememberSession: _rememberSession,
    );
    if (!mounted) return false;
    if (res['ok'] == true) {
      setState(() => _successMsg = res['message']?.toString() ?? 'Signed in successfully.');
      await Future.delayed(const Duration(milliseconds: 350));
      if (!mounted) return true;
      widget.onCompleted?.call();
      return true;
    }
    _fail(res['error']?.toString() ?? res['message']?.toString() ?? 'Sign in failed. Please check credentials.');
    return false;
  }

  Future<bool> _handleCreateAccount() async {
    final name = _fullNameCtrl.text.trim();
    final email = _emailCtrl.text.trim();
    final pass = _passCtrl.text;
    final confirm = _confirmPassCtrl.text;

    if (name.length < 2) {
      _fail('Enter your full name.');
      return false;
    }
    if (!_isValidEmail(email)) {
      _fail('Enter a valid email address.');
      return false;
    }
    if (pass.length < 8) {
      _fail('Password must be at least 8 characters.');
      return false;
    }
    if (pass != confirm) {
      _fail('Passwords do not match.');
      return false;
    }
    if (!_acceptedTerms) {
      _fail('Please accept the offline data & terms notice to continue.');
      return false;
    }
    if (!widget.snapshot.isOnline) {
      _fail('Account creation requires internet access. Continue as Guest now — your local records stay preserved.');
      return false;
    }
    setState(() {
      _errorMsg = null;
      _successMsg = null;
    });
    final res = await widget.bridge.signUpCognito(email, pass, fullName: name);
    if (!mounted) return false;
    if (res['ok'] == true) {
      setState(() {
        _mode = AuthEntryMode.verifyEmail;
        _successMsg = res['message']?.toString() ?? 'Verification code sent to $email.';
      });
      return true;
    }
    _fail(res['error']?.toString() ?? res['message']?.toString() ?? 'Could not create account.');
    return false;
  }

  Future<bool> _handleVerifyEmail() async {
    final email = _emailCtrl.text.trim();
    final code = _codeCtrl.text.trim();
    if (code.length < 4) {
      _fail('Enter the verification code sent to your email.');
      return false;
    }
    final res = await widget.bridge.confirmCognito(email, code);
    if (!mounted) return false;
    if (res['ok'] == true) {
      setState(() {
        _mode = AuthEntryMode.login;
        _errorMsg = null;
        _successMsg = res['message']?.toString() ?? 'Account verified. Log in to continue.';
      });
      return true;
    }
    _fail(res['error']?.toString() ?? 'Invalid verification code.');
    return false;
  }

  Future<bool> _handleForgotPassword() async {
    final email = _emailCtrl.text.trim();
    if (!_isValidEmail(email)) {
      _fail('Enter your registered email address.');
      return false;
    }
    if (!widget.snapshot.isOnline) {
      _fail('Password reset requires an active internet connection.');
      return false;
    }
    if (!_resetCodeSent) {
      final res = await widget.bridge.forgotPasswordCognito(email);
      if (!mounted) return false;
      if (res['ok'] == true) {
        setState(() {
          _resetCodeSent = true;
          _errorMsg = null;
          _successMsg = res['message']?.toString() ?? 'Reset code sent to $email.';
        });
        return true;
      }
      _fail(res['error']?.toString() ?? 'Could not send password reset code.');
      return false;
    } else {
      final code = _codeCtrl.text.trim();
      final newPass = _newPassCtrl.text;
      if (code.length < 4) {
        _fail('Enter the reset code from your email.');
        return false;
      }
      if (newPass.length < 8) {
        _fail('New password must be at least 8 characters.');
        return false;
      }
      final res = await widget.bridge.confirmForgotPasswordCognito(email, code, newPass);
      if (!mounted) return false;
      if (res['ok'] == true) {
        setState(() {
          _resetCodeSent = false;
          _mode = AuthEntryMode.login;
          _errorMsg = null;
          _successMsg = res['message']?.toString() ?? 'Password updated. Log in now.';
        });
        return true;
      }
      _fail(res['error']?.toString() ?? 'Password reset failed.');
      return false;
    }
  }

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: _mode == AuthEntryMode.welcome || widget.onClose != null,
      onPopInvokedWithResult: (didPop, _) {
        if (didPop) return;
        _switchMode(AuthEntryMode.welcome);
      },
      child: Scaffold(
        backgroundColor: ResQNetColors.midnightNavy,
        body: Stack(
          children: [
            const Positioned.fill(child: _NavyMeshBackdrop()),
            SafeArea(
              child: AnimatedSwitcher(
                duration: ResQNetMotion.of(context, ResQNetMotion.smooth),
                switchInCurve: ResQNetMotion.easeOut,
                child: switch (_mode) {
                  AuthEntryMode.welcome => _buildWelcome(context),
                  AuthEntryMode.login => _buildLogin(context),
                  AuthEntryMode.createAccount => _buildCreateAccount(context),
                  AuthEntryMode.verifyEmail => _buildVerifyEmail(context),
                  AuthEntryMode.forgotPassword => _buildForgotPassword(context),
                },
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildWelcome(BuildContext context) {
    return SingleChildScrollView(
      key: const ValueKey('welcome'),
      padding: const EdgeInsets.fromLTRB(24, 18, 24, 28),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              const _ResQNetBrandMark(size: 36),
              const SizedBox(width: 10),
              const Expanded(
                child: Text(
                  'ResQNet',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: TextStyle(
                    color: ResQNetColors.warmWhite,
                    fontSize: 20,
                    fontWeight: FontWeight.w700,
                    letterSpacing: -0.4,
                  ),
                ),
              ),
              const SizedBox(width: 8),
              if (widget.onClose != null)
                IconButton(
                  tooltip: 'Close',
                  onPressed: widget.onClose,
                  icon: const Icon(Icons.close_rounded, color: ResQNetColors.warmWhite),
                )
              else
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
                  decoration: BoxDecoration(
                    color: ResQNetColors.emerald.withValues(alpha: 0.16),
                    borderRadius: BorderRadius.circular(999),
                    border: Border.all(color: ResQNetColors.emerald.withValues(alpha: 0.4)),
                  ),
                  child: const Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(Icons.wifi_tethering_rounded, size: 13, color: ResQNetColors.emerald),
                      SizedBox(width: 5),
                      Text(
                        'Offline First',
                        style: TextStyle(color: ResQNetColors.emerald, fontSize: 11, fontWeight: FontWeight.w600),
                      ),
                    ],
                  ),
                ),
            ],
          ),
          const SizedBox(height: 22),
          const Center(
            child: SizedBox(
              width: 240,
              height: 190,
              child: CustomPaint(painter: _EmergencyMeshIllustrationPainter()),
            ),
          ),
          const SizedBox(height: 14),
          const Text(
            'Stay connected.\nStay safe.',
            textAlign: TextAlign.center,
            style: TextStyle(
              color: ResQNetColors.warmWhite,
              fontSize: 32,
              fontWeight: FontWeight.w800,
              letterSpacing: -0.9,
              height: 1.12,
            ),
          ),
          const SizedBox(height: 10),
          Text(
            'Emergency SOS, nearby discovery, and encrypted peer messaging — built to work even when cellular networks fail.',
            textAlign: TextAlign.center,
            style: TextStyle(
              color: ResQNetColors.warmWhite.withValues(alpha: 0.76),
              fontSize: 14.5,
              height: 1.45,
            ),
          ),
          const SizedBox(height: 20),
          LiquidGlassSurface(
            blurSigma: 12,
            borderRadius: BorderRadius.circular(20),
            tintColor: Colors.white.withValues(alpha: 0.06),
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
            child: const Row(
              children: [
                Icon(Icons.shield_outlined, color: ResQNetColors.emergencyCoral, size: 22),
                SizedBox(width: 12),
                Expanded(
                  child: Text(
                    'Emergency SOS is never locked behind login. Use Guest Mode immediately during an outage.',
                    style: TextStyle(color: ResQNetColors.warmWhite, fontSize: 12.5, height: 1.35),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 24),
          SizedBox(
            height: 52,
            child: FilledButton(
              style: FilledButton.styleFrom(
                backgroundColor: ResQNetColors.electricBlue,
                foregroundColor: Colors.white,
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
              ),
              onPressed: () => _switchMode(AuthEntryMode.login),
              child: const Text('Log In', style: TextStyle(fontSize: 15.5, fontWeight: FontWeight.w700)),
            ),
          ),
          const SizedBox(height: 10),
          SizedBox(
            height: 52,
            child: OutlinedButton(
              style: OutlinedButton.styleFrom(
                foregroundColor: ResQNetColors.warmWhite,
                side: BorderSide(color: ResQNetColors.warmWhite.withValues(alpha: 0.28), width: 1.2),
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
              ),
              onPressed: () => _switchMode(AuthEntryMode.createAccount),
              child: const Text('Create Account', style: TextStyle(fontSize: 15.5, fontWeight: FontWeight.w600)),
            ),
          ),
          const SizedBox(height: 12),
          ScaleTap(
            onTap: _continueAsGuest,
            child: Container(
              height: 48,
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: ResQNetColors.emerald.withValues(alpha: 0.14),
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: ResQNetColors.emerald.withValues(alpha: 0.35)),
              ),
              child: const Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Icon(Icons.bolt_rounded, color: ResQNetColors.emerald, size: 19),
                  SizedBox(width: 6),
                  Text(
                    'Continue as Guest',
                    style: TextStyle(color: ResQNetColors.emerald, fontSize: 15, fontWeight: FontWeight.w700),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 10),
          Text(
            'Guest access unlocks offline SOS, BLE & Wi-Fi Direct discovery, local encrypted chat, and saved offline maps without internet.',
            textAlign: TextAlign.center,
            style: TextStyle(color: ResQNetColors.slate.withValues(alpha: 0.95), fontSize: 11.5, height: 1.35),
          ),
        ],
      ),
    );
  }

  Widget _buildAuthHeader(String title, String subtitle, {AuthEntryMode backTo = AuthEntryMode.welcome}) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            IconButton(
              tooltip: 'Back',
              onPressed: () => widget.onClose != null && _mode == widget.initialMode
                  ? widget.onClose!()
                  : _switchMode(backTo),
              style: IconButton.styleFrom(
                backgroundColor: Colors.white.withValues(alpha: 0.08),
              ),
              icon: const Icon(Icons.arrow_back_rounded, color: ResQNetColors.warmWhite, size: 20),
            ),
            const Spacer(),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              decoration: BoxDecoration(
                color: (widget.snapshot.isOnline ? ResQNetColors.emerald : ResQNetColors.emergencyCoral)
                    .withValues(alpha: 0.16),
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                widget.snapshot.isOnline ? 'Cloud Online' : 'Offline Mode',
                style: TextStyle(
                  color: widget.snapshot.isOnline ? ResQNetColors.emerald : ResQNetColors.emergencyCoral,
                  fontSize: 11,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 18),
        Text(
          title,
          style: const TextStyle(
            color: ResQNetColors.warmWhite,
            fontSize: 28,
            fontWeight: FontWeight.w800,
            letterSpacing: -0.7,
          ),
        ),
        const SizedBox(height: 6),
        Text(
          subtitle,
          style: TextStyle(color: ResQNetColors.warmWhite.withValues(alpha: 0.72), fontSize: 14, height: 1.4),
        ),
      ],
    );
  }

  Widget _buildFeedbackBanner() {
    if (_errorMsg == null && _successMsg == null) return const SizedBox.shrink();
    final isErr = _errorMsg != null;
    final tint = isErr ? ResQNetColors.emergencyRed : ResQNetColors.safeGreen;
    final textColor = isErr ? const Color(0xFF991B1B) : const Color(0xFF065F46);
    return Padding(
      padding: const EdgeInsets.only(bottom: 14),
      child: Semantics(
        liveRegion: true,
        child: Container(
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: isErr ? ResQNetColors.emergencyRedSoft : ResQNetColors.safeGreenSoft,
            borderRadius: BorderRadius.circular(14),
            border: Border.all(color: tint.withValues(alpha: 0.4)),
          ),
          child: Row(
            children: [
              Icon(isErr ? Icons.error_outline_rounded : Icons.check_circle_outline_rounded, color: tint, size: 19),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  _errorMsg ?? _successMsg!,
                  style: TextStyle(color: textColor, fontSize: 12.8, fontWeight: FontWeight.w500),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _buildLogin(BuildContext context) {
    return SingleChildScrollView(
      key: const ValueKey('login'),
      padding: const EdgeInsets.fromLTRB(22, 14, 22, 32),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _buildAuthHeader(
            'Welcome back',
            'Sign in with AWS Cognito for cloud sync & responder claims, or continue offline as Guest.',
          ),
          const SizedBox(height: 22),
          ShakeOnError(
            errorCount: _errorTick,
            child: _AuthCard(
              children: [
                _buildFeedbackBanner(),
                _NavyField(
                  controller: _emailCtrl,
                  label: 'Email address',
                  hint: 'you@example.com',
                  icon: Icons.mail_outline_rounded,
                  keyboardType: TextInputType.emailAddress,
                ),
                const SizedBox(height: 14),
                _NavyField(
                  controller: _passCtrl,
                  label: 'Password',
                  hint: 'Enter your password',
                  icon: Icons.lock_outline_rounded,
                  obscureText: _obscurePass,
                  suffix: IconButton(
                    tooltip: _obscurePass ? 'Show password' : 'Hide password',
                    onPressed: () => setState(() => _obscurePass = !_obscurePass),
                    icon: Icon(
                      _obscurePass ? Icons.visibility_outlined : Icons.visibility_off_outlined,
                      color: ResQNetColors.slate,
                      size: 20,
                    ),
                  ),
                ),
                const SizedBox(height: 10),
                Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  spacing: 8,
                  runSpacing: 4,
                  children: [
                    Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        BouncySwitch(
                          value: _rememberSession,
                          onChanged: (v) => setState(() => _rememberSession = v),
                          activeColor: ResQNetColors.electricBlue,
                        ),
                        const SizedBox(width: 8),
                        const Text(
                          'Remember session',
                          style: TextStyle(color: ResQNetColors.midnightNavy, fontSize: 13, fontWeight: FontWeight.w500),
                        ),
                      ],
                    ),
                    TextButton(
                      style: TextButton.styleFrom(
                        padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 4),
                        minimumSize: Size.zero,
                        tapTargetSize: MaterialTapTargetSize.shrinkWrap,
                      ),
                      onPressed: () => _switchMode(AuthEntryMode.forgotPassword),
                      child: const Text(
                        'Forgot password?',
                        style: TextStyle(color: ResQNetColors.electricBlue, fontWeight: FontWeight.w600, fontSize: 12.5),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 14),
                SpinnerToCheckButton(
                  label: 'Log In',
                  successLabel: 'Signed In',
                  backgroundColor: ResQNetColors.electricBlue,
                  onPressed: _handleLogin,
                ),
              ],
            ),
          ),
          const SizedBox(height: 18),
          Wrap(
            alignment: WrapAlignment.center,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              Text(
                'New to ResQNet?',
                style: TextStyle(color: ResQNetColors.warmWhite.withValues(alpha: 0.72), fontSize: 13.5),
              ),
              TextButton(
                onPressed: () => _switchMode(AuthEntryMode.createAccount),
                child: const Text(
                  'Create Account',
                  style: TextStyle(color: ResQNetColors.electricBlue, fontWeight: FontWeight.w700),
                ),
              ),
            ],
          ),
          TextButton.icon(
            onPressed: _continueAsGuest,
            icon: const Icon(Icons.bolt_rounded, color: ResQNetColors.emerald, size: 18),
            label: const Text(
              'Continue as Guest (Offline First)',
              style: TextStyle(color: ResQNetColors.emerald, fontWeight: FontWeight.w600),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildCreateAccount(BuildContext context) {
    return SingleChildScrollView(
      key: const ValueKey('create'),
      padding: const EdgeInsets.fromLTRB(22, 14, 22, 32),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _buildAuthHeader(
            'Create your account',
            'Your existing guest conversations and SOS records stay safely preserved on this device.',
          ),
          const SizedBox(height: 20),
          ShakeOnError(
            errorCount: _errorTick,
            child: _AuthCard(
              children: [
                _buildFeedbackBanner(),
                _NavyField(
                  controller: _fullNameCtrl,
                  label: 'Full name',
                  hint: 'e.g. Zain Khan',
                  icon: Icons.person_outline_rounded,
                ),
                const SizedBox(height: 12),
                _NavyField(
                  controller: _emailCtrl,
                  label: 'Email address',
                  hint: 'you@example.com',
                  icon: Icons.mail_outline_rounded,
                  keyboardType: TextInputType.emailAddress,
                ),
                const SizedBox(height: 12),
                _NavyField(
                  controller: _passCtrl,
                  label: 'Password',
                  hint: 'Minimum 8 characters',
                  icon: Icons.lock_outline_rounded,
                  obscureText: _obscurePass,
                  suffix: IconButton(
                    tooltip: _obscurePass ? 'Show password' : 'Hide password',
                    onPressed: () => setState(() => _obscurePass = !_obscurePass),
                    icon: Icon(
                      _obscurePass ? Icons.visibility_outlined : Icons.visibility_off_outlined,
                      color: ResQNetColors.slate,
                      size: 20,
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                _NavyField(
                  controller: _confirmPassCtrl,
                  label: 'Confirm password',
                  hint: 'Re-enter your password',
                  icon: Icons.verified_user_outlined,
                  obscureText: _obscureConfirm,
                  suffix: IconButton(
                    tooltip: _obscureConfirm ? 'Show password' : 'Hide password',
                    onPressed: () => setState(() => _obscureConfirm = !_obscureConfirm),
                    icon: Icon(
                      _obscureConfirm ? Icons.visibility_outlined : Icons.visibility_off_outlined,
                      color: ResQNetColors.slate,
                      size: 20,
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                InkWell(
                  onTap: () => setState(() => _acceptedTerms = !_acceptedTerms),
                  borderRadius: BorderRadius.circular(10),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Checkbox(
                        value: _acceptedTerms,
                        activeColor: ResQNetColors.electricBlue,
                        onChanged: (v) => setState(() => _acceptedTerms = v == true),
                      ),
                      const Expanded(
                        child: Padding(
                          padding: EdgeInsets.only(top: 10),
                          child: Text(
                            'I understand local SOS reports are stored on-device and synced to AWS only when online.',
                            style: TextStyle(color: ResQNetColors.midnightNavy, fontSize: 12.2, height: 1.35),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                SpinnerToCheckButton(
                  label: 'Create Account',
                  successLabel: 'Code Sent',
                  backgroundColor: ResQNetColors.electricBlue,
                  onPressed: _handleCreateAccount,
                ),
              ],
            ),
          ),
          const SizedBox(height: 14),
          Wrap(
            alignment: WrapAlignment.center,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              Text(
                'Already have an account?',
                style: TextStyle(color: ResQNetColors.warmWhite.withValues(alpha: 0.72), fontSize: 13.5),
              ),
              TextButton(
                onPressed: () => _switchMode(AuthEntryMode.login),
                child: const Text(
                  'Log In',
                  style: TextStyle(color: ResQNetColors.electricBlue, fontWeight: FontWeight.w700),
                ),
              ),
            ],
          ),
          TextButton.icon(
            onPressed: _continueAsGuest,
            icon: const Icon(Icons.bolt_rounded, color: ResQNetColors.emerald, size: 18),
            label: const Text(
              'Continue as Guest without registering',
              style: TextStyle(color: ResQNetColors.emerald, fontWeight: FontWeight.w600),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildVerifyEmail(BuildContext context) {
    return SingleChildScrollView(
      key: const ValueKey('verify'),
      padding: const EdgeInsets.fromLTRB(22, 14, 22, 32),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _buildAuthHeader(
            'Verify your email',
            'Enter the confirmation code sent to ${_emailCtrl.text.trim()} by AWS Cognito.',
            backTo: AuthEntryMode.createAccount,
          ),
          const SizedBox(height: 22),
          ShakeOnError(
            errorCount: _errorTick,
            child: _AuthCard(
              children: [
                _buildFeedbackBanner(),
                _NavyField(
                  controller: _codeCtrl,
                  label: 'Verification code',
                  hint: '6-digit code',
                  icon: Icons.mark_email_read_outlined,
                  keyboardType: TextInputType.number,
                ),
                const SizedBox(height: 16),
                SpinnerToCheckButton(
                  label: 'Confirm Account',
                  successLabel: 'Verified',
                  backgroundColor: ResQNetColors.emerald,
                  onPressed: _handleVerifyEmail,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildForgotPassword(BuildContext context) {
    return SingleChildScrollView(
      key: const ValueKey('forgot'),
      padding: const EdgeInsets.fromLTRB(22, 14, 22, 32),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          _buildAuthHeader(
            'Reset password',
            _resetCodeSent
                ? 'Enter the reset code from your email and choose a new password.'
                : 'Request a password reset code via AWS Cognito.',
            backTo: AuthEntryMode.login,
          ),
          const SizedBox(height: 22),
          ShakeOnError(
            errorCount: _errorTick,
            child: _AuthCard(
              children: [
                _buildFeedbackBanner(),
                _NavyField(
                  controller: _emailCtrl,
                  label: 'Registered email',
                  hint: 'you@example.com',
                  icon: Icons.mail_outline_rounded,
                  keyboardType: TextInputType.emailAddress,
                ),
                if (_resetCodeSent) ...[
                  const SizedBox(height: 12),
                  _NavyField(
                    controller: _codeCtrl,
                    label: 'Reset code',
                    hint: 'Code from email',
                    icon: Icons.pin_outlined,
                    keyboardType: TextInputType.number,
                  ),
                  const SizedBox(height: 12),
                  _NavyField(
                    controller: _newPassCtrl,
                    label: 'New password',
                    hint: 'Minimum 8 characters',
                    icon: Icons.lock_reset_rounded,
                    obscureText: _obscurePass,
                    suffix: IconButton(
                      onPressed: () => setState(() => _obscurePass = !_obscurePass),
                      icon: Icon(
                        _obscurePass ? Icons.visibility_outlined : Icons.visibility_off_outlined,
                        color: ResQNetColors.slate,
                        size: 20,
                      ),
                    ),
                  ),
                ],
                const SizedBox(height: 16),
                SpinnerToCheckButton(
                  label: _resetCodeSent ? 'Update Password' : 'Send Reset Code',
                  successLabel: _resetCodeSent ? 'Updated' : 'Code Sent',
                  backgroundColor: ResQNetColors.electricBlue,
                  onPressed: _handleForgotPassword,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _AuthCard extends StatelessWidget {
  final List<Widget> children;

  const _AuthCard({required this.children});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: ResQNetColors.warmWhite,
        borderRadius: BorderRadius.circular(24),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.28),
            blurRadius: 28,
            offset: const Offset(0, 12),
          ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: children,
      ),
    );
  }
}

class _NavyField extends StatelessWidget {
  final TextEditingController controller;
  final String label;
  final String hint;
  final IconData icon;
  final bool obscureText;
  final TextInputType? keyboardType;
  final Widget? suffix;

  const _NavyField({
    required this.controller,
    required this.label,
    required this.hint,
    required this.icon,
    this.obscureText = false,
    this.keyboardType,
    this.suffix,
  });

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          label,
          style: const TextStyle(
            color: ResQNetColors.midnightNavy,
            fontSize: 12.5,
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 6),
        TextField(
          controller: controller,
          obscureText: obscureText,
          keyboardType: keyboardType,
          style: const TextStyle(color: ResQNetColors.midnightNavy, fontSize: 14.5),
          decoration: InputDecoration(
            filled: true,
            fillColor: Colors.white,
            hintText: hint,
            hintStyle: const TextStyle(color: ResQNetColors.slate, fontSize: 13.5),
            prefixIcon: Icon(icon, color: ResQNetColors.slate, size: 19),
            suffixIcon: suffix,
            contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 13),
            enabledBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(14),
              borderSide: const BorderSide(color: Color(0xFFDDE3EE)),
            ),
            focusedBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(14),
              borderSide: const BorderSide(color: ResQNetColors.electricBlue, width: 1.6),
            ),
          ),
        ),
      ],
    );
  }
}

class _ResQNetBrandMark extends StatelessWidget {
  final double size;

  const _ResQNetBrandMark({required this.size});

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(
        color: ResQNetColors.electricBlue,
        borderRadius: BorderRadius.circular(size * 0.28),
        boxShadow: [
          BoxShadow(
            color: ResQNetColors.electricBlue.withValues(alpha: 0.35),
            blurRadius: 12,
            offset: const Offset(0, 4),
          ),
        ],
      ),
      child: Icon(Icons.radar_rounded, color: Colors.white, size: size * 0.58),
    );
  }
}

class _NavyMeshBackdrop extends StatelessWidget {
  const _NavyMeshBackdrop();

  @override
  Widget build(BuildContext context) {
    return Stack(
      children: [
        const ColoredBox(color: ResQNetColors.midnightNavy),
        Positioned(
          top: -90,
          right: -60,
          child: Container(
            width: 260,
            height: 260,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: ResQNetColors.electricBlue.withValues(alpha: 0.16),
            ),
          ),
        ),
        Positioned(
          bottom: -110,
          left: -70,
          child: Container(
            width: 240,
            height: 240,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: ResQNetColors.emerald.withValues(alpha: 0.08),
            ),
          ),
        ),
      ],
    );
  }
}

class _EmergencyMeshIllustrationPainter extends CustomPainter {
  const _EmergencyMeshIllustrationPainter();

  @override
  void paint(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);

    // Subtle concentric radio waves
    for (final r in [34.0, 58.0, 82.0]) {
      final paint = Paint()
        ..color = ResQNetColors.electricBlue.withValues(alpha: r == 34 ? 0.42 : (r == 58 ? 0.22 : 0.11))
        ..style = PaintingStyle.stroke
        ..strokeWidth = r == 34 ? 2.0 : 1.3;
      canvas.drawCircle(center, r, paint);
    }

    // Nearby peer nodes forming an offline mesh triangle
    final nodes = [
      Offset(center.dx - 76, center.dy - 26),
      Offset(center.dx + 72, center.dy - 40),
      Offset(center.dx + 66, center.dy + 48),
      Offset(center.dx - 64, center.dy + 54),
    ];
    final linkPaint = Paint()
      ..color = ResQNetColors.emerald.withValues(alpha: 0.5)
      ..strokeWidth = 1.6;
    for (final n in nodes) {
      canvas.drawLine(center, n, linkPaint);
    }
    canvas.drawLine(nodes[0], nodes[1], linkPaint..color = ResQNetColors.electricBlue.withValues(alpha: 0.35));
    canvas.drawLine(nodes[1], nodes[2], linkPaint);

    // Center SOS beacon node
    canvas.drawCircle(center, 22, Paint()..color = ResQNetColors.emergencyCoral);
    canvas.drawCircle(center, 11, Paint()..color = ResQNetColors.warmWhite);

    // Peer dots
    for (var i = 0; i < nodes.length; i++) {
      final color = i.isEven ? ResQNetColors.emerald : ResQNetColors.electricBlue;
      canvas.drawCircle(nodes[i], 8, Paint()..color = color);
      canvas.drawCircle(nodes[i], 3.5, Paint()..color = ResQNetColors.midnightNavy);
    }
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}
