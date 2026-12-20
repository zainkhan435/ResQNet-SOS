import 'dart:async';
import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

class NativeSosReport {
  final String id;
  final String originDeviceId;
  final String senderName;
  final String category;
  final int priority;
  final String description;
  final int peopleCount;
  final int injuredCount;
  final String localStatus;
  final String ackStatus;
  final String cloudStatus;
  final int createdAtMs;
  final double? lat;
  final double? lng;
  final double? accuracy;
  final String? voiceNoteUri;
  final String? localAttachmentUri;
  final String? claimedByResponderName;
  final String? responderClaimStatus;

  NativeSosReport({
    required this.id,
    required this.originDeviceId,
    required this.senderName,
    required this.category,
    required this.priority,
    required this.description,
    required this.peopleCount,
    required this.injuredCount,
    required this.localStatus,
    required this.ackStatus,
    required this.cloudStatus,
    required this.createdAtMs,
    this.lat,
    this.lng,
    this.accuracy,
    this.voiceNoteUri,
    this.localAttachmentUri,
    this.claimedByResponderName,
    this.responderClaimStatus,
  });

  factory NativeSosReport.fromJson(Map<String, dynamic> j) => NativeSosReport(
        id: j['id']?.toString() ?? '',
        originDeviceId: j['originDeviceId']?.toString() ?? '',
        senderName: j['senderName']?.toString() ?? 'Peer',
        category: j['category']?.toString() ?? 'OTHER',
        priority: (j['priority'] as num?)?.toInt() ?? 3,
        description: j['description']?.toString() ?? '',
        peopleCount: (j['peopleCount'] as num?)?.toInt() ?? 1,
        injuredCount: (j['injuredCount'] as num?)?.toInt() ?? 0,
        localStatus: j['localStatus']?.toString() ?? 'CREATED',
        ackStatus: j['ackStatus']?.toString() ?? 'NONE',
        cloudStatus: j['cloudStatus']?.toString() ?? 'PENDING',
        createdAtMs: (j['createdAtMs'] as num?)?.toInt() ?? 0,
        lat: (j['lat'] as num?)?.toDouble(),
        lng: (j['lng'] as num?)?.toDouble(),
        accuracy: (j['accuracy'] as num?)?.toDouble(),
        voiceNoteUri: j['voiceNoteUri']?.toString(),
        localAttachmentUri: j['localAttachmentUri']?.toString(),
        claimedByResponderName: j['claimedByResponderName']?.toString(),
        responderClaimStatus: j['responderClaimStatus']?.toString(),
      );
}

class NativeSnapshot {
  final String deviceId;
  final String displayName;
  final String role;
  final bool disasterModeEnabled;
  final bool darkThemeEnabled;
  final String preferredLanguage;
  final String cloudApiUrl;
  final String springBootApiUrl;
  final bool isOnline;
  final bool isWifiEnabled;
  final bool isBluetoothEnabled;
  final bool isBleScanning;
  final bool isBleAdvertising;
  final bool isGroupFormed;
  final int tcpPeersCount;
  final int blePeersCount;
  final int bleEmergencyCount;
  final List<NativeSosReport> reports;

  const NativeSnapshot({
    this.deviceId = 'dev-local',
    this.displayName = 'ResQNet Unit',
    this.role = 'CITIZEN',
    this.disasterModeEnabled = false,
    this.darkThemeEnabled = false,
    this.preferredLanguage = 'en',
    this.cloudApiUrl = '',
    this.springBootApiUrl = '',
    this.isOnline = false,
    this.isWifiEnabled = false,
    this.isBluetoothEnabled = false,
    this.isBleScanning = false,
    this.isBleAdvertising = false,
    this.isGroupFormed = false,
    this.tcpPeersCount = 0,
    this.blePeersCount = 0,
    this.bleEmergencyCount = 0,
    this.reports = const [],
  });

  factory NativeSnapshot.fromJson(Map<String, dynamic> j) {
    final rawReports = (j['reports'] as List?) ?? const [];
    return NativeSnapshot(
      deviceId: j['deviceId']?.toString() ?? 'dev-local',
      displayName: j['displayName']?.toString() ?? 'ResQNet Unit',
      role: j['role']?.toString() ?? 'CITIZEN',
      disasterModeEnabled: j['disasterModeEnabled'] == true,
      darkThemeEnabled: j['darkThemeEnabled'] == true,
      preferredLanguage: j['preferredLanguage']?.toString() ?? 'en',
      cloudApiUrl: j['cloudApiUrl']?.toString() ?? '',
      springBootApiUrl: j['springBootApiUrl']?.toString() ?? '',
      isOnline: j['isOnline'] == true,
      isWifiEnabled: j['isWifiEnabled'] == true,
      isBluetoothEnabled: j['isBluetoothEnabled'] == true,
      isBleScanning: j['isBleScanning'] == true,
      isBleAdvertising: j['isBleAdvertising'] == true,
      isGroupFormed: j['isGroupFormed'] == true,
      tcpPeersCount: (j['tcpPeersCount'] as num?)?.toInt() ?? 0,
      blePeersCount: (j['blePeersCount'] as num?)?.toInt() ?? 0,
      bleEmergencyCount: (j['bleEmergencyCount'] as num?)?.toInt() ?? 0,
      reports: rawReports
          .whereType<Map>()
          .map((e) => NativeSosReport.fromJson(Map<String, dynamic>.from(e)))
          .toList(),
    );
  }
}

class NativeBridgeClient {
  static const _method = MethodChannel('com.resqnet.app/native_bridge');
  static const _events = EventChannel('com.resqnet.app/native_events');

  final ValueNotifier<NativeSnapshot> state = ValueNotifier(const NativeSnapshot());
  StreamSubscription? _sub;

  void startListening() {
    _sub?.cancel();
    try {
      _sub = _events.receiveBroadcastStream().listen(
        (dynamic event) {
          if (event is String) {
            final parsed = jsonDecode(event) as Map<String, dynamic>;
            state.value = NativeSnapshot.fromJson(parsed);
          }
        },
        onError: (_) {},
      );
      _method.invokeMethod('getSnapshot');
    } catch (_) {
      // Allows standalone Flutter widget tests without active native host
    }
  }

  void dispose() {
    _sub?.cancel();
    state.dispose();
  }

  Future<Map<String, dynamic>> submitSos({
    required String category,
    required String description,
    required int peopleCount,
    required int injuredCount,
    int? priority,
    bool includeLocation = true,
    String? voicePath,
    int voiceDurationSec = 0,
    String? photoUri,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('submitSos', {
        'category': category,
        'description': description,
        'peopleCount': peopleCount,
        'injuredCount': injuredCount,
        'priority': priority,
        'includeLocation': includeLocation,
        'voicePath': voicePath,
        'voiceDurationSec': voiceDurationSec,
        'photoUri': photoUri,
      });
      return Map<String, dynamic>.from(res ?? {'ok': true});
    } catch (e) {
      return {'ok': false, 'error': e.toString()};
    }
  }

  Future<Map<String, dynamic>> sendDirectMessage({
    required String recipientId,
    String? text,
    String? voicePath,
    int voiceDurationSec = 0,
    bool shareLocation = false,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('sendDirectMessage', {
        'recipientId': recipientId,
        'text': text,
        'voicePath': voicePath,
        'voiceDurationSec': voiceDurationSec,
        'shareLocation': shareLocation,
      });
      return Map<String, dynamic>.from(res ?? {'ok': true});
    } catch (_) {
      return {'ok': false};
    }
  }

  Future<Map<String, dynamic>> sendGroupMessage({
    required String groupId,
    required String groupName,
    String? text,
    String? voicePath,
    int voiceDurationSec = 0,
    bool shareLocation = false,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('sendGroupMessage', {
        'groupId': groupId,
        'groupName': groupName,
        'text': text,
        'voicePath': voicePath,
        'voiceDurationSec': voiceDurationSec,
        'shareLocation': shareLocation,
      });
      return Map<String, dynamic>.from(res ?? {'ok': true});
    } catch (_) {
      return {'ok': false};
    }
  }

  Future<void> sendSafeCheckIn(String note) async {
    try {
      await _method.invokeMethod('sendSafeCheckIn', {'note': note});
    } catch (_) {}
  }

  Future<void> markSosReadAndSilence(String sosId) async {
    try {
      await _method.invokeMethod('markSosReadAndSilence', {'sosId': sosId});
    } catch (_) {}
  }

  Future<void> acknowledgeSos(String sosId, String? note) async {
    try {
      await _method.invokeMethod('acknowledgeSos', {'sosId': sosId, 'note': note});
    } catch (_) {}
  }

  Future<void> resolveSos(String sosId, String? note) async {
    try {
      await _method.invokeMethod('resolveSos', {'sosId': sosId, 'note': note});
    } catch (_) {}
  }

  Future<void> claimSos(String sosId, String status) async {
    try {
      await _method.invokeMethod('claimSos', {'sosId': sosId, 'status': status});
    } catch (_) {}
  }

  Future<Map<String, dynamic>> startVoiceRecording() async {
    try {
      final res = await _method.invokeMethod<Map>('startVoiceRecording');
      return Map<String, dynamic>.from(res ?? {});
    } catch (e) {
      return {'ok': false, 'error': e.toString()};
    }
  }

  Future<Map<String, dynamic>> stopVoiceRecording() async {
    try {
      final res = await _method.invokeMethod<Map>('stopVoiceRecording');
      return Map<String, dynamic>.from(res ?? {});
    } catch (e) {
      return {'ok': false, 'error': e.toString()};
    }
  }

  Future<void> playVoiceNote(String path) async {
    try {
      await _method.invokeMethod('playVoiceNote', {'path': path});
    } catch (_) {}
  }

  Future<void> setDisasterMode(bool enabled) async {
    try {
      await _method.invokeMethod('setDisasterMode', {'enabled': enabled});
    } catch (_) {}
  }

  Future<void> setPreferredLanguage(String lang) async {
    try {
      await _method.invokeMethod('setPreferredLanguage', {'lang': lang});
    } catch (_) {}
  }

  Future<void> setDarkTheme(bool dark) async {
    try {
      await _method.invokeMethod('setDarkTheme', {'dark': dark});
    } catch (_) {}
  }

  Future<void> setRole(String role) async {
    try {
      await _method.invokeMethod('setRole', {'role': role});
    } catch (_) {}
  }

  Future<void> saveEmergencyCard({
    required String bloodGroup,
    required String medicalConditions,
    required String emergencyContact,
    required String specialAssistance,
    required String preferredLanguage,
    required bool shareConsent,
  }) async {
    try {
      await _method.invokeMethod('saveEmergencyCard', {
        'bloodGroup': bloodGroup,
        'medicalConditions': medicalConditions,
        'emergencyContact': emergencyContact,
        'specialAssistance': specialAssistance,
        'preferredLanguage': preferredLanguage,
        'shareConsent': shareConsent,
      });
    } catch (_) {}
  }

  Future<Map<String, dynamic>> askAi({
    required String task,
    required String text,
    required String targetLanguage,
    String provider = 'GEMINI',
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('askAiAssistant', {
        'task': task,
        'text': text,
        'targetLanguage': targetLanguage,
        'provider': provider,
      });
      return Map<String, dynamic>.from(res ?? {});
    } catch (e) {
      return {
        'ok': true,
        'provider': 'Offline Safety Knowledge Base',
        'output': 'Stay calm, conserve device battery, and keep ResQNet BLE + Wi-Fi enabled.',
      };
    }
  }

  Future<void> discoverPeers() async {
    try {
      await _method.invokeMethod('discoverPeers');
    } catch (_) {}
  }

  Future<void> syncCloudNow() async {
    try {
      await _method.invokeMethod('syncCloudNow');
    } catch (_) {}
  }

  Future<void> switchToComposeUi() async {
    try {
      await _method.invokeMethod('switchToComposeUi');
    } catch (_) {}
  }
}
