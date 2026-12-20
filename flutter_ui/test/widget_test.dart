import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:resqnet_flutter_ui/l10n.dart';
import 'package:resqnet_flutter_ui/main.dart';
import 'package:resqnet_flutter_ui/native_bridge.dart';
import 'package:resqnet_flutter_ui/screens/onboarding_screen.dart';
import 'package:resqnet_flutter_ui/screens/profile_screen.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('ResQNet Flutter app renders 5-tab shell, 3-mode separation, and Gemini AI sheet', (WidgetTester tester) async {
    tester.view.physicalSize = const Size(412, 915);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(const ResQNetFlutterApp());
    await tester.pumpAndSettle();

    // Home screen: Mode A, Mode B, Mode C, Community Network
    expect(find.textContaining('SEND EMERGENCY SOS'), findsOneWidget);
    expect(find.textContaining('Wi-Fi Direct'), findsWidgets);
    expect(find.textContaining('Quick Private'), findsOneWidget);
    expect(find.textContaining('I Am Safe'), findsOneWidget);

    // Open Gemini AI Assistant modal sheet
    await tester.tap(find.text('Gemini AI'));
    await tester.pumpAndSettle();
    expect(find.textContaining('How do I send an SOS?'), findsOneWidget);
    // Close bottom sheet
    await tester.tapAt(const Offset(20, 20));
    await tester.pumpAndSettle();

    // Navigate all 5 tabs: Nearby, Messages, Map, Profile
    await tester.tap(find.text('Nearby'));
    await tester.pumpAndSettle();
    expect(find.text('Nearby & Mesh'), findsOneWidget);
    expect(find.text('Community Network'), findsOneWidget);

    await tester.tap(find.text('Messages'));
    await tester.pumpAndSettle();
    expect(find.text('Private 1-to-1'), findsOneWidget);
    expect(find.text('Wi-Fi Emergency'), findsOneWidget);
    expect(find.text('Groups'), findsOneWidget);

    await tester.tap(find.text('Map'));
    await tester.pumpAndSettle();
    expect(find.text('Disaster & Offline Map'), findsOneWidget);

    await tester.tap(find.text('Profile'));
    await tester.pumpAndSettle();
    expect(find.text('Profile & Triage'), findsOneWidget);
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

  testWidgets('OnboardingFlowScreen walks Welcome -> Permissions -> Offline Identity', (WidgetTester tester) async {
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

    final bridge = NativeBridgeClient();
    addTearDown(bridge.dispose);
    var completed = false;
    await tester.pumpWidget(
      MaterialApp(
        home: OnboardingFlowScreen(
          snapshot: const NativeSnapshot(onboardingCompleted: false, deviceId: 'dev-test'),
          bridge: bridge,
          onCompleted: () => completed = true,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.textContaining('Emergency help'), findsOneWidget);
    await tester.scrollUntilVisible(find.text('Get Started'), 200, scrollable: find.byType(Scrollable).last);
    await tester.tap(find.text('Get Started'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Skip to Sign In'));
    await tester.pumpAndSettle();
    expect(find.text('Your Identity'), findsOneWidget);

    await tester.scrollUntilVisible(
      find.text('Continue with Offline Emergency Identity'),
      250,
      scrollable: find.byType(Scrollable).last,
    );
    await tester.ensureVisible(find.text('Continue with Offline Emergency Identity'));
    await tester.tap(find.text('Continue with Offline Emergency Identity'));
    await tester.pumpAndSettle();
    expect(calledMethods, contains('completeOnboarding'));
    expect(completed, isTrue);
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
