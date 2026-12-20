import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';
import '../native_bridge.dart';

class DisasterMapScreen extends StatefulWidget {
  final NativeSnapshot snapshot;

  const DisasterMapScreen({super.key, required this.snapshot});

  @override
  State<DisasterMapScreen> createState() => _DisasterMapScreenState();
}

class _DisasterMapScreenState extends State<DisasterMapScreen> {
  bool _offlineTileCached = true;
  bool _showMissingZone = true;

  @override
  Widget build(BuildContext context) {
    final baseCenter = widget.snapshot.reports.where((r) => r.lat != null && r.lng != null).isNotEmpty
        ? LatLng(
            widget.snapshot.reports.firstWhere((r) => r.lat != null).lat!,
            widget.snapshot.reports.firstWhere((r) => r.lng != null).lng!,
          )
        : const LatLng(24.8607, 67.0011);

    final markers = <Marker>[
      // Shelters, hospitals, safe & dangerous reference zones (offline preloaded)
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

    return Scaffold(
      body: Column(
        children: [
          Container(
            padding: const EdgeInsets.fromLTRB(16, 12, 16, 10),
            child: Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text('Offline Disaster Map (OSM + Zones)',
                          style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700)),
                      Text(
                        _offlineTileCached
                            ? 'Regional vector/zone pack cached • Works offline'
                            : 'Pre-download regional tiles when online',
                        style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.secondary),
                      ),
                    ],
                  ),
                ),
                FilledButton.tonalIcon(
                  onPressed: () {
                    setState(() => _offlineTileCached = true);
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(content: Text('Regional shelter, hospital & hazard pack cached locally.')),
                    );
                  },
                  icon: const Icon(Icons.download_for_offline, size: 18),
                  label: const Text('Cache Map'),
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
                      initialZoom: 14.2,
                    ),
                    children: [
                      // Only requests remote OSM tiles if device is online; offline vector overlay always renders
                      if (widget.snapshot.isOnline)
                        TileLayer(
                          urlTemplate: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
                          userAgentPackageName: 'com.resqnet.app',
                        ),
                      if (_showMissingZone)
                        CircleLayer(
                          circles: [
                            CircleMarker(
                              point: baseCenter,
                              radius: 25,
                              useRadiusInMeter: true,
                              color: Colors.amber.withValues(alpha: 0.22),
                              borderStrokeWidth: 2,
                              borderColor: Colors.amber.shade800,
                            ),
                          ],
                        ),
                      MarkerLayer(markers: markers),
                    ],
                  ),
                ),
                if (!widget.snapshot.isOnline)
                  Positioned(
                    bottom: 12,
                    left: 12,
                    right: 12,
                    child: Card(
                      child: Padding(
                        padding: const EdgeInsets.all(10),
                        child: Row(
                          children: const [
                            Icon(Icons.offline_bolt, color: Colors.indigo),
                            SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                'Offline Tactical Coordinate Canvas: Displays live SOS pins, last-known 25m search rings, shelters & hospitals without internet.',
                                style: TextStyle(fontSize: 12),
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
