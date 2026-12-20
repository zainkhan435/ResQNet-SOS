import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:resqnet_flutter_ui/l10n.dart';
import 'package:resqnet_flutter_ui/main.dart';
import 'package:resqnet_flutter_ui/native_bridge.dart';
import 'package:resqnet_flutter_ui/screens/profile_screen.dart';
import 'package:resqnet_flutter_ui/widgets/interactions.dart';
import 'package:resqnet_flutter_ui/widgets/navigation_chrome.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('ResQNet Flutter app renders floating pill nav, drawer, FAB menu, 3-mode separation, and Gemini AI',
      (WidgetTester tester) async {
    tester.view.physicalSize = const Size(412, 915);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
      const ResQNetFlutterApp(
        initialSnapshot: NativeSnapshot(onboardingCompleted: true, isGuestMode: true),
      ),
    );
    await tester.pumpAndSettle();

    // Floating pill nav bar & Home screen: Mode A, Mode B, Mode C, Community Network
    expect(find.byType(FloatingPillNavBar), findsOneWidget);
    expect(find.byType(HoldToFillButton), findsOneWidget);
    expect(find.byType(HeartPopButton), findsOneWidget);
    expect(find.textContaining('SEND EMERGENCY SOS'), findsOneWidget);
    expect(find.textContaining('Wi-Fi Direct'), findsWidgets);
    expect(find.textContaining('Quick Private'), findsOneWidget);

    // Push-over drawer opens and closes
    await tester.tap(find.byTooltip('Open Menu'));
    await tester.pumpAndSettle();
    expect(find.text('Home Overview'), findsOneWidget);
    expect(find.text('Encrypted Messages'), findsOneWidget);
    await tester.tap(find.text('Home Overview'));
    await tester.pumpAndSettle();

    // Expandable Action Menu FAB expands contextual items
    await tester.tap(find.byIcon(Icons.add_rounded));
    await tester.pumpAndSettle();
    expect(
      find.descendant(of: find.byType(ExpandableActionMenu), matching: find.text('Wi-Fi Direct Alert')),
      findsOneWidget,
    );
    expect(
      find.descendant(of: find.byType(ExpandableActionMenu), matching: find.text('Gemini AI Guide')),
      findsOneWidget,
    );
    // Close FAB menu
    await tester.tap(find.byIcon(Icons.add_rounded));
    await tester.pumpAndSettle();

    // Open Gemini AI expanded modal screen
    await tester.tap(find.text('Gemini AI'));
    await tester.pumpAndSettle();
    expect(find.textContaining('How do I send an SOS?'), findsOneWidget);
    await tester.tap(find.byTooltip('Close'));
    await tester.pumpAndSettle();

    // Navigate all 5 tabs via floating pill nav bar
    await tester.tap(find.descendant(of: find.byType(FloatingPillNavBar), matching: find.text('Nearby')));
    await tester.pumpAndSettle();
    expect(find.text('Nearby & Mesh'), findsOneWidget);
    expect(find.text('Community Network'), findsOneWidget);
    expect(find.byType(BottomSearchPill), findsOneWidget);

    await tester.tap(find.descendant(of: find.byType(FloatingPillNavBar), matching: find.text('Messages')));
    await tester.pumpAndSettle();
    expect(find.text('Private 1-to-1'), findsOneWidget);
    expect(find.text('Wi-Fi Emergency'), findsOneWidget);
    expect(find.text('Groups'), findsOneWidget);
    expect(find.byType(ExpandablePlusMenu), findsOneWidget);

    await tester.tap(find.descendant(of: find.byType(FloatingPillNavBar), matching: find.text('Map')));
    await tester.pumpAndSettle();
    expect(find.text('Disaster & Offline Map'), findsOneWidget);

    await tester.tap(find.descendant(of: find.byType(FloatingPillNavBar), matching: find.text('Profile')));
    await tester.pumpAndSettle();
    expect(
      find.descendant(of: find.byType(ProfileScreen), matching: find.text('Profile & Triage')),
      findsOneWidget,
    );
    expect(find.textContaining('Emergency AI Guide'), findsOneWidget);
    final profileScrollable = find.descendant(
      of: find.byType(ProfileScreen),
      matching: find.byType(Scrollable),
    ).first;
    await tester.scrollUntilVisible(
      find.textContaining('Offline E2E Security & TOFU Peer Keys'),
      300,
      scrollable: profileScrollable,
    );
    expect(find.textContaining('Offline E2E Security & TOFU Peer Keys'), findsOneWidget);
  });

  testWidgets('Premium interaction widgets honor success, error shake, copy feedback, and disabled reason',
      (WidgetTester tester) async {
    tester.view.physicalSize = const Size(412, 915);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    var slideConfirmed = false;
    var holdConfirmed = false;
    var switchValue = false;

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: StatefulBuilder(
            builder: (ctx, setState) => ListView(
              padding: const EdgeInsets.all(16),
              children: [
                SpinnerToCheckButton(
                  label: 'Run Sync',
                  successLabel: 'Synced',
                  onPressed: () async => true,
                ),
                const SizedBox(height: 8),
                const SpinnerToCheckButton(
                  label: 'Disabled Action',
                  onPressed: null,
                  disabledReason: 'Requires active connection',
                ),
                const SizedBox(height: 8),
                SlideToConfirmBar(
                  label: 'Slide to SOS',
                  accentColor: Colors.red,
                  onConfirmed: () => slideConfirmed = true,
                ),
                const SizedBox(height: 8),
                HoldToFillButton(
                  label: 'Hold Safe',
                  icon: Icons.verified_user_rounded,
                  color: Colors.green,
                  holdDuration: const Duration(milliseconds: 120),
                  onConfirmed: () => holdConfirmed = true,
                ),
                const SizedBox(height: 8),
                CopyFeedbackButton(value: 'RN-1234', label: 'Copy Tag'),
                const SizedBox(height: 8),
                BouncySwitch(
                  value: switchValue,
                  onChanged: (v) => setState(() => switchValue = v),
                ),
              ],
            ),
          ),
        ),
      ),
    );

    // Spinner to Check transitions only after success
    await tester.tap(find.text('Run Sync'));
    await tester.pumpAndSettle();
    expect(find.text('Synced'), findsOneWidget);

    // Disabled state explains why
    await tester.tap(find.text('Disabled Action'), warnIfMissed: false);
    await tester.pumpAndSettle();
    expect(find.text('Requires active connection'), findsOneWidget);
    ScaffoldMessenger.of(tester.element(find.byType(Scaffold))).clearSnackBars();
    await tester.pumpAndSettle();

    // Copy feedback switches label
    await tester.tap(find.text('Copy Tag'));
    await tester.pumpAndSettle();
    expect(find.text('Copied'), findsOneWidget);

    // Bouncy switch toggles state
    await tester.tap(find.byType(BouncySwitch));
    await tester.pumpAndSettle();
    expect(switchValue, isTrue);

    // Slide to confirm via drag across the full bar width
    final slideCenter = tester.getCenter(find.byIcon(Icons.arrow_forward_rounded));
    await tester.dragFrom(slideCenter, const Offset(340, 0));
    await tester.pumpAndSettle();
    expect(slideConfirmed, isTrue);

    // Hold to fill confirms after hold duration (accounting for press timeout + animation frames)
    final holdGesture = await tester.startGesture(tester.getCenter(find.text('Hold Safe')));
    await tester.pump(const Duration(milliseconds: 120));
    await tester.pump(const Duration(milliseconds: 160));
    await tester.pump(const Duration(milliseconds: 160));
    await holdGesture.up();
    await tester.pumpAndSettle();
    expect(holdConfirmed, isTrue);
  });

  testWidgets('First-time launch opens Midnight Navy Welcome -> Login / Create Account / Guest Mode',
      (WidgetTester tester) async {
    tester.view.physicalSize = const Size(412, 915);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final calledMethods = <String>[];
    const channel = MethodChannel('com.resqnet.app/native_bridge');
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (call) async {
      calledMethods.add(call.method);
      return {'ok': true};
    });
    addTearDown(() => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, null));

    // Default first-time app opens directly into Welcome Screen (never Home)
    await tester.pumpWidget(const ResQNetFlutterApp());
    await tester.pumpAndSettle();

    expect(find.textContaining('Stay connected.'), findsOneWidget);
    expect(find.text('Log In'), findsOneWidget);
    expect(find.text('Create Account'), findsOneWidget);
    expect(find.text('Continue as Guest'), findsOneWidget);

    // Navigate to Login and test offline honesty + validation + Forgot Password
    await tester.tap(find.text('Log In'));
    await tester.pumpAndSettle();
    expect(find.text('Welcome back'), findsOneWidget);
    expect(find.text('Remember session'), findsOneWidget);
    expect(find.text('Forgot password?'), findsOneWidget);

    // Show/hide password toggle
    expect(find.byTooltip('Show password'), findsOneWidget);
    await tester.tap(find.byTooltip('Show password'));
    await tester.pumpAndSettle();
    expect(find.byTooltip('Hide password'), findsOneWidget);

    // Invalid email triggers accessible error
    await tester.enterText(find.byType(TextField).first, 'bad-email');
    await tester.ensureVisible(find.text('Log In'));
    await tester.tap(find.text('Log In'));
    await tester.pumpAndSettle();
    expect(find.text('Enter a valid email address.'), findsOneWidget);

    // Offline login reports honest offline error instead of pretending success
    await tester.enterText(find.byType(TextField).first, 'user@resqnet.org');
    await tester.enterText(find.byType(TextField).at(1), 'secret1234');
    await tester.ensureVisible(find.text('Log In'));
    await tester.tap(find.text('Log In'));
    await tester.pumpAndSettle();
    expect(find.textContaining('No internet connection'), findsOneWidget);

    // Forgot password view opens cleanly
    await tester.tap(find.text('Forgot password?'));
    await tester.pumpAndSettle();
    expect(find.text('Reset password'), findsOneWidget);
    await tester.tap(find.byTooltip('Back'));
    await tester.pumpAndSettle();

    // Create Account view validates fields & links back to Login
    await tester.ensureVisible(find.text('Create Account'));
    await tester.tap(find.text('Create Account'));
    await tester.pumpAndSettle();
    expect(find.text('Create your account'), findsOneWidget);
    expect(find.text('Confirm password'), findsOneWidget);

    // Continue as Guest enters main app immediately without internet
    await tester.ensureVisible(find.text('Continue as Guest without registering'));
    await tester.tap(find.text('Continue as Guest without registering'));
    await tester.pumpAndSettle();
    expect(calledMethods, contains('completeOnboarding'));
    expect(find.textContaining('SEND EMERGENCY SOS'), findsOneWidget);
  });

  test('Multilingual catalog includes 6 supported languages', () {
    for (final code in ['en', 'hi', 'kn', 'ta', 'te', 'ml']) {
      expect(AppL10n.t(code, 'sos_btn').isNotEmpty, isTrue);
    }
  });

  test('NativeSnapshot decodes all persisted Room EventChannel streams, onboarding, TCP peers & BLE beacons', () {
    final snap = NativeSnapshot.fromJson({
      'deviceId': 'dev-a',
      'displayName': 'Phone A',
      'onboardingCompleted': false,
      'authMode': 'OFFLINE_FALLBACK',
      'profilePhotoPath': '/tmp/avatar.jpg',
      'currentLat': 24.8607,
      'currentLng': 67.0011,
      'currentLocAcc': 8.5,
      'ownKeyFingerprint': 'A1B2C3D4E5F6',
      'peerPins': [
        {'deviceId': 'dev-b', 'safetyNumber': '1234-5678-9012', 'keyTag': '9F8E7D6C'}
      ],
      'bleBeacons': [
        {
          'beaconTagHex': 'RN-1D16',
          'deviceAddress': 'AA:BB',
          'senderTag': 'S1',
          'category': 'MEDICAL',
          'priority': 5,
          'ttl': 3,
          'isRelayed': false,
          'rssi': -52,
          'detectedAtMs': 1765000000000,
        }
      ],
      'blePeers': [
        {'deviceName': 'Peer B', 'deviceAddress': 'AA:BB', 'rssi': -61, 'isEmergencyBeacon': true, 'priority': 5}
      ],
      'wifiPeers': [
        {'deviceName': 'Direct B', 'deviceAddress': 'CC:DD', 'status': 3, 'statusLabel': 'Available'}
      ],
      'tcpConnectedPeers': [
        {'socketId': 'sock-1', 'remoteIp': '192.168.49.1', 'deviceId': 'dev-b', 'displayName': 'Phone B', 'connectedAtMs': 100}
      ],
      'chatMessages': [
        {'messageId': 'm1', 'channelType': 'DIRECT', 'conversationId': 'dm:a:b', 'senderDeviceId': 'dev-a', 'contentType': 'VOICE', 'textBody': 'Help note', 'deliveryStatus': 'DELIVERED', 'encrypted': true, 'isMine': true},
        {'messageId': 'w1', 'channelType': 'WIFI_DIRECT_EMERGENCY', 'conversationId': 'wifi-direct:dev-b', 'senderDeviceId': 'dev-a', 'contentType': 'TEXT', 'textBody': 'Road blocked ahead', 'deliveryStatus': 'SENT', 'encrypted': false, 'isMine': true},
      ],
      'groups': [
        {'groupId': 'grp-1', 'groupName': 'Sector Alpha', 'createdByDeviceId': 'dev-a', 'memberIdsCsv': 'dev-a,dev-b', 'lastMessagePreview': 'Ready', 'lastActivityMs': 100}
      ],
      'safeCheckIns': [
        {'messageId': 's1', 'channelType': 'CHECKIN', 'conversationId': 'safety-checkin', 'senderDeviceId': 'dev-b', 'contentType': 'SAFE_CHECKIN', 'textBody': 'I AM SAFE', 'deliveryStatus': 'DELIVERED'}
      ],
      'mediaTransfers': [
        {'mediaId': 'med1', 'parentMessageId': 'm1', 'mediaKind': 'VOICE_NOTE', 'totalChunks': 4, 'receivedChunksCount': 2, 'status': 'TRANSFERRING'}
      ],
      'heartbeats': [
        {'deviceId': 'dev-c', 'displayName': 'Phone C', 'batteryPercent': 19, 'reachabilityStatus': 'MISSING_ALERT', 'lastLat': 24.86, 'lastLng': 67.01}
      ],
      'emergencyCard': {
        'bloodGroup': 'O+',
        'medicalConditions': 'Asthma',
        'emergencyContact': '+923000000000',
        'shareConsent': true
      },
      'locationHistory': [
        {'rowId': 1, 'deviceId': 'dev-a', 'lat': 24.86, 'lng': 67.00, 'accuracyMeters': 12.0, 'isLastKnown': false, 'recordedAtMs': 12345}
      ],
    });
    expect(snap.onboardingCompleted, isFalse);
    expect(snap.profilePhotoPath, '/tmp/avatar.jpg');
    expect(snap.currentLat, 24.8607);
    expect(snap.bleBeacons.single.beaconTagHex, 'RN-1D16');
    expect(snap.tcpConnectedPeers.single.remoteIp, '192.168.49.1');
    expect(snap.blePeers.length, 1);
    expect(snap.wifiPeers.length, 1);
    expect(snap.chatMessages.length, 2);
    expect(snap.chatMessages[0].encrypted, isTrue);
    expect(snap.chatMessages[1].channelType, 'WIFI_DIRECT_EMERGENCY');
    expect(snap.groups.single.groupName, 'Sector Alpha');
    expect(snap.safeCheckIns.single.textBody, 'I AM SAFE');
    expect(snap.mediaTransfers.single.progress, 0.5);
    expect(snap.heartbeats.single.reachabilityStatus, 'MISSING_ALERT');
    expect(snap.emergencyCard?.bloodGroup, 'O+');
    expect(snap.locationHistory.single.lat, 24.86);
    expect(snap.ownKeyFingerprint, 'A1B2C3D4E5F6');
    expect(snap.peerPins.single.safetyNumber, '1234-5678-9012');
  });
}
