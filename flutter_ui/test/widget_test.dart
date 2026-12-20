import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:resqnet_flutter_ui/l10n.dart';
import 'package:resqnet_flutter_ui/main.dart';
import 'package:resqnet_flutter_ui/native_bridge.dart';

void main() {
  testWidgets('ResQNet Flutter app renders SOS, Check-in, Disaster Mode and all 5 tabs', (WidgetTester tester) async {
    await tester.pumpWidget(const ResQNetFlutterApp());
    await tester.pumpAndSettle();

    expect(find.textContaining('SEND EMERGENCY SOS'), findsOneWidget);
    expect(find.textContaining('I AM SAFE'), findsOneWidget);
    expect(find.textContaining('Disaster Mode'), findsOneWidget);

    await tester.tap(find.text('Connect'));
    await tester.pumpAndSettle();
    expect(find.textContaining('1-to-1 Private Chat'), findsOneWidget);

    await tester.tap(find.text('Map'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Offline Disaster Map'), findsOneWidget);

    await tester.tap(find.text('Profile'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Emergency AI Guide'), findsOneWidget);
    expect(find.textContaining('Offline E2E Security & TOFU Peer Keys'), findsOneWidget);
  });

  test('Multilingual catalog includes 6 supported languages', () {
    for (final code in ['en', 'hi', 'kn', 'ta', 'te', 'ml']) {
      expect(AppL10n.t(code, 'sos_btn').isNotEmpty, isTrue);
    }
  });

  test('NativeSnapshot decodes all persisted Room EventChannel streams and TOFU peer pins', () {
    final snap = NativeSnapshot.fromJson({
      'deviceId': 'dev-a',
      'displayName': 'Phone A',
      'ownKeyFingerprint': 'A1B2C3D4E5F6',
      'peerPins': [
        {'deviceId': 'dev-b', 'safetyNumber': '1234-5678-9012', 'keyTag': '9F8E7D6C'}
      ],
      'blePeers': [
        {'deviceName': 'Peer B', 'deviceAddress': 'AA:BB', 'rssi': -61, 'isEmergencyBeacon': true, 'priority': 5}
      ],
      'wifiPeers': [
        {'deviceName': 'Direct B', 'deviceAddress': 'CC:DD', 'status': 3, 'statusLabel': 'Available'}
      ],
      'chatMessages': [
        {'messageId': 'm1', 'channelType': 'DIRECT', 'conversationId': 'dm:a:b', 'senderDeviceId': 'dev-a', 'contentType': 'VOICE', 'textBody': 'Help note', 'deliveryStatus': 'DELIVERED', 'encrypted': true, 'isMine': true}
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
    expect(snap.blePeers.length, 1);
    expect(snap.wifiPeers.length, 1);
    expect(snap.chatMessages.single.encrypted, isTrue);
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
