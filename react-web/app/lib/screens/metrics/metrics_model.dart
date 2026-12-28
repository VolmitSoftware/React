import 'dart:async';

import 'package:clock/clock.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../model/environment_info.dart';
import '../../model/heatmap.dart';
import '../../model/host_facts.dart';
import '../../model/metric_catalog.dart';
import '../../model/metric_history.dart';
import '../../model/plugin_api_pack.dart';
import '../../model/range_history.dart';
import '../../model/sampler_sample.dart';
import '../../model/server_snapshot.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../state/server_live.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import 'fact_list.dart';
import 'host_watch.dart';
import 'metric_rows.dart';

/// Which metrics the table lists, and which of them has the chart.
///
/// It tells when a row comes, goes or is picked. Values that only tick are
/// for a `Follow` on [live].
final class MetricsModel extends PlaceModel {
  MetricsModel(this.console, this.server)
    : host = switch (server.clientAs<IEnvironmentClient>()) {
        final IEnvironmentClient client => HostWatch(client, console.host),
        null => null,
      };

  static const String _tickTime = 'tick-time';

  final ReactConsole console;
  final ServerSession server;

  /// Null for a server that says nothing about its machine.
  final HostWatch? host;
  late final Watchable live = console.live.watch(server.serverId);

  final FirstSeen _seen = FirstSeen();

  /// What was picked without Advanced.
  final Set<String> _kept = <String>{};
  final Map<MetricGroup, String> _picks = <MetricGroup, String>{};
  MetricGroup _group = MetricGroup.ticks;
  String? _metric;
  String _query = '';
  bool _systemOpen = false;
  bool _factsOpen = false;
  Set<String> _maps = const <String>{};
  bool _shows = false;
  bool _late = false;
  Timer? _patience;

  MetricSource? _source;
  MetricLine? _line;
  List<MetricHeading> _headings = const <MetricHeading>[];
  int _matches = 0;
  int _hidden = 0;
  Object? _shape;
  Object? _asked;

  /// How far the table is scrolled, for the way back to it.
  double scrolled = 0;

  bool get advanced => console.preferences.advanced;

  ServerSnapshot? get snapshot =>
      console.live.server(server.serverId)?.snapshot;

  /// Whether the values are from now.
  bool get answers => switch (console.live.server(server.serverId)) {
    final FleetServerLive now => currentFleetSnapshot(now) != null,
    null => false,
  };

  /// The group whose rows show.
  MetricGroup get group =>
      _group == MetricGroup.other || _group.advanced && !advanced
      ? MetricGroup.all
      : _group;

  /// The groups that a person can choose.
  List<MetricGroup> get groups => <MetricGroup>[
    MetricGroup.all,
    for (final MetricGroup each in MetricGroup.values)
      if (each != MetricGroup.all &&
          each != MetricGroup.other &&
          (advanced || !each.advanced))
        each,
  ];

  String get query => _query;
  bool get searching => _query.trim().isNotEmpty;

  /// Whether the rows are known. Some come from the catalog and from the facts
  /// of the machine, which answer later than the values, and a row that comes
  /// later pushes the others down. The table does not wait for them long.
  bool get ready => _late || server.catalog.answered && (host?.settled ?? true);

  static const Duration _longest = Duration(seconds: 2);

  /// How many rows the search found.
  int get matches => _matches;

  /// The rows of [group], or what the search found in every group.
  List<MetricHeading> get headings => _headings;

  /// How many rows of [group] only Advanced shows.
  int get hidden => _hidden;

  /// The metric in the chart. Null until the first values are there, and on a
  /// server that has none.
  MetricLine? get picked => _line;

  bool get systemOpen => _systemOpen;
  bool get factsOpen => _factsOpen;

  /// Whether a heatmap has the name of [id].
  bool onMap(String id) => _maps.contains(id);

  SamplerSample? sampleOf(String id) =>
      snapshot?.sampler(id) ?? host?.sample(id);

  /// Whether this page works [id] out of the host facts. No server has a
  /// history of it.
  bool madeHere(String id) =>
      snapshot?.sampler(id) == null &&
      (host?.sample(id) != null || (host?.rates.contains(id) ?? false));

  /// What the server has stored of [id].
  MetricHistoryDescriptor? storedOf(String id) => server.catalog.entries
      ?.where((MetricHistoryDescriptor entry) => entry.id == id)
      .firstOrNull;

  /// The other samplers in the chart of [id].
  List<String> companionsOf(String id) => <String>[
    for (final String each in metricRow(id).companions)
      if (each != id) each,
    if (advanced) ...detailsOf(id),
  ];

  /// The ones of them with a broken line.
  List<String> detailsOf(String id) => metricRow(id).details;

  /// The ranges that the picked metric has values for.
  List<ChartRange> get offers {
    final MetricLine? line = _line;
    if (server.catalog.absent || line != null && madeHere(line.id)) {
      return const <ChartRange>[ChartRange.live];
    }
    final DateTime? last = line?.lastAt;
    if (last == null) return ChartRange.values;
    final Duration age = clock.now().difference(last);
    return <ChartRange>[
      for (final ChartRange range in ChartRange.values)
        if (range == ChartRange.all || range.stored && range.span > age) range,
    ];
  }

  @override
  void open(MetricsPlace place) {
    if (!_shows) {
      _shows = true;
      // Rows may only change their places while nobody looks.
      _seen.forget();
      _shape = null;
      _asked = null;
      for (final Watchable each in _heard) {
        each.addListener(_look);
      }
      server.identity.load();
      server.catalog.refresh();
      unawaited(_readMaps());
    }
    final String? metric = place.metric;
    final MetricGroup? group =
        place.group ?? (metric == null ? null : _groupOf(metric));
    if (group != null) _group = group;
    if (metric != null) {
      _keep(metric);
    } else if (group != null) {
      _metric = _picks[_group];
    }
    _look();
  }

  @override
  void close() {
    _shows = false;
    _patience?.cancel();
    _patience = null;
    _late = false;
    for (final Watchable each in _heard) {
      each.removeListener(_look);
    }
    host?.facts.stop();
    server.series?.want(const <String>{}, ChartRange.live);
  }

  @override
  void dispose() {
    if (disposed) return;
    host?.dispose();
    super.dispose();
  }

  List<Watchable> get _heard => <Watchable>[
    live,
    server.catalog,
    server.identity,
    server.ranges,
    console.preferences,
    if (server.supports<IPluginApiPackClient>()) server.packs,
    ?host,
  ];

  MetricGroup _groupOf(String id) =>
      _source?.groupOf(id) ??
      MetricSource(snapshot: _nothing, seen: _seen).groupOf(id);

  static final ServerSnapshot _nothing = ServerSnapshot(
    byId: const <String, SamplerSample>{},
    at: DateTime.fromMillisecondsSinceEpoch(0),
  );

  void _keep(String id) {
    _metric = id;
    _picks[_group] = id;
  }

  /// Shows the rows of [group], with the metric that was picked there last.
  void select(MetricGroup group) {
    _group = group;
    _metric = _picks[group];
    _query = '';
    scrolled = 0;
    _look(changed: true);
    console.route.change(_place);
  }

  /// Shows [id] in the chart, and names it in the address.
  void pick(String id) {
    // The table shows where a hit of the search stands once that is empty.
    if (searching && group != MetricGroup.all) _group = _groupOf(id);
    _keep(id);
    _look(changed: true);
    console.route.change(_place);
  }

  MetricsPlace get _place {
    final String? metric = _picks[_group];
    return MetricsPlace(
      server.serverId,
      group: metric != null && metricGroupOf(metric) == _group ? null : _group,
      metric: metric,
    );
  }

  void search(String query) {
    if (query == _query) return;
    _query = query;
    _look(changed: true);
  }

  void openSystem(bool open) {
    _systemOpen = open;
    notifyListeners();
  }

  void openFacts(bool open) {
    _factsOpen = open;
    notifyListeners();
  }

  Future<void> _readMaps() async {
    final IHeatmapClient? client = server.clientAs<IHeatmapClient>();
    if (client == null || _maps.isNotEmpty) return;
    try {
      final List<HeatmapSummary> maps = await client.heatmaps();
      if (disposed) return;
      _maps = <String>{for (final HeatmapSummary map in maps) map.id};
      _look(changed: true);
    } on Object {
      // Without them no row leads to the map. The map says why itself.
    }
  }

  void _look({bool changed = false}) {
    if (disposed) return;
    final ServerSnapshot? now = snapshot;
    if (now != null) _take(now);
    if (_shows) {
      _drive();
      _want();
      _wait();
    }
    final Object shape = _shapeNow();
    if (!changed && shape == _shape) return;
    _shape = shape;
    notifyListeners();
  }

  void _wait() {
    if (snapshot == null) return;
    if (ready) {
      _patience?.cancel();
      _patience = null;
    } else {
      _patience ??= Timer(_longest, () {
        _late = true;
        _look();
      });
    }
  }

  void _take(ServerSnapshot now) {
    if (_metric case final String id when !advanced) _kept.add(id);
    final MetricSource source = _source = MetricSource(
      snapshot: now,
      seen: _seen,
      modded: server.identity.modded,
      catalog: server.catalog.entries ?? const <MetricHistoryDescriptor>[],
      packs: server.supports<IPluginApiPackClient>()
          ? server.packs.catalog?.packs ?? const <PluginApiPack>[]
          : const <PluginApiPack>[],
      mounts: host?.mounts ?? const <EnvironmentMount>[],
      measured: host?.rates ?? const <String>{},
      kept: _kept,
    );
    final List<MetricHeading> own = source.headings(group, advanced: advanced);
    if (_metric == null) {
      // What it settles on stays, whatever the values do.
      _metric = _first(now, own) ?? _line?.id;
      if (_metric case final String id) _picks[_group] = id;
    }
    _headings = searching ? source.found(_query, advanced: advanced) : own;
    _matches = searching
        ? <int>[
            for (final MetricHeading heading in _headings) heading.lines.length,
          ].fold(0, (int all, int some) => all + some)
        : 0;
    _hidden = advanced || searching ? 0 : source.hidden(group);
    _line = switch (_metric) {
      final String id => source.lineOf(id),
      null => null,
    };
  }

  String? _first(ServerSnapshot now, List<MetricHeading> own) {
    final bool ticks = group == MetricGroup.ticks || group == MetricGroup.all;
    if (ticks && now.sampler(_tickTime) != null) return _tickTime;
    for (final MetricHeading heading in own) {
      for (final MetricLine line in heading.lines) {
        if (!line.missing) return line.id;
      }
    }
    return null;
  }

  /// Everything of the table and the chart that is not a value.
  Object _shapeNow() => <Object?>[
    snapshot == null,
    ready,
    group.name,
    advanced,
    _hidden,
    offers.length,
    if (_line case final MetricLine line) line.shape,
    for (final MetricHeading heading in _headings) ...<Object?>[
      heading.id,
      heading.title,
      for (final MetricLine line in heading.lines) line.shape,
    ],
  ].join('\n');

  /// The host facts are only read while something shows them.
  void _drive() {
    final HostWatch? host = this.host;
    if (host == null) return;
    final String? metric = _metric;
    final bool needed =
        group == MetricGroup.host ||
        group == MetricGroup.all ||
        searching ||
        metric != null && _groupOf(metric) == MetricGroup.host;
    needed ? host.facts.start() : host.facts.stop();
  }

  void _want() {
    final String? metric = _metric;
    final ChartRange range = server.ranges.within(offers);
    final Set<String> ids = <String>{
      if (metric != null && !madeHere(metric)) ...<String>[
        metric,
        ...companionsOf(metric),
      ],
    };
    final Object asked = (range, ids.join(' '));
    if (asked == _asked) return;
    _asked = asked;
    server.series?.want(ids, range);
  }

  /// What the server says about its machine, without what the rows have.
  List<HostSection> get facts => switch (host?.facts.value) {
    final EnvironmentInfo info => factList(
      info,
      measures: (String id) => snapshot?.sampler(id) != null,
    ),
    null => const <HostSection>[],
  };

  @override
  List<Watchable> get watches => <Watchable>[
    live,
    server.catalog,
    server.identity,
    console.preferences,
    console.frame,
  ];

  @override
  Object? get headerState => (
    group,
    advanced,
    _line?.id,
    _line?.name,
    offers.map((ChartRange range) => range.id).join(' '),
    server.catalog.absent,
    server.identity.modded,
    console.frame.fit,
  );
}
