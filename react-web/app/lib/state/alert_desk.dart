import 'dart:async';

import 'package:clock/clock.dart';

import '../model/alert.dart';
import '../model/alert_thresholds.dart';
import '../model/health.dart';
import '../model/metric_history.dart';
import '../model/onset.dart';
import '../model/reading.dart';
import '../model/sampler_sample.dart';
import '../model/server_snapshot.dart';
import '../service/client_interfaces.dart';
import 'alert_store.dart';
import 'fleet_manager.dart';
import 'server_live.dart';
import 'live_board.dart';
import 'notifier.dart';
import 'open_alerts.dart';
import 'server_session.dart';
import 'undo.dart';

/// Every alert of every server. All numbers of open problems in the app come
/// from here, so they never differ. Tells when what a person reads changes.
class AlertDesk extends Notifier {
  AlertDesk({required this._fleet, required this._live, required this._store}) {
    _live.now.addListener(_look);
    _look();
  }

  /// How long a server may have been silent before its next report says
  /// nothing about when an alert began.
  static const Duration _gap = Duration(seconds: 30);

  final FleetManager _fleet;
  final LiveBoard _live;
  final AlertStore _store;

  List<FleetAlert> _open = const <FleetAlert>[];
  List<FleetAlert> _acknowledged = const <FleetAlert>[];
  Map<String, FleetServerLive> _speaking = const <String, FleetServerLive>{};
  final Map<String, Onset> _onsets = <String, Onset>{};
  final Map<String, DateTime> _reported = <String, DateTime>{};
  int _asked = 0;
  Object _shown = const Object();

  /// Critical first, then the oldest.
  List<FleetAlert> get open => _open;

  /// Those that a person has put aside. One comes back when it ended and
  /// was raised again.
  List<FleetAlert> get acknowledged => _acknowledged;

  /// The open alerts of the entry [serverId]. Of two entries for the same
  /// server both have them.
  List<FleetAlert> of(String serverId) {
    final String speaker = _speakerOf(serverId);
    return <FleetAlert>[
      for (final FleetAlert alert in _open)
        if (alert.serverId == speaker) alert,
    ];
  }

  /// Of one server, or of all without [serverId].
  AlertSeverity? worstOf([String? serverId]) =>
      (serverId == null ? _open : of(serverId)).firstOrNull?.severity;

  String _speakerOf(String serverId) {
    final String? key = _live.server(serverId)?.serverKey;
    return key == null ? serverId : _speaking[key]?.id ?? serverId;
  }

  Undo acknowledge(Iterable<FleetAlert> alerts) {
    final List<String> keys = <String>[
      for (final FleetAlert alert in alerts) alert.key,
    ];
    _store.acknowledge(keys);
    _look();
    return Undo(() {
      _store.reopen(keys);
      _look();
    });
  }

  void reopen(FleetAlert alert) {
    _store.reopen(<String>[alert.key]);
    _look();
  }

  AlertThresholds get limits => _store.thresholds;

  Undo setLimits(AlertThresholds next) {
    final AlertThresholds before = _store.thresholds;
    _store.thresholds = next;
    _look();
    return Undo(() {
      _store.thresholds = before;
      _look();
    });
  }

  /// Since when [alert] stands. The first time this page saw it, until the
  /// server's stored values say more.
  Onset onsetOf(FleetAlert alert) =>
      _onsets[alert.key] ?? Onset(alert.firstSeen, exact: false);

  /// Whether an onset may still change with an answer that is on its way.
  bool get asking => _asked > 0;

  /// Takes over what another tab has written.
  void reload() {
    _store.reload();
    _look();
  }

  /// Reads everything again and tells, also when only the language changed.
  void retell() {
    _shown = const Object();
    _look();
  }

  void _look() {
    if (disposed) return;
    final DateTime now = clock.now();
    final List<FleetServerLive> servers = _live.servers;
    _speaking = speakingEntries(servers);
    final List<FleetAlert> raised = openFleetAlerts(servers, _store);
    final Set<String> keys = <String>{
      for (final FleetAlert alert in raised) alert.key,
    };
    final Set<String> reporting = <String>{
      for (final FleetServerLive server in _speaking.values)
        if (currentFleetSnapshot(server) != null) server.id,
    };
    _onsets.removeWhere(
      (String key, Onset _) =>
          !keys.contains(key) &&
          reporting.contains(key.substring(0, key.indexOf('/'))),
    );
    for (final FleetAlert alert in raised) {
      if (_onsets.containsKey(alert.key)) continue;
      final DateTime? before = _reported[alert.serverId];
      if (before != null && now.difference(before) < _gap) {
        _onsets[alert.key] = Onset(now, exact: true);
      } else {
        _onsets[alert.key] = Onset(now, exact: false);
        unawaited(_askOnset(alert));
      }
    }
    for (final String id in reporting) {
      _reported[id] = now;
    }
    _open = <FleetAlert>[
      for (final FleetAlert alert in raised)
        if (!_store.isAcknowledged(alert.key)) alert,
    ]..sort(_byUrgency);
    _acknowledged = <FleetAlert>[
      for (final FleetAlert alert in raised)
        if (_store.isAcknowledged(alert.key)) alert,
    ]..sort(_byUrgency);
    _tell();
  }

  int _byUrgency(FleetAlert a, FleetAlert b) {
    final int rank = alertSeverityRank(b.severity)
        .compareTo(alertSeverityRank(a.severity));
    if (rank != 0) return rank;
    final int age = onsetOf(a).at.compareTo(onsetOf(b).at);
    if (age != 0) return age;
    final int name = a.serverName.compareTo(b.serverName);
    return name != 0 ? name : a.metricId.compareTo(b.metricId);
  }

  /// The value of [alert] as a person reads it: "8.4", "119 ms".
  String valueText(FleetAlert alert) {
    final ServerSnapshot? snapshot = _live.server(alert.serverId)?.snapshot;
    final SamplerSample? sample = snapshot?.sampler(alert.metricId);
    return readingOf(sample).text;
  }

  void _tell() {
    final String shown = <String>[
      for (final FleetAlert alert in <FleetAlert>[..._open, ..._acknowledged])
        '${alert.key} ${alert.serverName} ${alert.severity.name} '
            '${valueText(alert)} ${onsetOf(alert).hashCode}',
      '${_open.length} $asking',
      '${identityHashCode(_store.thresholds)}',
    ].join('\n');
    if (shown == _shown) return;
    _shown = shown;
    notifyListeners();
  }

  Future<void> _askOnset(FleetAlert alert) async {
    final ServerSession? session = _fleet.sessionFor(alert.serverId);
    final HealthMetric? metric = HealthMetric.ofSampler(alert.metricId);
    final IHistoryClient? history = session?.clientAs<IHistoryClient>();
    final DateTime? serverTime = session?.connection.latestSnapshot?.at;
    if (metric == null || history == null || serverTime == null) return;
    final Duration ahead = clock.now().difference(serverTime);
    final AlertThresholds limits = _store.thresholds;
    _asked++;
    try {
      final MetricHistoryPage page = await history.historyPage(
        ids: <String>[alert.metricId],
        from: serverTime.subtract(const Duration(hours: 1)),
        to: serverTime.add(const Duration(milliseconds: 1)),
        maxPoints: 240,
        pageSize: 256,
      );
      final Onset? found = onsetIn(
        page.series.firstOrNull?.points ?? const <MetricHistoryPoint>[],
        (double value) =>
            metricHealth(metric, value, limits) != HealthLevel.healthy,
      );
      if (disposed || found == null || !_onsets.containsKey(alert.key)) return;
      _onsets[alert.key] = found.shifted(ahead);
      _open.sort(_byUrgency);
    } on Object {
      // Without stored values the first sight of this page stands.
    } finally {
      _asked--;
      if (!disposed) _tell();
    }
  }

  @override
  void dispose() {
    if (disposed) return;
    _live.now.removeListener(_look);
    super.dispose();
  }
}
