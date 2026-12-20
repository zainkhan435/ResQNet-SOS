import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';
import 'dart:ui' as ui;
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';
import '../native_bridge.dart';

class DisasterMapScreen extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient? bridge;

  const DisasterMapScreen({super.key, required this.snapshot, this.bridge});

  @override
  State<DisasterMapScreen> createState() => _DisasterMapScreenState();
}

class _DisasterMapScreenState extends State<DisasterMapScreen> {
  bool _showMissingZone = true;
  bool _downloading = false;
  List<Map<String, dynamic>> _regions = const [];
  int _tileGeneration = 0;

  @override
  void initState() {
    super.initState();
    _refreshRegions();
  }

  Future<void> _refreshRegions() async {
    final b = widget.bridge;
    if (b == null) return;
    final list = await b.listOfflineMapRegions();
    if (!mounted) return;
    setState(() {
      _regions = list;
      _tileGeneration++;
    });
  }

  Future<void> _downloadAroundCenter(LatLng center) async {
    final b = widget.bridge;
    if (b == null) return;
    setState(() => _downloading = true);
    final res = await b.downloadOfflineMapRegion(
      name: 'Sector ${center.latitude.toStringAsFixed(2)},${center.longitude.toStringAsFixed(2)}',
      minLat: center.latitude - 0.025,
      minLng: center.longitude - 0.025,
      maxLat: center.latitude + 0.025,
      maxLng: center.longitude + 0.025,
      minZoom: 13,
      maxZoom: 14,
    );
    if (!mounted) return;
    setState(() => _downloading = false);
    if (res['ok'] == true) {
      await _refreshRegions();
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Saved MBTiles pack "${res['name']}" (${res['tileCount']} tiles).')),
      );
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('MBTiles download unavailable: ${res['error'] ?? 'offline'}')),
      );
    }
  }

  Future<void> _seedLocalGrid(LatLng center) async {
    final b = widget.bridge;
    if (b == null) return;
    final res = await b.seedOfflineMapDemoPack(lat: center.latitude, lng: center.longitude);
    if (!mounted) return;
    if (res['ok'] == true) {
      await _refreshRegions();
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Seeded local offline grid MBTiles (${res['tileCount']} tiles).')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final baseCenter = widget.snapshot.reports.where((r) => r.lat != null && r.lng != null).isNotEmpty
        ? LatLng(
            widget.snapshot.reports.firstWhere((r) => r.lat != null).lat!,
            widget.snapshot.reports.firstWhere((r) => r.lng != null).lng!,
          )
        : (widget.snapshot.locationHistory.isNotEmpty
            ? LatLng(widget.snapshot.locationHistory.first.lat, widget.snapshot.locationHistory.first.lng)
            : const LatLng(24.8607, 67.0011));

    final markers = <Marker>[
      _zoneMarker(const LatLng(24.8615, 67.0099), Icons.night_shelter, Colors.teal, 'Relief Camp Alpha'),
      _zoneMarker(const LatLng(24.8542, 67.0168), Icons.local_hospital, Colors.blue, 'Emergency Trauma Center'),
      _zoneMarker(const LatLng(24.8721, 67.0241), Icons.verified_user, Colors.green, 'Safe Assembly Point'),
      _zoneMarker(const LatLng(24.8588, 67.0040), Icons.warning_amber_rounded, Colors.orange, 'Flooded Underpass Hazard'),
    ];

    for (final sos in widget.snapshot.reports) {
      if (sos.lat != null && sos.lng != null) {
        markers.add(
          Marker(
            point: LatLng(sos.lat!, sos.lng!),
            width: 44,
            height: 44,
            child: Tooltip(
              message: '[P${sos.priority}] ${sos.category} • ${sos.senderName}',
              child: const CircleAvatar(
                backgroundColor: Color(0xFFDC2626),
                child: Icon(Icons.sos, color: Colors.white, size: 20),
              ),
            ),
          ),
        );
      }
    }

    final missingCircles = <CircleMarker>[];
    for (final h in widget.snapshot.heartbeats) {
      if (h.lastLat != null && h.lastLng != null) {
        final isMissing = h.reachabilityStatus == 'MISSING_ALERT';
        final isSafe = h.safetyStatus == 'SAFE';
        markers.add(
          Marker(
            point: LatLng(h.lastLat!, h.lastLng!),
            width: 40,
            height: 40,
            child: Tooltip(
              message: '${h.displayName} • ${h.reachabilityStatus} • Bat ${h.batteryPercent ?? '?'}%',
              child: CircleAvatar(
                backgroundColor: isMissing
                    ? Colors.deepOrange
                    : (isSafe ? Colors.green.shade700 : Colors.indigo),
                child: Icon(
                  isMissing ? Icons.person_search : (isSafe ? Icons.verified_user : Icons.person_pin_circle),
                  color: Colors.white,
                  size: 18,
                ),
              ),
            ),
          ),
        );
        if (isMissing) {
          missingCircles.add(
            CircleMarker(
              point: LatLng(h.lastLat!, h.lastLng!),
              radius: 25,
              useRadiusInMeter: true,
              color: Colors.amber.withValues(alpha: 0.25),
              borderStrokeWidth: 2,
              borderColor: Colors.deepOrange,
            ),
          );
        }
      }
    }
    if (missingCircles.isEmpty) {
      missingCircles.add(
        CircleMarker(
          point: baseCenter,
          radius: 25,
          useRadiusInMeter: true,
          color: Colors.amber.withValues(alpha: 0.22),
          borderStrokeWidth: 2,
          borderColor: Colors.amber.shade800,
        ),
      );
    }

    final trailPoints = widget.snapshot.locationHistory
        .take(40)
        .map((e) => LatLng(e.lat, e.lng))
        .toList();

    final hasRegions = _regions.isNotEmpty;
    final hasStale = _regions.any((r) => r['isStale'] == true);
    final activeRegion = hasRegions ? _regions.first : null;

    final statusText = hasRegions
        ? 'MBTiles: ${activeRegion!['name']} (${activeRegion['tileCount']} tiles, ${((activeRegion['sizeBytes'] as num?) ?? 0) ~/ 1024} KB)'
            '${hasStale ? ' • Outdated (>30d)' : ' • Ready Offline'}'
        : 'No offline MBTiles pack downloaded yet — coordinate canvas active';

    return Scaffold(
      body: Column(
        children: [
          Container(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 8),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text('Offline Disaster Map (MBTiles + Zones)',
                              style: TextStyle(fontSize: 17, fontWeight: FontWeight.w700)),
                          Text(
                            statusText,
                            style: TextStyle(
                              fontSize: 12,
                              color: (!hasRegions || hasStale)
                                  ? Colors.orange.shade800
                                  : Theme.of(context).colorScheme.secondary,
                            ),
                          ),
                        ],
                      ),
                    ),
                    if (_downloading)
                      const SizedBox(width: 24, height: 24, child: CircularProgressIndicator(strokeWidth: 2))
                    else
                      PopupMenuButton<String>(
                        tooltip: 'Offline Map Packs',
                        icon: const Icon(Icons.download_for_offline),
                        onSelected: (v) {
                          if (v == 'download') {
                            _downloadAroundCenter(baseCenter);
                          } else {
                            _seedLocalGrid(baseCenter);
                          }
                        },
                        itemBuilder: (_) => const [
                          PopupMenuItem(value: 'download', child: Text('Download OSM Sector (MBTiles)')),
                          PopupMenuItem(value: 'seed', child: Text('Seed Local Grid Pack (Offline)')),
                        ],
                      ),
                  ],
                ),
              ],
            ),
          ),
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: Row(
              children: [
                _legendChip(Colors.red, 'SOS Alerts'),
                const SizedBox(width: 8),
                _legendChip(Colors.blue, 'Hospital'),
                const SizedBox(width: 8),
                _legendChip(Colors.teal, 'Shelter'),
                const SizedBox(width: 8),
                _legendChip(Colors.green, 'Safe Zone'),
                const SizedBox(width: 8),
                FilterChip(
                  label: const Text('25m Missing Search Ring'),
                  selected: _showMissingZone,
                  onSelected: (v) => setState(() => _showMissingZone = v),
                ),
              ],
            ),
          ),
          const SizedBox(height: 8),
          Expanded(
            child: Stack(
              children: [
                Container(
                  color: Theme.of(context).colorScheme.surfaceContainerHighest,
                  child: FlutterMap(
                    options: MapOptions(
                      initialCenter: baseCenter,
                      initialZoom: 13.8,
                    ),
                    children: [
                      if (hasRegions && widget.bridge != null)
                        TileLayer(
                          key: ValueKey('mbtiles-$_tileGeneration'),
                          tileProvider: _MbTilesBridgeTileProvider(
                            bridge: widget.bridge!,
                            regionId: activeRegion?['regionId']?.toString(),
                          ),
                          urlTemplate: 'mbtiles://local/{z}/{x}/{y}.png',
                        )
                      else if (widget.snapshot.isOnline)
                        TileLayer(
                          urlTemplate: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
                          userAgentPackageName: 'com.resqnet.app',
                        ),
                      if (trailPoints.length >= 2)
                        PolylineLayer(
                          polylines: [
                            Polyline(
                              points: trailPoints,
                              strokeWidth: 3,
                              color: Colors.indigo.withValues(alpha: 0.65),
                            ),
                          ],
                        ),
                      if (_showMissingZone) CircleLayer(circles: missingCircles),
                      MarkerLayer(markers: markers),
                    ],
                  ),
                ),
                if (!hasRegions && !widget.snapshot.isOnline)
                  Positioned(
                    bottom: 12,
                    left: 12,
                    right: 12,
                    child: Card(
                      color: const Color(0xFFFFFBEB),
                      child: Padding(
                        padding: const EdgeInsets.all(10),
                        child: Row(
                          children: const [
                            Icon(Icons.offline_bolt, color: Colors.orange),
                            SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                'Offline map tiles unavailable for this region. SOS pins, 25m missing rings, shelters & coordinates still work 100% offline. Use Download menu -> Seed Local Grid Pack or download MBTiles when online.',
                                style: TextStyle(fontSize: 12, color: Color(0xFF92400E)),
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Marker _zoneMarker(LatLng pt, IconData icon, Color color, String label) {
    return Marker(
      point: pt,
      width: 40,
      height: 40,
      child: Tooltip(
        message: label,
        child: CircleAvatar(
          backgroundColor: color,
          child: Icon(icon, color: Colors.white, size: 18),
        ),
      ),
    );
  }

  Widget _legendChip(Color color, String label) {
    return Chip(
      avatar: CircleAvatar(backgroundColor: color, radius: 6),
      label: Text(label, style: const TextStyle(fontSize: 11)),
      visualDensity: VisualDensity.compact,
    );
  }
}

class _MbTilesBridgeTileProvider extends TileProvider {
  final NativeBridgeClient bridge;
  final String? regionId;

  _MbTilesBridgeTileProvider({required this.bridge, this.regionId});

  @override
  ImageProvider getImage(TileCoordinates coordinates, TileLayer options) {
    return _MbTilesImageProvider(
      bridge: bridge,
      regionId: regionId,
      z: coordinates.z,
      x: coordinates.x,
      y: coordinates.y,
    );
  }
}

class _MbTilesImageProvider extends ImageProvider<_MbTilesImageProvider> {
  final NativeBridgeClient bridge;
  final String? regionId;
  final int z;
  final int x;
  final int y;

  static final Uint8List _transparentPng = base64Decode(
    'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8/5+hHgAHggJ/PchI7wAAAABJRU5ErkJggg==',
  );

  const _MbTilesImageProvider({
    required this.bridge,
    required this.regionId,
    required this.z,
    required this.x,
    required this.y,
  });

  @override
  Future<_MbTilesImageProvider> obtainKey(ImageConfiguration configuration) =>
      SynchronousFuture<_MbTilesImageProvider>(this);

  @override
  ImageStreamCompleter loadImage(_MbTilesImageProvider key, ImageDecoderCallback decode) {
    return MultiFrameImageStreamCompleter(
      codec: _loadAsync(key, decode),
      scale: 1.0,
    );
  }

  Future<ui.Codec> _loadAsync(_MbTilesImageProvider key, ImageDecoderCallback decode) async {
    final bytes = await bridge.getMbTilesTile(regionId: regionId, z: z, x: x, y: y);
    final payload = (bytes != null && bytes.isNotEmpty) ? bytes : _transparentPng;
    final buffer = await ui.ImmutableBuffer.fromUint8List(payload);
    return decode(buffer);
  }

  @override
  bool operator ==(Object other) =>
      other is _MbTilesImageProvider &&
      other.regionId == regionId &&
      other.z == z &&
      other.x == x &&
      other.y == y;

  @override
  int get hashCode => Object.hash(regionId, z, x, y);
}
