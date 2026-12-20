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
  final bool isMine;
  final int hopCount;
  final int ttl;
  final bool forwardedThroughRelay;
  final String notificationState;
  final List<String> reachedDevices;
  final List<String> relayPath;

  const NativeSosReport({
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
    this.isMine = false,
    this.hopCount = 0,
    this.ttl = 4,
    this.forwardedThroughRelay = false,
    this.notificationState = 'RECEIVED',
    this.reachedDevices = const [],
    this.relayPath = const [],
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
        isMine: j['isMine'] == true,
        hopCount: (j['hopCount'] as num?)?.toInt() ?? 0,
        ttl: (j['ttl'] as num?)?.toInt() ?? 4,
        forwardedThroughRelay: j['forwardedThroughRelay'] == true,
        notificationState: j['notificationState']?.toString() ?? 'RECEIVED',
        reachedDevices: ((j['reachedDevices'] as List?) ?? const []).map((e) => e.toString()).toList(),
        relayPath: ((j['relayPath'] as List?) ?? const []).map((e) => e.toString()).toList(),
      );
}

class NativeBleBeacon {
  final String beaconTagHex;
  final String deviceAddress;
  final String senderTag;
  final String category;
  final int priority;
  final int ttl;
  final bool isRelayed;
  final int rssi;
  final int detectedAtMs;
  final String? matchedDeviceName;

  const NativeBleBeacon({
    required this.beaconTagHex,
    required this.deviceAddress,
    required this.senderTag,
    required this.category,
    required this.priority,
    required this.ttl,
    required this.isRelayed,
    required this.rssi,
    required this.detectedAtMs,
    this.matchedDeviceName,
  });

  factory NativeBleBeacon.fromJson(Map<String, dynamic> j) => NativeBleBeacon(
        beaconTagHex: j['beaconTagHex']?.toString() ?? '',
        deviceAddress: j['deviceAddress']?.toString() ?? '',
        senderTag: j['senderTag']?.toString() ?? '',
        category: j['category']?.toString() ?? 'OTHER',
        priority: (j['priority'] as num?)?.toInt() ?? 3,
        ttl: (j['ttl'] as num?)?.toInt() ?? 0,
        isRelayed: j['isRelayed'] == true,
        rssi: (j['rssi'] as num?)?.toInt() ?? -90,
        detectedAtMs: (j['detectedAtMs'] as num?)?.toInt() ?? 0,
        matchedDeviceName: j['matchedDeviceName']?.toString(),
      );
}

class NativeBlePeer {
  final String deviceName;
  final String deviceAddress;
  final int rssi;
  final int lastSeenMs;
  final bool isEmergencyBeacon;
  final String senderTag;
  final String categoryLabel;
  final int priority;
  final String beaconTagHex;

  const NativeBlePeer({
    required this.deviceName,
    required this.deviceAddress,
    required this.rssi,
    required this.lastSeenMs,
    required this.isEmergencyBeacon,
    required this.senderTag,
    required this.categoryLabel,
    required this.priority,
    required this.beaconTagHex,
  });

  factory NativeBlePeer.fromJson(Map<String, dynamic> j) => NativeBlePeer(
        deviceName: j['deviceName']?.toString() ?? 'BLE Device',
        deviceAddress: j['deviceAddress']?.toString() ?? '',
        rssi: (j['rssi'] as num?)?.toInt() ?? -90,
        lastSeenMs: (j['lastSeenMs'] as num?)?.toInt() ?? 0,
        isEmergencyBeacon: j['isEmergencyBeacon'] == true,
        senderTag: j['senderTag']?.toString() ?? '',
        categoryLabel: j['categoryLabel']?.toString() ?? '',
        priority: (j['priority'] as num?)?.toInt() ?? 0,
        beaconTagHex: j['beaconTagHex']?.toString() ?? '',
      );
}

class NativeWifiPeer {
  final String deviceName;
  final String deviceAddress;
  final int status;
  final String statusLabel;

  const NativeWifiPeer({
    required this.deviceName,
    required this.deviceAddress,
    required this.status,
    required this.statusLabel,
  });

  factory NativeWifiPeer.fromJson(Map<String, dynamic> j) => NativeWifiPeer(
        deviceName: j['deviceName']?.toString() ?? 'Wi-Fi Direct Peer',
        deviceAddress: j['deviceAddress']?.toString() ?? '',
        status: (j['status'] as num?)?.toInt() ?? -1,
        statusLabel: j['statusLabel']?.toString() ?? 'Available',
      );
}

class NativeTcpPeer {
  final String socketId;
  final String remoteIp;
  final String? deviceId;
  final String? displayName;
  final int connectedAtMs;

  const NativeTcpPeer({
    required this.socketId,
    required this.remoteIp,
    this.deviceId,
    this.displayName,
    required this.connectedAtMs,
  });

  factory NativeTcpPeer.fromJson(Map<String, dynamic> j) => NativeTcpPeer(
        socketId: j['socketId']?.toString() ?? '',
        remoteIp: j['remoteIp']?.toString() ?? '',
        deviceId: j['deviceId']?.toString(),
        displayName: j['displayName']?.toString(),
        connectedAtMs: (j['connectedAtMs'] as num?)?.toInt() ?? 0,
      );
}

class NativeChatMessage {
  final String messageId;
  final String channelType;
  final String conversationId;
  final String senderDeviceId;
  final String senderName;
  final String? recipientDeviceId;
  final String? groupId;
  final String contentType;
  final String? textBody;
  final String? mediaLocalPath;
  final String? mediaId;
  final int mediaDurationSec;
  final double? latitude;
  final double? longitude;
  final double? accuracyMeters;
  final String deliveryStatus;
  final bool encrypted;
  final bool isMine;
  final int sentAtMs;
  final bool cloudSynced;

  const NativeChatMessage({
    required this.messageId,
    required this.channelType,
    required this.conversationId,
    required this.senderDeviceId,
    required this.senderName,
    this.recipientDeviceId,
    this.groupId,
    required this.contentType,
    this.textBody,
    this.mediaLocalPath,
    this.mediaId,
    this.mediaDurationSec = 0,
    this.latitude,
    this.longitude,
    this.accuracyMeters,
    required this.deliveryStatus,
    this.encrypted = false,
    this.isMine = false,
    this.sentAtMs = 0,
    this.cloudSynced = false,
  });

  factory NativeChatMessage.fromJson(Map<String, dynamic> j) => NativeChatMessage(
        messageId: j['messageId']?.toString() ?? '',
        channelType: j['channelType']?.toString() ?? 'DIRECT',
        conversationId: j['conversationId']?.toString() ?? '',
        senderDeviceId: j['senderDeviceId']?.toString() ?? '',
        senderName: j['senderName']?.toString() ?? 'Peer',
        recipientDeviceId: j['recipientDeviceId']?.toString(),
        groupId: j['groupId']?.toString(),
        contentType: j['contentType']?.toString() ?? 'TEXT',
        textBody: j['textBody']?.toString(),
        mediaLocalPath: j['mediaLocalPath']?.toString(),
        mediaId: j['mediaId']?.toString(),
        mediaDurationSec: (j['mediaDurationSec'] as num?)?.toInt() ?? 0,
        latitude: (j['latitude'] as num?)?.toDouble(),
        longitude: (j['longitude'] as num?)?.toDouble(),
        accuracyMeters: (j['accuracyMeters'] as num?)?.toDouble(),
        deliveryStatus: j['deliveryStatus']?.toString() ?? 'QUEUED',
        encrypted: j['encrypted'] == true,
        isMine: j['isMine'] == true,
        sentAtMs: (j['sentAtMs'] as num?)?.toInt() ?? 0,
        cloudSynced: j['cloudSynced'] == true,
      );
}

class NativeEmergencyGroup {
  final String groupId;
  final String groupName;
  final String createdByDeviceId;
  final String memberIdsCsv;
  final String lastMessagePreview;
  final int lastActivityMs;

  const NativeEmergencyGroup({
    required this.groupId,
    required this.groupName,
    required this.createdByDeviceId,
    required this.memberIdsCsv,
    required this.lastMessagePreview,
    required this.lastActivityMs,
  });

  factory NativeEmergencyGroup.fromJson(Map<String, dynamic> j) => NativeEmergencyGroup(
        groupId: j['groupId']?.toString() ?? '',
        groupName: j['groupName']?.toString() ?? 'Group',
        createdByDeviceId: j['createdByDeviceId']?.toString() ?? '',
        memberIdsCsv: j['memberIdsCsv']?.toString() ?? '',
        lastMessagePreview: j['lastMessagePreview']?.toString() ?? '',
        lastActivityMs: (j['lastActivityMs'] as num?)?.toInt() ?? 0,
      );
}

class NativeMediaTransfer {
  final String mediaId;
  final String parentMessageId;
  final String mediaKind;
  final String mimeType;
  final String localPath;
  final String sha256;
  final int totalBytes;
  final int chunkSize;
  final int totalChunks;
  final int receivedChunksCount;
  final String status;
  final int updatedAtMs;

  const NativeMediaTransfer({
    required this.mediaId,
    required this.parentMessageId,
    required this.mediaKind,
    required this.mimeType,
    required this.localPath,
    required this.sha256,
    required this.totalBytes,
    required this.chunkSize,
    required this.totalChunks,
    required this.receivedChunksCount,
    required this.status,
    required this.updatedAtMs,
  });

  double get progress => totalChunks <= 0 ? 0.0 : (receivedChunksCount / totalChunks).clamp(0.0, 1.0);

  factory NativeMediaTransfer.fromJson(Map<String, dynamic> j) => NativeMediaTransfer(
        mediaId: j['mediaId']?.toString() ?? '',
        parentMessageId: j['parentMessageId']?.toString() ?? '',
        mediaKind: j['mediaKind']?.toString() ?? 'PHOTO',
        mimeType: j['mimeType']?.toString() ?? 'application/octet-stream',
        localPath: j['localPath']?.toString() ?? '',
        sha256: j['sha256']?.toString() ?? '',
        totalBytes: (j['totalBytes'] as num?)?.toInt() ?? 0,
        chunkSize: (j['chunkSize'] as num?)?.toInt() ?? 24576,
        totalChunks: (j['totalChunks'] as num?)?.toInt() ?? 0,
        receivedChunksCount: (j['receivedChunksCount'] as num?)?.toInt() ?? 0,
        status: j['status']?.toString() ?? 'PENDING',
        updatedAtMs: (j['updatedAtMs'] as num?)?.toInt() ?? 0,
      );
}

class NativeDeviceHeartbeat {
  final String deviceId;
  final String displayName;
  final String senderTag;
  final int? rssi;
  final double? lastLat;
  final double? lastLng;
  final double? accuracyMeters;
  final int? batteryPercent;
  final bool disasterModeActive;
  final String reachabilityStatus;
  final String safetyStatus;
  final int lastSeenMs;
  final int lastCommsMs;

  const NativeDeviceHeartbeat({
    required this.deviceId,
    required this.displayName,
    required this.senderTag,
    this.rssi,
    this.lastLat,
    this.lastLng,
    this.accuracyMeters,
    this.batteryPercent,
    this.disasterModeActive = false,
    required this.reachabilityStatus,
    required this.safetyStatus,
    required this.lastSeenMs,
    required this.lastCommsMs,
  });

  factory NativeDeviceHeartbeat.fromJson(Map<String, dynamic> j) => NativeDeviceHeartbeat(
        deviceId: j['deviceId']?.toString() ?? '',
        displayName: j['displayName']?.toString() ?? 'Device',
        senderTag: j['senderTag']?.toString() ?? '',
        rssi: (j['rssi'] as num?)?.toInt(),
        lastLat: (j['lastLat'] as num?)?.toDouble(),
        lastLng: (j['lastLng'] as num?)?.toDouble(),
        accuracyMeters: (j['accuracyMeters'] as num?)?.toDouble(),
        batteryPercent: (j['batteryPercent'] as num?)?.toInt(),
        disasterModeActive: j['disasterModeActive'] == true,
        reachabilityStatus: j['reachabilityStatus']?.toString() ?? 'ONLINE',
        safetyStatus: j['safetyStatus']?.toString() ?? 'UNKNOWN',
        lastSeenMs: (j['lastSeenMs'] as num?)?.toInt() ?? 0,
        lastCommsMs: (j['lastCommsMs'] as num?)?.toInt() ?? 0,
      );
}

class NativeEmergencyCard {
  final String bloodGroup;
  final String medicalConditions;
  final String emergencyContact;
  final String specialAssistance;
  final String preferredLanguage;
  final bool shareConsent;
  final int updatedAtMs;

  const NativeEmergencyCard({
    this.bloodGroup = '',
    this.medicalConditions = '',
    this.emergencyContact = '',
    this.specialAssistance = '',
    this.preferredLanguage = 'en',
    this.shareConsent = false,
    this.updatedAtMs = 0,
  });

  factory NativeEmergencyCard.fromJson(Map<String, dynamic> j) => NativeEmergencyCard(
        bloodGroup: j['bloodGroup']?.toString() ?? '',
        medicalConditions: j['medicalConditions']?.toString() ?? '',
        emergencyContact: j['emergencyContact']?.toString() ?? '',
        specialAssistance: j['specialAssistance']?.toString() ?? '',
        preferredLanguage: j['preferredLanguage']?.toString() ?? 'en',
        shareConsent: j['shareConsent'] == true,
        updatedAtMs: (j['updatedAtMs'] as num?)?.toInt() ?? 0,
      );
}

class NativeLocationEntry {
  final int rowId;
  final String deviceId;
  final double lat;
  final double lng;
  final double? accuracyMeters;
  final double? altitude;
  final bool isLastKnown;
  final int recordedAtMs;

  const NativeLocationEntry({
    required this.rowId,
    required this.deviceId,
    required this.lat,
    required this.lng,
    this.accuracyMeters,
    this.altitude,
    this.isLastKnown = false,
    required this.recordedAtMs,
  });

  factory NativeLocationEntry.fromJson(Map<String, dynamic> j) => NativeLocationEntry(
        rowId: (j['rowId'] as num?)?.toInt() ?? 0,
        deviceId: j['deviceId']?.toString() ?? '',
        lat: (j['lat'] as num?)?.toDouble() ?? 0.0,
        lng: (j['lng'] as num?)?.toDouble() ?? 0.0,
        accuracyMeters: (j['accuracyMeters'] as num?)?.toDouble(),
        altitude: (j['altitude'] as num?)?.toDouble(),
        isLastKnown: j['isLastKnown'] == true,
        recordedAtMs: (j['recordedAtMs'] as num?)?.toInt() ?? 0,
      );
}

class NativePeerPin {
  final String deviceId;
  final String safetyNumber;
  final String keyTag;

  const NativePeerPin({
    required this.deviceId,
    required this.safetyNumber,
    required this.keyTag,
  });

  factory NativePeerPin.fromJson(Map<String, dynamic> j) => NativePeerPin(
        deviceId: j['deviceId']?.toString() ?? '',
        safetyNumber: j['safetyNumber']?.toString() ?? '',
        keyTag: j['keyTag']?.toString() ?? '',
      );
}

class NativeSnapshot {
  final String deviceId;
  final String displayName;
  final String role;
  final bool onboardingCompleted;
  final bool isSignedIn;
  final bool isGuestMode;
  final bool rememberSession;
  final String authMode;
  final String cognitoEmail;
  final bool cognitoConfigured;
  final String profilePhotoPath;
  final String? authStatusMessage;
  final String lastSyncSummary;
  final bool isSyncingNow;
  final int lastPresenceRefreshMs;
  final double? currentLat;
  final double? currentLng;
  final double? currentLocAcc;
  final int currentLocAtMs;
  final bool disasterModeEnabled;
  final bool darkThemeEnabled;
  final bool autoForwardEnabled;
  final bool autoCloudSyncEnabled;
  final bool notificationsEnabled;
  final String preferredLanguage;
  final String cloudApiUrl;
  final String springBootApiUrl;
  final String ownKeyFingerprint;
  final bool isOnline;
  final bool isWifiEnabled;
  final bool isBluetoothEnabled;
  final bool isLocationServiceEnabled;
  final bool hasP2pPermissions;
  final bool hasBlePermissions;
  final bool hasLocationPermission;
  final bool hasNotificationPermission;
  final bool hasCameraPermission;
  final bool hasMicPermission;
  final bool isBatteryOptimizationIgnored;
  final bool isBleScanning;
  final bool isBleAdvertising;
  final bool isDiscovering;
  final String discoveryStatus;
  final String thisDeviceName;
  final String? lastTransportError;
  final bool isGroupFormed;
  final int tcpPeersCount;
  final int blePeersCount;
  final int bleEmergencyCount;
  final int packetsSent;
  final int packetsReceived;
  final int packetsForwarded;
  final int? deepLinkTab;
  final String? deepLinkSosId;
  final List<NativeSosReport> reports;
  final List<NativeBleBeacon> bleBeacons;
  final List<NativeBlePeer> blePeers;
  final List<NativeWifiPeer> wifiPeers;
  final List<NativeTcpPeer> tcpConnectedPeers;
  final List<NativeChatMessage> chatMessages;
  final List<NativeEmergencyGroup> groups;
  final List<NativeChatMessage> safeCheckIns;
  final List<NativeMediaTransfer> mediaTransfers;
  final List<NativeDeviceHeartbeat> heartbeats;
  final NativeEmergencyCard? emergencyCard;
  final List<NativeLocationEntry> locationHistory;
  final List<NativePeerPin> peerPins;

  const NativeSnapshot({
    this.deviceId = 'dev-local',
    this.displayName = 'ResQNet User',
    this.role = 'CITIZEN',
    this.onboardingCompleted = false,
    this.isSignedIn = false,
    this.isGuestMode = false,
    this.rememberSession = true,
    this.authMode = 'OFFLINE_FALLBACK',
    this.cognitoEmail = '',
    this.cognitoConfigured = false,
    this.profilePhotoPath = '',
    this.authStatusMessage,
    this.lastSyncSummary = 'Waiting for pending reports',
    this.isSyncingNow = false,
    this.lastPresenceRefreshMs = 0,
    this.currentLat,
    this.currentLng,
    this.currentLocAcc,
    this.currentLocAtMs = 0,
    this.disasterModeEnabled = false,
    this.darkThemeEnabled = false,
    this.autoForwardEnabled = true,
    this.autoCloudSyncEnabled = true,
    this.notificationsEnabled = true,
    this.preferredLanguage = 'en',
    this.cloudApiUrl = '',
    this.springBootApiUrl = '',
    this.ownKeyFingerprint = 'ECDH-P256',
    this.isOnline = false,
    this.isWifiEnabled = false,
    this.isBluetoothEnabled = false,
    this.isLocationServiceEnabled = false,
    this.hasP2pPermissions = false,
    this.hasBlePermissions = false,
    this.hasLocationPermission = false,
    this.hasNotificationPermission = false,
    this.hasCameraPermission = false,
    this.hasMicPermission = false,
    this.isBatteryOptimizationIgnored = true,
    this.isBleScanning = false,
    this.isBleAdvertising = false,
    this.isDiscovering = false,
    this.discoveryStatus = 'IDLE',
    this.thisDeviceName = '',
    this.lastTransportError,
    this.isGroupFormed = false,
    this.tcpPeersCount = 0,
    this.blePeersCount = 0,
    this.bleEmergencyCount = 0,
    this.packetsSent = 0,
    this.packetsReceived = 0,
    this.packetsForwarded = 0,
    this.deepLinkTab,
    this.deepLinkSosId,
    this.reports = const [],
    this.bleBeacons = const [],
    this.blePeers = const [],
    this.wifiPeers = const [],
    this.tcpConnectedPeers = const [],
    this.chatMessages = const [],
    this.groups = const [],
    this.safeCheckIns = const [],
    this.mediaTransfers = const [],
    this.heartbeats = const [],
    this.emergencyCard,
    this.locationHistory = const [],
    this.peerPins = const [],
  });

  factory NativeSnapshot.fromJson(Map<String, dynamic> j) {
    final rawReports = (j['reports'] as List?) ?? const [];
    final rawBleBeacons = (j['bleBeacons'] as List?) ?? const [];
    final rawBlePeers = (j['blePeers'] as List?) ?? const [];
    final rawWifiPeers = (j['wifiPeers'] as List?) ?? const [];
    final rawTcpPeers = (j['tcpConnectedPeers'] as List?) ?? const [];
    final rawChats = (j['chatMessages'] as List?) ?? const [];
    final rawGroups = (j['groups'] as List?) ?? const [];
    final rawCheckIns = (j['safeCheckIns'] as List?) ?? const [];
    final rawMedia = (j['mediaTransfers'] as List?) ?? const [];
    final rawHeartbeats = (j['heartbeats'] as List?) ?? const [];
    final rawCard = j['emergencyCard'];
    final rawLocs = (j['locationHistory'] as List?) ?? const [];
    final rawPins = (j['peerPins'] as List?) ?? const [];
    return NativeSnapshot(
      deviceId: j['deviceId']?.toString() ?? 'dev-local',
      displayName: j['displayName']?.toString() ?? 'ResQNet User',
      role: j['role']?.toString() ?? 'CITIZEN',
      onboardingCompleted: j['onboardingCompleted'] != false,
      isSignedIn: j['isSignedIn'] == true,
      isGuestMode: j['isGuestMode'] == true,
      rememberSession: j['rememberSession'] != false,
      authMode: j['authMode']?.toString() ?? 'OFFLINE_FALLBACK',
      cognitoEmail: j['cognitoEmail']?.toString() ?? '',
      cognitoConfigured: j['cognitoConfigured'] == true,
      profilePhotoPath: j['profilePhotoPath']?.toString() ?? '',
      authStatusMessage: j['authStatusMessage']?.toString(),
      lastSyncSummary: j['lastSyncSummary']?.toString() ?? 'Waiting for pending reports',
      isSyncingNow: j['isSyncingNow'] == true,
      lastPresenceRefreshMs: (j['lastPresenceRefreshMs'] as num?)?.toInt() ?? 0,
      currentLat: (j['currentLat'] as num?)?.toDouble(),
      currentLng: (j['currentLng'] as num?)?.toDouble(),
      currentLocAcc: (j['currentLocAcc'] as num?)?.toDouble(),
      currentLocAtMs: (j['currentLocAtMs'] as num?)?.toInt() ?? 0,
      disasterModeEnabled: j['disasterModeEnabled'] == true,
      darkThemeEnabled: j['darkThemeEnabled'] == true,
      autoForwardEnabled: j['autoForwardEnabled'] != false,
      autoCloudSyncEnabled: j['autoCloudSyncEnabled'] != false,
      notificationsEnabled: j['notificationsEnabled'] != false,
      preferredLanguage: j['preferredLanguage']?.toString() ?? 'en',
      cloudApiUrl: j['cloudApiUrl']?.toString() ?? '',
      springBootApiUrl: j['springBootApiUrl']?.toString() ?? '',
      ownKeyFingerprint: j['ownKeyFingerprint']?.toString() ?? 'ECDH-P256',
      isOnline: j['isOnline'] == true,
      isWifiEnabled: j['isWifiEnabled'] == true,
      isBluetoothEnabled: j['isBluetoothEnabled'] == true,
      isLocationServiceEnabled: j['isLocationServiceEnabled'] == true,
      hasP2pPermissions: j['hasP2pPermissions'] == true,
      hasBlePermissions: j['hasBlePermissions'] == true,
      hasLocationPermission: j['hasLocationPermission'] == true,
      hasNotificationPermission: j['hasNotificationPermission'] == true,
      hasCameraPermission: j['hasCameraPermission'] == true,
      hasMicPermission: j['hasMicPermission'] == true,
      isBatteryOptimizationIgnored: j['isBatteryOptimizationIgnored'] != false,
      isBleScanning: j['isBleScanning'] == true,
      isBleAdvertising: j['isBleAdvertising'] == true,
      isDiscovering: j['isDiscovering'] == true,
      discoveryStatus: j['discoveryStatus']?.toString() ?? 'IDLE',
      thisDeviceName: j['thisDeviceName']?.toString() ?? '',
      lastTransportError: j['lastTransportError']?.toString(),
      isGroupFormed: j['isGroupFormed'] == true,
      tcpPeersCount: (j['tcpPeersCount'] as num?)?.toInt() ?? 0,
      blePeersCount: (j['blePeersCount'] as num?)?.toInt() ?? 0,
      bleEmergencyCount: (j['bleEmergencyCount'] as num?)?.toInt() ?? 0,
      packetsSent: (j['packetsSent'] as num?)?.toInt() ?? 0,
      packetsReceived: (j['packetsReceived'] as num?)?.toInt() ?? 0,
      packetsForwarded: (j['packetsForwarded'] as num?)?.toInt() ?? 0,
      deepLinkTab: (j['deepLinkTab'] as num?)?.toInt(),
      deepLinkSosId: j['deepLinkSosId']?.toString(),
      reports: rawReports.whereType<Map>().map((e) => NativeSosReport.fromJson(Map<String, dynamic>.from(e))).toList(),
      bleBeacons: rawBleBeacons.whereType<Map>().map((e) => NativeBleBeacon.fromJson(Map<String, dynamic>.from(e))).toList(),
      blePeers: rawBlePeers.whereType<Map>().map((e) => NativeBlePeer.fromJson(Map<String, dynamic>.from(e))).toList(),
      wifiPeers: rawWifiPeers.whereType<Map>().map((e) => NativeWifiPeer.fromJson(Map<String, dynamic>.from(e))).toList(),
      tcpConnectedPeers: rawTcpPeers.whereType<Map>().map((e) => NativeTcpPeer.fromJson(Map<String, dynamic>.from(e))).toList(),
      chatMessages: rawChats.whereType<Map>().map((e) => NativeChatMessage.fromJson(Map<String, dynamic>.from(e))).toList(),
      groups: rawGroups.whereType<Map>().map((e) => NativeEmergencyGroup.fromJson(Map<String, dynamic>.from(e))).toList(),
      safeCheckIns: rawCheckIns.whereType<Map>().map((e) => NativeChatMessage.fromJson(Map<String, dynamic>.from(e))).toList(),
      mediaTransfers: rawMedia.whereType<Map>().map((e) => NativeMediaTransfer.fromJson(Map<String, dynamic>.from(e))).toList(),
      heartbeats: rawHeartbeats.whereType<Map>().map((e) => NativeDeviceHeartbeat.fromJson(Map<String, dynamic>.from(e))).toList(),
      emergencyCard: rawCard is Map ? NativeEmergencyCard.fromJson(Map<String, dynamic>.from(rawCard)) : null,
      locationHistory: rawLocs.whereType<Map>().map((e) => NativeLocationEntry.fromJson(Map<String, dynamic>.from(e))).toList(),
      peerPins: rawPins.whereType<Map>().map((e) => NativePeerPin.fromJson(Map<String, dynamic>.from(e))).toList(),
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

  Future<Map<String, dynamic>> sendWifiDirectEmergency({
    String? recipientId,
    required String text,
    bool includeLocation = true,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('sendWifiDirectEmergency', {
        'recipientId': recipientId,
        'text': text,
        'includeLocation': includeLocation,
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
    String? photoUri,
    bool shareLocation = false,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('sendDirectMessage', {
        'recipientId': recipientId,
        'text': text,
        'voicePath': voicePath,
        'voiceDurationSec': voiceDurationSec,
        'photoUri': photoUri,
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
    String? photoUri,
    bool shareLocation = false,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('sendGroupMessage', {
        'groupId': groupId,
        'groupName': groupName,
        'text': text,
        'voicePath': voicePath,
        'voiceDurationSec': voiceDurationSec,
        'photoUri': photoUri,
        'shareLocation': shareLocation,
      });
      return Map<String, dynamic>.from(res ?? {'ok': true});
    } catch (_) {
      return {'ok': false};
    }
  }

  Future<void> markConversationRead(String conversationId) async {
    try {
      await _method.invokeMethod('markConversationRead', {'conversationId': conversationId});
    } catch (_) {}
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

  Future<double> getRecordingAmplitude() async {
    try {
      final v = await _method.invokeMethod<double>('getRecordingAmplitude');
      return v ?? 0.25;
    } catch (_) {
      return 0.25;
    }
  }

  Future<void> playVoiceNote(String path) async {
    try {
      await _method.invokeMethod('playVoiceNote', {'path': path});
    } catch (_) {}
  }

  Future<bool> pauseVoiceNote() async {
    try {
      return (await _method.invokeMethod<bool>('pauseVoiceNote')) ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<bool> resumeVoiceNote() async {
    try {
      return (await _method.invokeMethod<bool>('resumeVoiceNote')) ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<void> stopVoiceNote() async {
    try {
      await _method.invokeMethod('stopVoiceNote');
    } catch (_) {}
  }

  Future<Map<String, dynamic>> getAudioStatus() async {
    try {
      final res = await _method.invokeMethod<Map>('getAudioStatus');
      return Map<String, dynamic>.from(res ?? {});
    } catch (_) {
      return {};
    }
  }

  Future<Map<String, dynamic>> transcribeVoiceNote(String path, String language) async {
    try {
      final res = await _method.invokeMethod<Map>('transcribeVoiceNote', {'path': path, 'language': language});
      return Map<String, dynamic>.from(res ?? {'ok': false});
    } catch (_) {
      return {'ok': false, 'note': 'Transcription bridge unavailable'};
    }
  }

  Future<Map<String, dynamic>> capturePhoto() async {
    try {
      final res = await _method.invokeMethod<Map>('capturePhoto');
      return Map<String, dynamic>.from(res ?? {'ok': false});
    } catch (e) {
      return {'ok': false, 'error': e.toString()};
    }
  }

  Future<Map<String, dynamic>> pickPhoto() async {
    try {
      final res = await _method.invokeMethod<Map>('pickPhoto');
      return Map<String, dynamic>.from(res ?? {'ok': false});
    } catch (e) {
      return {'ok': false, 'error': e.toString()};
    }
  }

  Future<void> completeOnboarding({String? displayName, bool asGuest = true}) async {
    try {
      await _method.invokeMethod('completeOnboarding', {
        'displayName': displayName,
        'asGuest': asGuest,
      });
    } catch (_) {}
  }

  Future<void> saveProfilePhoto(String path) async {
    try {
      await _method.invokeMethod('saveProfilePhoto', {'path': path});
    } catch (_) {}
  }

  Future<void> updateProfileQuick({
    required String displayName,
    required String role,
    required bool autoForward,
    required int ttl,
    required bool autoCloudSync,
    required bool bleEnabled,
    required bool notificationsEnabled,
  }) async {
    try {
      await _method.invokeMethod('updateProfileQuick', {
        'displayName': displayName,
        'role': role,
        'autoForward': autoForward,
        'ttl': ttl,
        'autoCloudSync': autoCloudSync,
        'bleEnabled': bleEnabled,
        'notificationsEnabled': notificationsEnabled,
      });
    } catch (_) {}
  }

  Future<Map<String, dynamic>> signUpCognito(
    String email,
    String password, {
    String? fullName,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('signUpCognito', {
        'email': email,
        'password': password,
        'fullName': fullName,
      });
      return Map<String, dynamic>.from(
        res ?? {'ok': false, 'error': 'Cloud authentication bridge unavailable.'},
      );
    } catch (e) {
      return {'ok': false, 'error': 'Cloud registration unavailable offline: $e'};
    }
  }

  Future<Map<String, dynamic>> confirmCognito(String email, String code) async {
    try {
      final res = await _method.invokeMethod<Map>('confirmCognito', {
        'email': email,
        'code': code,
      });
      return Map<String, dynamic>.from(
        res ?? {'ok': false, 'error': 'Verification bridge unavailable.'},
      );
    } catch (e) {
      return {'ok': false, 'error': 'Verification failed: $e'};
    }
  }

  Future<Map<String, dynamic>> signInCognito(
    String email,
    String password, {
    bool rememberSession = true,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('signInCognito', {
        'email': email,
        'password': password,
        'rememberSession': rememberSession,
      });
      return Map<String, dynamic>.from(
        res ?? {'ok': false, 'error': 'Cloud sign-in requires an active internet connection.'},
      );
    } catch (e) {
      return {'ok': false, 'error': 'Sign in failed offline: $e'};
    }
  }

  Future<Map<String, dynamic>> forgotPasswordCognito(String email) async {
    try {
      final res = await _method.invokeMethod<Map>('forgotPasswordCognito', {'email': email});
      return Map<String, dynamic>.from(
        res ?? {'ok': false, 'error': 'Password reset requires internet connection.'},
      );
    } catch (e) {
      return {'ok': false, 'error': 'Reset request unavailable offline: $e'};
    }
  }

  Future<Map<String, dynamic>> confirmForgotPasswordCognito(
    String email,
    String code,
    String newPassword,
  ) async {
    try {
      final res = await _method.invokeMethod<Map>('confirmForgotPasswordCognito', {
        'email': email,
        'code': code,
        'newPassword': newPassword,
      });
      return Map<String, dynamic>.from(
        res ?? {'ok': false, 'error': 'Password reset unavailable offline.'},
      );
    } catch (e) {
      return {'ok': false, 'error': 'Password update failed: $e'};
    }
  }

  Future<void> signOutCognito() async {
    try {
      await _method.invokeMethod('signOutCognito');
    } catch (_) {}
  }

  Future<bool> requestAllConnectivityPermissions() async {
    try {
      return (await _method.invokeMethod<bool>('requestAllConnectivityPermissions')) ?? false;
    } catch (_) {
      return false;
    }
  }

  Future<void> openWifiSettings() async {
    try {
      await _method.invokeMethod('openWifiSettings');
    } catch (_) {}
  }

  Future<void> openBluetoothSettings() async {
    try {
      await _method.invokeMethod('openBluetoothSettings');
    } catch (_) {}
  }

  Future<void> openLocationSettings() async {
    try {
      await _method.invokeMethod('openLocationSettings');
    } catch (_) {}
  }

  Future<void> openBatterySettings() async {
    try {
      await _method.invokeMethod('openBatterySettings');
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
        'provider': 'Offline Verified Guidance (Live AI unavailable)',
        'output': 'Stay calm, conserve device battery, and keep ResQNet Bluetooth + Wi-Fi enabled.',
      };
    }
  }

  Future<void> discoverPeers() async {
    try {
      await _method.invokeMethod('discoverPeers');
    } catch (_) {}
  }

  Future<void> connectToPeer(String address) async {
    try {
      await _method.invokeMethod('connectToPeer', {'address': address});
    } catch (_) {}
  }

  Future<void> disconnectPeer() async {
    try {
      await _method.invokeMethod('disconnectPeer');
    } catch (_) {}
  }

  Future<Map<String, dynamic>> refreshLocationNow() async {
    try {
      final res = await _method.invokeMethod<Map>('refreshLocationNow');
      return Map<String, dynamic>.from(res ?? {'ok': false});
    } catch (_) {
      return {'ok': false};
    }
  }

  Future<void> refreshPresenceNow() async {
    try {
      await _method.invokeMethod('refreshPresenceNow');
    } catch (_) {}
  }

  Future<void> syncCloudNow() async {
    try {
      await _method.invokeMethod('syncCloudNow');
    } catch (_) {}
  }

  Future<void> setSpringBootApiUrl(String url) async {
    try {
      await _method.invokeMethod('setSpringBootApiUrl', {'url': url});
    } catch (_) {}
  }

  Future<void> clearPeerPin(String peerDeviceId) async {
    try {
      await _method.invokeMethod('clearPeerPin', {'peerDeviceId': peerDeviceId});
    } catch (_) {}
  }

  Future<void> consumeDeepLink() async {
    try {
      await _method.invokeMethod('consumeDeepLink');
    } catch (_) {}
  }

  Future<List<Map<String, dynamic>>> listOfflineMapRegions() async {
    try {
      final res = await _method.invokeMethod<List>('listOfflineMapRegions');
      return (res ?? const []).whereType<Map>().map((e) => Map<String, dynamic>.from(e)).toList();
    } catch (_) {
      return const [];
    }
  }

  Future<Uint8List?> getMbTilesTile({String? regionId, required int z, required int x, required int y}) async {
    try {
      return await _method.invokeMethod<Uint8List>('getMbTilesTile', {
        'regionId': regionId,
        'z': z,
        'x': x,
        'y': y,
      });
    } catch (_) {
      return null;
    }
  }

  Future<Map<String, dynamic>> downloadOfflineMapRegion({
    required String name,
    required double minLat,
    required double minLng,
    required double maxLat,
    required double maxLng,
    int minZoom = 13,
    int maxZoom = 14,
  }) async {
    try {
      final res = await _method.invokeMethod<Map>('downloadOfflineMapRegion', {
        'name': name,
        'minLat': minLat,
        'minLng': minLng,
        'maxLat': maxLat,
        'maxLng': maxLng,
        'minZoom': minZoom,
        'maxZoom': maxZoom,
      });
      return Map<String, dynamic>.from(res ?? {'ok': false});
    } catch (e) {
      return {'ok': false, 'error': e.toString()};
    }
  }

  Future<Map<String, dynamic>> seedOfflineMapDemoPack({required double lat, required double lng}) async {
    try {
      final res = await _method.invokeMethod<Map>('seedOfflineMapDemoPack', {
        'lat': lat,
        'lng': lng,
      });
      return Map<String, dynamic>.from(res ?? {'ok': false});
    } catch (e) {
      return {'ok': false, 'error': e.toString()};
    }
  }

  Future<void> switchToComposeUi() async {
    try {
      await _method.invokeMethod('switchToComposeUi');
    } catch (_) {}
  }
}
