/// Everything that has an address.
library;

import '../model/alert.dart';
import '../model/metric_catalog.dart';
import '../model/snapshot.dart';

/// One place of the app. Its [address] names it completely, so two places
/// with the same address are the same place.
sealed class Place {
  const Place();

  Uri get address;

  @override
  bool operator ==(Object other) =>
      other is Place &&
      other.runtimeType == runtimeType &&
      other.address == address;

  @override
  int get hashCode => address.hashCode;

  @override
  String toString() => '$address';
}

/// An address with only the parts that say something.
Uri _at(
  List<String> path, [
  Map<String, String?> query = const <String, String?>{},
]) {
  final Map<String, String> set = <String, String>{
    for (final MapEntry<String, String?> part in query.entries)
      if (part.value case final String value when value.isNotEmpty)
        part.key: value,
  };
  return Uri(
    // Every part is encoded on its own: an id may hold a slash.
    path: '/${path.map(Uri.encodeComponent).join('/')}',
    queryParameters: set.isEmpty ? null : set,
  );
}

/// `/`: Pair, Now or Servers, depending on what is saved.
final class StartPlace extends Place {
  const StartPlace();

  @override
  Uri get address => _at(const <String>['']);
}

final class ServersPlace extends Place {
  const ServersPlace({this.compare, this.tag, this.edit});

  /// The sampler by which the servers are ranked.
  final String? compare;
  final String? tag;

  /// The server whose details show.
  final String? edit;

  @override
  Uri get address => _at(
    const <String>['fleet'],
    <String, String?>{'compare': compare, 'tag': tag, 'edit': edit},
  );
}

final class AlertsPlace extends Place {
  const AlertsPlace({this.severity, this.server});

  final AlertSeverity? severity;
  final String? server;

  @override
  Uri get address => _at(
    const <String>['alerts'],
    <String, String?>{'severity': severity?.name, 'server': server},
  );
}

final class PairPlace extends Place {
  const PairPlace({this.server});

  /// The saved server that takes the new pairing.
  final String? server;

  @override
  Uri get address =>
      _at(const <String>['pair'], <String, String?>{'server': server});
}

enum SettingsSection { alerts }

final class SettingsPlace extends Place {
  const SettingsPlace({this.section});

  /// Where the page is scrolled to.
  final SettingsSection? section;

  @override
  Uri get address =>
      _at(const <String>['settings'], <String, String?>{'tab': section?.name});
}

/// A place of one saved server.
sealed class ServerPlace extends Place {
  const ServerPlace(this.serverId);

  final String serverId;

  /// The same place of another server, without what belongs to this one.
  ServerPlace on(String serverId);

  Uri _in([
    List<String> path = const <String>[],
    Map<String, String?> query = const <String, String?>{},
  ]) => _at(<String>['server', serverId, ...path], query);
}

final class NowPlace extends ServerPlace {
  const NowPlace(super.serverId, {this.problem});

  /// The metric of an alert or the id of an incident.
  final String? problem;

  @override
  NowPlace on(String serverId) => NowPlace(serverId);

  @override
  Uri get address =>
      _in(const <String>[], <String, String?>{'problem': problem});
}

final class MetricsPlace extends ServerPlace {
  const MetricsPlace(super.serverId, {this.group, this.metric});

  final MetricGroup? group;
  final String? metric;

  @override
  MetricsPlace on(String serverId) =>
      MetricsPlace(serverId, group: group, metric: metric);

  @override
  Uri get address => _in(
    const <String>['metrics'],
    <String, String?>{'group': group?.name, 'metric': metric},
  );
}

final class MapPlace extends ServerPlace {
  const MapPlace(
    super.serverId, {
    this.world,
    this.map,
    this.x,
    this.z,
    this.radius,
  });

  final String? world;

  /// The id of the heatmap.
  final String? map;

  /// The centre in blocks.
  final int? x;
  final int? z;

  /// In chunks.
  final int? radius;

  @override
  MapPlace on(String serverId) => MapPlace(serverId, map: map);

  @override
  Uri get address => _in(
    const <String>['map'],
    <String, String?>{
      'world': world,
      'map': map,
      'x': x?.toString(),
      'z': z?.toString(),
      'r': radius?.toString(),
    },
  );
}

/// The ways to look at a profile.
enum ProfileViewKind { plugins, methods, tree, flame, threads }

final class ProfilerPlace extends ServerPlace {
  const ProfilerPlace(
    super.serverId, {
    this.view = ProfileViewKind.plugins,
    this.owner,
  });

  final ProfileViewKind view;

  /// The plugin whose part shows alone.
  final String? owner;

  @override
  ProfilerPlace on(String serverId) => ProfilerPlace(serverId, view: view);

  @override
  Uri get address => _in(
    const <String>['profiler'],
    <String, String?>{
      'view': view == ProfileViewKind.plugins ? null : view.name,
      'owner': owner,
    },
  );
}

final class SnapshotsPlace extends ServerPlace {
  const SnapshotsPlace(super.serverId, {this.kind});

  final SnapshotKind? kind;

  @override
  SnapshotsPlace on(String serverId) => SnapshotsPlace(serverId, kind: kind);

  @override
  Uri get address => _in(
    const <String>['profiler'],
    <String, String?>{'tab': 'snapshots', 'kind': kind?.wire},
  );
}

final class SnapshotPlace extends ServerPlace {
  const SnapshotPlace(
    super.serverId,
    this.snapshot, {
    this.view = ProfileViewKind.plugins,
  });

  final String snapshot;
  final ProfileViewKind view;

  @override
  SnapshotsPlace on(String serverId) => SnapshotsPlace(serverId);

  @override
  Uri get address => _in(
    <String>['profiler', 'snapshot', snapshot],
    <String, String?>{
      'view': view == ProfileViewKind.plugins ? null : view.name,
    },
  );
}

final class PluginsPlace extends ServerPlace {
  const PluginsPlace(super.serverId, {this.owner});

  final String? owner;

  @override
  PluginsPlace on(String serverId) => PluginsPlace(serverId);

  @override
  Uri get address => _in(<String>['plugins', ?owner]);
}

final class PacksPlace extends ServerPlace {
  const PacksPlace(super.serverId, {this.pack});

  /// The id of an open pack, or [newPack].
  final String? pack;

  static const String newPack = 'new';

  @override
  PacksPlace on(String serverId) => PacksPlace(serverId);

  @override
  Uri get address => _in(
    const <String>['plugins'],
    <String, String?>{'tab': 'packs', 'pack': pack},
  );
}

final class ConsolePlace extends ServerPlace {
  const ConsolePlace(super.serverId, {this.action});

  /// The action whose dialog opens.
  final String? action;

  @override
  ConsolePlace on(String serverId) => ConsolePlace(serverId);

  @override
  Uri get address =>
      _in(const <String>['console'], <String, String?>{'action': action});
}

enum TuningTab { features, worlds, config }

final class TuningPlace extends ServerPlace {
  const TuningPlace(
    super.serverId, {
    this.tab = TuningTab.features,
    this.kind,
    this.query,
  });

  final TuningTab tab;

  /// Which features and tweaks show, such as `tweaks` or `changed`.
  final String? kind;
  final String? query;

  @override
  TuningPlace on(String serverId) =>
      TuningPlace(serverId, tab: tab, kind: kind, query: query);

  @override
  Uri get address => _in(
    const <String>['tuning'],
    <String, String?>{
      'tab': tab == TuningTab.features ? null : tab.name,
      'kind': kind,
      'q': query,
    },
  );
}

/// An address without a place.
final class UnknownPlace extends Place {
  const UnknownPlace(this.uri);

  final Uri uri;

  @override
  Uri get address => uri;
}
