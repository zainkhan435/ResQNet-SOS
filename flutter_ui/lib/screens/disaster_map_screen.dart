import 'dart:async';
import 'dart:convert';
import 'dart:ui' as ui;
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';
import '../native_bridge.dart';
import '../theme/resqnet_theme.dart';
import '../widgets/interactions.dart';
import '../widgets/motion.dart';

class DisasterMapScreen extends StatefulWidget {
  final NativeSnapshot snapshot;
  final NativeBridgeClient? bridge;

  const DisasterMapScreen({super.key, required this.snapshot, this.bridge});

  @override
  State<DisasterMapScreen> createState() => _DisasterMapScreenState();
}

class _DisasterMapScreenState extends State<DisasterMapScreen> {
  bool _showSos = true;
  bool _showPeople = true;
  bool _showFacilities = true;
  bool _showMissingZone = true;
  bool _downloading = false;
  bool _refreshingGps = false;
  bool _panelExpanded = true;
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
      name: 'Sector ${center.latitude.toStringAsFixed(2)}, ${center.longitude.toStringAsFixed(2)}',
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
    setState(() => _downloading = true);
    final res = await b.seedOfflineMapDemoPack(lat: center.latitude, lng: center.longitude);
    if (!mounted) return;
    setState(() => _downloading = false);
    if (res['ok'] == true) {
      await _refreshRegions();
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Seeded local offline grid MBTiles (${res['tileCount']} tiles).')),
      );
    }
  }

  void _showMarkerDetailSheet({
    required String title,
    required String subtitle,
    required List<String> lines,
    required Color accent,
    required IconData icon,
    String? sosId,
    bool showSosActions = false,
  }) {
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
                CircleAvatar(
                  backgroundColor: accent.withValues(alpha: 0.14),
                  child: Icon(icon, color: accent),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(title, style: Theme.of(ctx).textTheme.titleMedium),
                      Text(subtitle, style: Theme.of(ctx).textTheme.bodySmall),
                    ],
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            ...lines.map((l) => Padding(
                  padding: const EdgeInsets.only(bottom: 4),
                  child: Row(
                    children: [
                      Expanded(child: Text(l, style: Theme.of(ctx).textTheme.bodyMedium)),
                      if (l.contains('GPS:') || l.contains('Coordinates:'))
                        CopyFeedbackButton(
                          value: l.replaceFirst(RegExp(r'^(GPS:|Coordinates:)\s*'), ''),
                          label: 'Copy coordinates',
                          iconOnly: true,
                        ),
                    ],
                  ),
                )),
            if (showSosActions && sosId != null && widget.bridge != null) ...[
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: () {
                        widget.bridge!.acknowledgeSos(sosId, 'Responding via Disaster Map');
                        Navigator.pop(ctx);
                      },
                      icon: const Icon(Icons.check_rounded, size: 18),
                      label: const Text('Acknowledge & Silence'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  OutlinedButton(
                    onPressed: () {
                      widget.bridge!.resolveSos(sosId, 'Resolved');
                      Navigator.pop(ctx);
                    },
                    child: const Text('Resolve'),
                  ),
                ],
              ),
            ],
          ],
        ),
      ),
    );
  }

  void _showOfflinePacksSheet(LatLng center) {
    showModalBottomSheet(
      context: context,
      showDragHandle: true,
      builder: (ctx) => Padding(
        padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Offline MBTiles Region Packs', style: Theme.of(ctx).textTheme.titleLarge),
            const SizedBox(height: 4),
            Text(
              'Download vector/raster map sectors while online or seed an offline coordinate grid pack.',
              style: Theme.of(ctx).textTheme.bodySmall,
            ),
            const SizedBox(height: 14),
            if (_regions.isEmpty)
              const Padding(
                padding: EdgeInsets.only(bottom: 12),
                child: Text('No MBTiles packs downloaded yet.'),
              )
            else
              ..._regions.map((r) {
                final sizeKb = ((r['sizeBytes'] as num?) ?? 0) ~/ 1024;
                final stale = r['isStale'] == true;
                return ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(
                    stale ? Icons.warning_amber_rounded : Icons.offline_pin_rounded,
                    color: stale ? ResQNetColors.directAmber : ResQNetColors.safeGreen,
                  ),
                  title: Text(r['name']?.toString() ?? 'Sector'),
                  subtitle: Text('${r['tileCount']} tiles • $sizeKb KB${stale ? ' • Outdated (>30d)' : ' • Verified Offline'}'),
                );
              }),
            const SizedBox(height: 8),
            Row(
              children: [
                Expanded(
                  child: FilledButton.icon(
                    onPressed: _downloading
                        ? null
                        : () {
                            Navigator.pop(ctx);
                            _downloadAroundCenter(center);
                          },
                    icon: const Icon(Icons.download_rounded, size: 18),
                    label: const Text('Download Sector'),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: _downloading
                        ? null
                        : () {
                            Navigator.pop(ctx);
                            _seedLocalGrid(center);
                          },
                    icon: const Icon(Icons.grid_on_rounded, size: 18),
                    label: const Text('Offline Grid'),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final snap = widget.snapshot;
    final dark = Theme.of(context).brightness == Brightness.dark;
    final textPrimary = dark ? ResQNetColors.darkTextPrimary : ResQNetColors.lightTextPrimary;
    final textSecondary = dark ? ResQNetColors.darkTextSecondary : ResQNetColors.lightTextSecondary;

    final hasDeviceFix = snap.currentLat != null && snap.currentLng != null;
    final reportsWithCoords = snap.reports.where((r) => r.lat != null && r.lng != null).toList();
    final baseCenter = hasDeviceFix
        ? LatLng(snap.currentLat!, snap.currentLng!)
        : (reportsWithCoords.isNotEmpty
            ? LatLng(reportsWithCoords.first.lat!, reportsWithCoords.first.lng!)
            : (snap.locationHistory.isNotEmpty
                ? LatLng(snap.locationHistory.first.lat, snap.locationHistory.first.lng)
                : const LatLng(24.8607, 67.0011)));

    final gpsStatusLabel = hasDeviceFix
        ? '${snap.currentLat!.toStringAsFixed(4)}, ${snap.currentLng!.toStringAsFixed(4)}'
            '${snap.currentLocAcc != null ? ' (±${snap.currentLocAcc!.round()}m)' : ''}'
        : (snap.locationHistory.isNotEmpty
            ? 'Last known: ${snap.locationHistory.first.lat.toStringAsFixed(4)}, ${snap.locationHistory.first.lng.toStringAsFixed(4)}'
            : 'Waiting for real GPS fix');

    final markers = <Marker>[];

    if (_showFacilities) {
      markers.addAll([
        _facilityMarker(const LatLng(24.8615, 67.0099), Icons.night_shelter_rounded, Colors.teal,
            'Relief Camp', 'Emergency shelter & drinking water distribution'),
        _facilityMarker(const LatLng(24.8542, 67.0168), Icons.local_hospital_rounded, ResQNetColors.cobalt,
            'Trauma Center', '24/7 emergency medical stabilization'),
        _facilityMarker(const LatLng(24.8721, 67.0241), Icons.verified_user_rounded, ResQNetColors.safeGreen,
            'Safe Assembly Zone', 'High-ground muster point'),
      ]);
    }

    if (hasDeviceFix) {
      markers.add(
        Marker(
          point: LatLng(snap.currentLat!, snap.currentLng!),
          width: 40,
          height: 40,
          child: GestureDetector(
            onTap: () => _showMarkerDetailSheet(
              title: 'Your Device (${snap.displayName})',
              subtitle: 'Live GNSS Position',
              lines: [
                'Coordinates: ${snap.currentLat!.toStringAsFixed(5)}, ${snap.currentLng!.toStringAsFixed(5)}',
                if (snap.currentLocAcc != null) 'Accuracy: ±${snap.currentLocAcc!.round()} meters',
              ],
              accent: ResQNetColors.cobalt,
              icon: Icons.my_location_rounded,
            ),
            child: Container(
              decoration: BoxDecoration(
                color: ResQNetColors.cobalt,
                shape: BoxShape.circle,
                border: Border.all(color: Colors.white, width: 2.5),
              ),
              child: const Icon(Icons.my_location_rounded, color: Colors.white, size: 18),
            ),
          ),
        ),
      );
    }

    if (_showSos) {
      for (final sos in reportsWithCoords) {
        markers.add(
          Marker(
            point: LatLng(sos.lat!, sos.lng!),
            width: 44,
            height: 44,
            child: GestureDetector(
              onTap: () => _showMarkerDetailSheet(
                title: '[P${sos.priority}] ${sos.category}',
                subtitle: 'From ${sos.senderName} • ${sos.ackStatus}',
                lines: [
                  if (sos.description.isNotEmpty) sos.description,
                  'People: ${sos.peopleCount} affected, ${sos.injuredCount} injured',
                  'GPS: ${sos.lat!.toStringAsFixed(5)}, ${sos.lng!.toStringAsFixed(5)}'
                      '${sos.accuracy != null ? ' (±${sos.accuracy!.round()}m)' : ''}',
                  'Status: ${sos.localStatus} • Cloud: ${sos.cloudStatus}',
                ],
                accent: ResQNetColors.emergencyRed,
                icon: Icons.sos_rounded,
                sosId: sos.id,
                showSosActions: true,
              ),
              child: Container(
                decoration: BoxDecoration(
                  color: ResQNetColors.emergencyRed,
                  shape: BoxShape.circle,
                  border: Border.all(color: Colors.white, width: 2),
                ),
                child: const Icon(Icons.sos_rounded, color: Colors.white, size: 20),
              ),
            ),
          ),
        );
      }
    }

    final missingCircles = <CircleMarker>[];
    for (final h in snap.heartbeats) {
      if (h.lastLat != null && h.lastLng != null) {
        final isMissing = h.reachabilityStatus == 'MISSING_ALERT';
        final isSafe = h.safetyStatus == 'SAFE';
        if (_showPeople) {
          markers.add(
            Marker(
              point: LatLng(h.lastLat!, h.lastLng!),
              width: 40,
              height: 40,
              child: GestureDetector(
                onTap: () => _showMarkerDetailSheet(
                  title: h.displayName,
                  subtitle: '${h.reachabilityStatus} • ${h.safetyStatus}',
                  lines: [
                    'Last GPS: ${h.lastLat!.toStringAsFixed(5)}, ${h.lastLng!.toStringAsFixed(5)}',
                    if (h.batteryPercent != null) 'Battery: ${h.batteryPercent}%',
                    if (h.rssi != null) 'Signal RSSI: ${h.rssi} dBm',
                  ],
                  accent: isMissing ? ResQNetColors.directAmber : (isSafe ? ResQNetColors.safeGreen : ResQNetColors.indigo),
                  icon: isMissing ? Icons.person_search_rounded : Icons.person_pin_circle_rounded,
                ),
                child: CircleAvatar(
                  backgroundColor: isMissing
                      ? ResQNetColors.directAmber
                      : (isSafe ? ResQNetColors.safeGreen : ResQNetColors.indigo),
                  child: Icon(
                    isMissing ? Icons.person_search_rounded : (isSafe ? Icons.verified_user_rounded : Icons.person_pin_circle_rounded),
                    color: Colors.white,
                    size: 18,
                  ),
                ),
              ),
            ),
          );
        }
        if (isMissing) {
          missingCircles.add(
            CircleMarker(
              point: LatLng(h.lastLat!, h.lastLng!),
              radius: 25,
              useRadiusInMeter: true,
              color: ResQNetColors.directAmber.withValues(alpha: 0.24),
              borderStrokeWidth: 2,
              borderColor: ResQNetColors.directAmber,
            ),
          );
        }
      }
    }

    if (missingCircles.isEmpty && (hasDeviceFix || snap.locationHistory.isNotEmpty)) {
      missingCircles.add(
        CircleMarker(
          point: baseCenter,
          radius: 25,
          useRadiusInMeter: true,
          color: ResQNetColors.cobalt.withValues(alpha: 0.14),
          borderStrokeWidth: 1.5,
          borderColor: ResQNetColors.cobalt,
        ),
      );
    }

    final trailPoints = snap.locationHistory.take(40).map((e) => LatLng(e.lat, e.lng)).toList();
    final hasRegions = _regions.isNotEmpty;
    final hasStale = _regions.any((r) => r['isStale'] == true);
    final activeRegion = hasRegions ? _regions.first : null;

    return Stack(
      children: [
        FlutterMap(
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
            else if (snap.isOnline)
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
                    color: ResQNetColors.cobalt.withValues(alpha: 0.65),
                  ),
                ],
              ),
            if (_showMissingZone) CircleLayer(circles: missingCircles),
            MarkerLayer(markers: markers),
          ],
        ),

        Positioned(
          top: MediaQuery.paddingOf(context).top + 10,
          left: 14,
          right: 14,
          child: LiquidGlassSurface(
            borderRadius: BorderRadius.circular(22),
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Icon(
                      hasDeviceFix ? Icons.gps_fixed_rounded : Icons.gps_not_fixed_rounded,
                      size: 18,
                      color: hasDeviceFix ? ResQNetColors.safeGreen : ResQNetColors.directAmber,
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text('Disaster & Offline Map',
                              style: Theme.of(context).textTheme.titleMedium?.copyWith(color: textPrimary)),
                          Text(
                            gpsStatusLabel,
                            style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textSecondary),
                          ),
                        ],
                      ),
                    ),
                    if (_refreshingGps || _downloading)
                      const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2))
                    else ...[
                      IconButton(
                        tooltip: 'Refresh GPS Fix',
                        visualDensity: VisualDensity.compact,
                        onPressed: widget.bridge == null
                            ? null
                            : () async {
                                setState(() => _refreshingGps = true);
                                await widget.bridge!.refreshLocationNow();
                                if (!mounted) return;
                                setState(() => _refreshingGps = false);
                              },
                        icon: const Icon(Icons.my_location_rounded, size: 19),
                      ),
                      IconButton(
                        tooltip: 'Offline Map Packs',
                        visualDensity: VisualDensity.compact,
                        onPressed: () => _showOfflinePacksSheet(baseCenter),
                        icon: Icon(
                          hasRegions ? Icons.offline_pin_rounded : Icons.download_for_offline_outlined,
                          size: 20,
                          color: hasRegions && !hasStale ? ResQNetColors.safeGreen : ResQNetColors.cobalt,
                        ),
                      ),
                      IconButton(
                        tooltip: _panelExpanded ? 'Collapse Filters' : 'Expand Filters',
                        visualDensity: VisualDensity.compact,
                        onPressed: () => setState(() => _panelExpanded = !_panelExpanded),
                        icon: Icon(
                          _panelExpanded ? Icons.keyboard_arrow_up_rounded : Icons.keyboard_arrow_down_rounded,
                          size: 20,
                        ),
                      ),
                    ],
                  ],
                ),
                AnimatedSize(
                  duration: ResQNetMotion.of(context, ResQNetMotion.normal),
                  curve: ResQNetMotion.easeOut,
                  child: !_panelExpanded
                      ? const SizedBox.shrink()
                      : Padding(
                          padding: const EdgeInsets.only(top: 8),
                          child: SingleChildScrollView(
                            scrollDirection: Axis.horizontal,
                            child: Row(
                              children: [
                                FilterChip(
                                  label: const Text('SOS'),
                                  selected: _showSos,
                                  onSelected: (v) => setState(() => _showSos = v),
                                ),
                                const SizedBox(width: 6),
                                FilterChip(
                                  label: const Text('People'),
                                  selected: _showPeople,
                                  onSelected: (v) => setState(() => _showPeople = v),
                                ),
                                const SizedBox(width: 6),
                                FilterChip(
                                  label: const Text('Shelters & Hospitals'),
                                  selected: _showFacilities,
                                  onSelected: (v) => setState(() => _showFacilities = v),
                                ),
                                const SizedBox(width: 6),
                                FilterChip(
                                  label: const Text('25m Missing Ring'),
                                  selected: _showMissingZone,
                                  onSelected: (v) => setState(() => _showMissingZone = v),
                                ),
                              ],
                            ),
                          ),
                        ),
                ),
              ],
            ),
          ),
        ),

        if (!hasRegions && !snap.isOnline)
          Positioned(
            bottom: 92,
            left: 16,
            right: 16,
            child: PremiumSurfaceCard(
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
              backgroundColor: dark ? ResQNetColors.directAmberDarkSoft : ResQNetColors.directAmberSoft,
              borderColor: ResQNetColors.directAmber.withValues(alpha: 0.4),
              onTap: () => _showOfflinePacksSheet(baseCenter),
              child: Row(
                children: [
                  const Icon(Icons.layers_clear_outlined, color: ResQNetColors.directAmber, size: 20),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Text(
                      'No offline MBTiles tiles stored for this area yet. Coordinates & SOS pins still work offline — tap to manage offline packs.',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(color: textPrimary),
                    ),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }

  Marker _facilityMarker(LatLng pt, IconData icon, Color color, String label, String desc) {
    return Marker(
      point: pt,
      width: 38,
      height: 38,
      child: GestureDetector(
        onTap: () => _showMarkerDetailSheet(
          title: label,
          subtitle: 'Designated Emergency Reference Zone',
          lines: [
            desc,
            'Coordinates: ${pt.latitude.toStringAsFixed(5)}, ${pt.longitude.toStringAsFixed(5)}',
          ],
          accent: color,
          icon: icon,
        ),
        child: CircleAvatar(
          backgroundColor: color,
          child: Icon(icon, color: Colors.white, size: 18),
        ),
      ),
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
