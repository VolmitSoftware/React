/// Which place an address opens. Every address of the old page still opens
/// what it named.
library;

import '../model/alert.dart';
import '../model/metric_catalog.dart';
import '../model/snapshot.dart';
import 'place.dart';

/// Never null: an address that names nothing is an [UnknownPlace].
Place placeAt(Uri uri) {
  final List<String> path;
  final Map<String, String> query;
  try {
    path = uri.pathSegments.where((String part) => part.isNotEmpty).toList();
    query = uri.queryParameters;
  } on FormatException {
    return UnknownPlace(uri);
  }
  String? part(String name) {
    final String? value = query[name];
    return value == null || value.isEmpty ? null : value;
  }

  final String? tab = part('tab');
  return switch (path) {
    <String>[] => const StartPlace(),
    <String>['fleet'] => ServersPlace(
      compare: tab == 'compare' ? 'ticks-per-second' : part('compare'),
      tag: part('tag'),
      edit: part('edit'),
    ),
    <String>['alerts'] => AlertsPlace(
      severity: _named(AlertSeverity.values, part('severity')),
      server: part('server'),
    ),
    <String>['pair'] => PairPlace(server: part('server')),
    <String>['settings'] =>
      tab == 'servers'
          ? const ServersPlace()
          : SettingsPlace(section: _named(SettingsSection.values, tab)),
    <String>['server', final String id] => NowPlace(
      id,
      problem: part('problem'),
    ),
    <String>['server', final String id, 'incidents' || 'network'] => NowPlace(
      id,
    ),
    <String>['server', final String id, 'performance'] => MetricsPlace(
      id,
      group: switch (tab) {
        'memory' => MetricGroup.memory,
        'host' => MetricGroup.host,
        'internals' => MetricGroup.react,
        _ => MetricGroup.ticks,
      },
    ),
    <String>['server', final String id, 'activity'] => MetricsPlace(
      id,
      group: MetricGroup.world,
    ),
    <String>['server', final String id, 'metrics'] => MetricsPlace(
      id,
      group: _named(MetricGroup.values, part('group')),
      metric: part('metric'),
    ),
    <String>['server', final String id, 'map'] => MapPlace(
      id,
      world: part('world'),
      map: part('map'),
      x: _number(part('x')),
      z: _number(part('z')),
      radius: _number(part('r')),
    ),
    <String>['server', final String id, 'profiler'] =>
      tab == 'snapshots'
          ? SnapshotsPlace(id, kind: SnapshotKind.parse(part('kind')))
          : ProfilerPlace(id, view: _view(part('view')), owner: part('owner')),
    <String>[
      'server',
      final String id,
      'profiler',
      'snapshot',
      final String snapshot,
    ] =>
      SnapshotPlace(id, snapshot, view: _view(part('view'))),
    <String>['server', final String id, 'plugins'] => switch (tab) {
      'integrations' => MetricsPlace(id, group: MetricGroup.plugins),
      'packs' => PacksPlace(id, pack: part('pack')),
      _ => PluginsPlace(id),
    },
    <String>['server', final String id, 'plugins', final String owner] =>
      PluginsPlace(id, owner: owner),
    <String>['server', final String id, 'console' || 'actions'] => ConsolePlace(
      id,
      action: part('action'),
    ),
    <String>['server', final String id, 'tuning'] => TuningPlace(
      id,
      tab: _named(TuningTab.values, tab) ?? TuningTab.features,
      kind: tab == 'tweaks' ? 'tweaks' : part('kind'),
      query: part('q'),
    ),
    _ => UnknownPlace(uri),
  };
}

T? _named<T extends Enum>(List<T> values, String? name) {
  for (final T value in values) {
    if (value.name == name) return value;
  }
  return null;
}

ProfileViewKind _view(String? name) =>
    _named(ProfileViewKind.values, name) ?? ProfileViewKind.plugins;

int? _number(String? text) => text == null ? null : int.tryParse(text);
