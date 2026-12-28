/// Readings and servers for tests of what is worked out from a snapshot.
library;

import 'package:react_web/model/alert.dart';
import 'package:react_web/model/sampler_sample.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/state/connection_manager.dart';
import 'package:react_web/state/server_live.dart';

SamplerSample testSample(
  String id,
  double value, {
  String? name,
  String suffix = '',
  String? display,
  bool available = true,
}) => SamplerSample(
  id: id,
  name: name ?? id,
  suffix: suffix,
  value: value,
  display: display ?? value.toString(),
  min: value,
  max: value,
  history: const <double>[],
  available: available,
);

ServerSnapshot testSnapshot(Iterable<SamplerSample> samples) => ServerSnapshot(
  byId: <String, SamplerSample>{
    for (final SamplerSample sample in samples) sample.id: sample,
  },
  at: DateTime(2026, 12, 27, 12),
  seq: 1,
);

/// A server as the live model reports it, with [samplers] in its snapshot.
FleetServerLive liveServer(
  String id,
  String name, {
  ConnState state = ConnState.live,
  Map<String, double> samplers = const <String, double>{},
  String? fingerprint,
}) => FleetServerLive(
  id: id,
  name: name,
  state: state,
  snapshot: testSnapshot(<SamplerSample>[
    for (final MapEntry<String, double> each in samplers.entries)
      testSample(each.key, each.value),
  ]),
  fingerprint: fingerprint,
);

/// An open alert of [server], whose name is its id in capitals.
FleetAlert testAlert({
  String server = 's1',
  String metric = 'ticks-per-second',
  AlertSeverity severity = AlertSeverity.critical,
  String title = 'Low TPS',
}) => FleetAlert(
  serverId: server,
  serverName: server.toUpperCase(),
  metricId: metric,
  severity: severity,
  title: title,
  message: '',
  value: 8.4,
  threshold: 10,
  firstSeen: DateTime(2026, 11, 20, 14),
  lastSeen: DateTime(2026, 11, 20, 14, 30),
);
