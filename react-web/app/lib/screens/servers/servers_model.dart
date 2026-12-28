import 'dart:math' show max;

import '../../console.dart';
import '../../frame/live_marks.dart';
import '../../frame/place_view.dart';
import '../../model/compare.dart';
import '../../model/metric_polarity.dart';
import '../../model/reading.dart';
import '../../routes/place.dart';
import '../../state/server_live.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../state/standing.dart';
import '../../ui/table_plan.dart';
import 'server_facts.dart';

/// What the counts at the start of the header are of.
enum ServerCount {
  critical(Standing.critical),
  warning(Standing.warning),
  noAnswer(Standing.noAnswer),
  ended(Standing.ended);

  const ServerCount(this.standing);

  final Standing standing;

  bool holds(Standing standing) =>
      standing == this.standing ||
      this == noAnswer && standing == Standing.otherServer;
}

/// Where a server stands in the comparison.
typedef Ranked = ({int place, int? rank, double share, Reading reading});

/// How many servers there are, how they stand, and how many players they have.
typedef ServerCounts = ({
  int servers,
  int critical,
  int warning,
  int noAnswer,
  int ended,
  int? players,
});

final class ServersModel extends PlaceModel {
  ServersModel(this.console);

  static const TableSort _byNeed = TableSort('problem');
  static const String compareColumn = 'compare';
  static const String dock = 'server';

  final ReactConsole console;

  bool _shows = false;
  ServersPlace _place = const ServersPlace();
  ServerCount? _only;
  TableSort? _sort;
  List<ServerSession> _rows = const <ServerSession>[];
  Map<String, Ranked> _ranked = const <String, Ranked>{};
  Object? _said;
  ServerCounts _counts = (
    servers: 0,
    critical: 0,
    warning: 0,
    noAnswer: 0,
    ended: 0,
    players: null,
  );

  /// Tells when a server moved in the comparison.
  final Notifier ranks = Notifier();

  /// The sampler by which the servers are compared.
  String? get compare =>
      comparableMetrics.any(
        (ComparableMetric metric) => metric.id == _place.compare,
      )
      ? _place.compare
      : null;
  String? get tag => _place.tag;

  /// The server whose details show.
  ServerSession? get edited =>
      _place.edit == null ? null : console.fleet.sessionFor(_place.edit!);
  ServerCount? get only => _only;
  ServerCounts get counts => _counts;
  bool get advanced => console.preferences.advanced;

  /// The servers in the table, as they were paired.
  List<ServerSession> get rows => _rows;
  TableSort get sort =>
      _sort ??
      (compare == null
          ? _byNeed
          : TableSort(compareColumn, descending: highestFirst));

  /// Whether the best value of [compare] is the highest one.
  bool get highestFirst =>
      compare != null &&
      MetricPolarity.of(compare!) != MetricPolarity.lowerIsBetter;

  /// Every tag of a saved server.
  List<String> get tags => <String>{
    for (final ServerSession session in console.fleet.sessions)
      ...console.tags.tagsFor(session.serverId),
  }.toList()..sort();

  /// Null for a server without the value.
  Ranked? rankedOf(String id) => _ranked[console.live.server(id)?.serverKey];

  List<Watchable> get _sources => <Watchable>[
    console.live.all,
    console.alerts,
    console.fleet,
    console.tags,
    console.preferences,
  ];

  @override
  void open(ServersPlace place) {
    final String? before = compare;
    final String? editedBefore = _place.edit;
    _place = place;
    console.frame.listDetails = place.edit;
    if (compare != before) _sort = null;
    if (place.edit != editedBefore && edited != null) {
      console.frame.showDock(dock);
    }
    if (!_shows) {
      _shows = true;
      for (final Watchable each in _sources) {
        each.addListener(_look);
      }
    }
    _look();
    notifyListeners();
  }

  @override
  void close() {
    if (!_shows) return;
    _shows = false;
    for (final Watchable each in _sources) {
      each.removeListener(_look);
    }
  }

  void setSort(TableSort next) {
    _sort = next;
    notifyListeners();
  }

  /// Narrows the table to the rows of [count], and takes that back.
  void toggle(ServerCount count) {
    _only = _only == count ? null : count;
    _look();
    notifyListeners();
  }

  void setCompare(String? metric) => console.route.change(
    ServersPlace(compare: metric, tag: tag, edit: _place.edit),
  );

  void setTag(String? tag) => console.route.change(
    ServersPlace(compare: _place.compare, tag: tag, edit: _place.edit),
  );

  void edit(String? id) {
    console.route.change(
      ServersPlace(compare: _place.compare, tag: tag, edit: id),
    );
    if (id != null) console.frame.showDock(dock);
  }

  void _look() {
    if (advanced) {
      console.roles.ask(<String>[
        for (final ServerSession session in console.fleet.sessions)
          session.serverId,
      ]);
    }
    final List<ServerSession> tagged = <ServerSession>[
      for (final ServerSession session in console.fleet.sessions)
        if (tag == null || console.tags.tagsFor(session.serverId).contains(tag))
          session,
    ];
    _counts = _count(tagged);
    if (_only case final ServerCount only when _countOf(only) == 0) {
      _only = null;
    }
    _rows = switch (_only) {
      null => tagged,
      final ServerCount only => <ServerSession>[
        for (final ServerSession session in tagged)
          if (only.holds(standingOf(console, session.serverId))) session,
      ],
    };
    _rank();
    if (_state == _said) return;
    _said = _state;
    notifyListeners();
  }

  int _countOf(ServerCount count) => switch (count) {
    ServerCount.critical => _counts.critical,
    ServerCount.warning => _counts.warning,
    ServerCount.noAnswer => _counts.noAnswer,
    ServerCount.ended => _counts.ended,
  };

  /// The ones that are not zero, in the order of the header.
  List<(ServerCount, int)> get shownCounts => <(ServerCount, int)>[
    for (final ServerCount each in ServerCount.values)
      if (_countOf(each) case final int count when count > 0) (each, count),
  ];

  /// A server that was saved twice counts once, and so does a player on a
  /// server behind a proxy that counts as well.
  ServerCounts _count(List<ServerSession> sessions) {
    final Map<String, ServerSession> own = <String, ServerSession>{};
    final Map<ServerCount, Set<String>> found = <ServerCount, Set<String>>{
      for (final ServerCount each in ServerCount.values) each: <String>{},
    };
    for (final ServerSession session in sessions) {
      final String key = _keyOf(session);
      own.putIfAbsent(key, () => session);
      final Standing standing = standingOf(console, session.serverId);
      for (final ServerCount each in ServerCount.values) {
        if (each.holds(standing)) found[each]!.add(key);
      }
    }
    final Set<String> counted = <String>{
      for (final ServerSession session in sessions)
        if (playersOf(console, session.serverId) != null) session.serverId,
    };
    final Set<String> seen = <String>{};
    int? players;
    for (final ServerSession session in sessions) {
      if (counted.contains(session.credential.networkOf)) continue;
      final int? here = playersOf(console, session.serverId);
      if (here == null || !seen.add(_keyOf(session))) continue;
      players = (players ?? 0) + here;
    }
    return (
      servers: own.length,
      critical: found[ServerCount.critical]!.length,
      warning: found[ServerCount.warning]!.length,
      noAnswer: found[ServerCount.noAnswer]!.length,
      ended: found[ServerCount.ended]!.length,
      players: players,
    );
  }

  String _keyOf(ServerSession session) =>
      console.live.server(session.serverId)?.serverKey ?? session.serverId;

  void _rank() {
    final String? metric = compare;
    final Map<String, Ranked> next = <String, Ranked>{};
    if (metric != null) {
      final List<MetricReading> ranked = rankReadings(
        readMetric(<FleetServerLive>[
          for (final ServerSession session in _rows)
            ?console.live.server(session.serverId),
        ], metric),
        metric,
      );
      final List<int> places = competitionRanks(ranked);
      final bool races =
          ranked.length > 1 &&
          MetricPolarity.of(metric) != MetricPolarity.neutral;
      final double most = ranked.fold(
        0,
        (double most, MetricReading each) => max(most, each.sample.value),
      );
      for (final (int index, MetricReading each) in ranked.indexed) {
        next[console.live.server(each.id)!.serverKey] = (
          place: index,
          rank: races ? places[index] : null,
          share: most <= 0 ? 0 : max(0, each.sample.value) / most,
          reading: readingOf(each.sample, console.alerts.limits),
        );
      }
    }
    if (_told(next) == _told(_ranked)) return;
    _ranked = next;
    ranks.notifyListeners();
  }

  static String _told(Map<String, Ranked> ranked) => <String>[
    for (final MapEntry<String, Ranked> each in ranked.entries)
      '${each.key} ${each.value.place} ${each.value.rank} '
          '${each.value.share.toStringAsFixed(2)} '
          '${each.value.reading.text} ${each.value.reading.level.name}',
  ].join('\n');

  Object get _state => (tableState, headerState);

  /// Which rows and columns the table has.
  Object get tableState => (
    <String>[
      for (final ServerSession session in _rows)
        '${session.key} ${session.label}',
    ].join('\n'),
    sort,
    compare,
    tag,
    _only,
    _place.edit,
    advanced,
  );

  @override
  List<Watchable> get watches => <Watchable>[console.alerts];

  @override
  Object get headerState => (
    _counts,
    _only,
    compare,
    tag,
    tags.join('\n'),
    advanced,
    console.fleet.sessions.length,
    console.alerts.open.length,
    console.alerts.worstOf(),
  );

  @override
  Object? get dockState => edited?.key;

  @override
  void dispose() {
    if (disposed) return;
    close();
    ranks.dispose();
    super.dispose();
  }
}
