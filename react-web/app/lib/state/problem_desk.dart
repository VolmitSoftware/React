import 'package:arcane_ui/workbench.dart' show WorkTone;

import '../model/alert.dart';
import '../model/incident_status.dart';
import '../model/onset.dart';
import '../service/client_interfaces.dart';
import 'alert_desk.dart';
import 'live_board.dart';
import 'notifier.dart';
import 'polled.dart';
import 'server_live.dart';
import 'server_session.dart';

/// Something wrong with one server: an alert, an incident, or both when
/// they are about the same thing.
final class Problem {
  const Problem({
    required this.id,
    required this.title,
    required this.tone,
    required this.since,
    this.alert,
    this.incident,
    this.acknowledged = false,
  });

  /// The sampler of the alert, else the id of the incident. It stands in the
  /// address.
  final String id;
  final String title;
  final WorkTone tone;
  final Onset since;
  final FleetAlert? alert;
  final Incident? incident;
  final bool acknowledged;

  /// Null while it is open.
  DateTime? get endedAt => alert == null ? incident?.endedAt : null;

  IncidentLocation? get place => incident?.location;
}

/// The problems of one server from both sources: the limits of this browser
/// and the incidents that the server keeps.
///
/// The limits raise nothing for a server that does not answer. What was wrong
/// last stays until it does.
class ProblemDesk extends Notifier {
  ProblemDesk(this._session, this._alerts, this._live, PageSight sight) {
    final IIncidentClient? client = _session.clientAs<IIncidentClient>();
    if (client != null) {
      incidents = Polled<IncidentStatus>(
        client.incidents,
        every: const Duration(seconds: 5),
        sight: sight,
      )..addListener(_changed);
    }
    _alerts.addListener(_changed);
    _live.watch(_session.serverId).addListener(_look);
    _answers = _answersNow;
    _work();
  }

  /// The metrics that an incident of a kind is about, the likelier first.
  static List<String> _metricsOf(Incident incident) {
    final String kind = incident.latest.kind.toUpperCase();
    if (kind.contains('PRESSURE')) {
      return const <String>['incident-score', 'tick-time', 'ticks-per-second'];
    }
    if (kind.contains('TICK')) {
      return const <String>['tick-time', 'ticks-per-second'];
    }
    return const <String>[];
  }

  final ServerSession _session;
  final AlertDesk _alerts;
  final LiveBoard _live;
  late bool _answers;
  bool _silent = false;

  /// Null on a server that keeps no incidents. Runs between [hold] and
  /// [release].
  Polled<IncidentStatus>? incidents;
  int _holders = 0;

  List<Problem> _open = const <Problem>[];
  List<Problem> _earlier = const <Problem>[];

  /// Critical first, then the oldest.
  List<Problem> get open => _open;

  /// What ended or was acknowledged, the latest first.
  List<Problem> get earlier => _earlier;

  /// Reads the incidents as long as somebody shows them.
  void hold() {
    if (_holders++ == 0) incidents?.start();
  }

  void release() {
    if (--_holders == 0) incidents?.stop();
  }

  bool get _answersNow => switch (_live.server(_session.serverId)) {
    final FleetServerLive now => currentFleetSnapshot(now) != null,
    null => false,
  };

  void _look() {
    if (disposed || _answers == _answersNow) return;
    _changed();
  }

  void _changed() {
    if (disposed) return;
    final bool answers = _answersNow;
    _silent = !answers && (_silent || _answers);
    _answers = answers;
    if (_silent) return;
    _work();
    notifyListeners();
  }

  void _work() {
    final IncidentStatus? status = incidents?.value;
    final List<Incident> known = status == null
        ? const <Incident>[]
        : incidentsOf(status);
    final List<Incident> alone = known
        .where((Incident incident) => incident.open)
        .toList();
    final List<Problem> raised = <Problem>[
      for (final (FleetAlert alert, bool aside) in <(FleetAlert, bool)>[
        for (final FleetAlert alert in _alerts.of(_session.serverId))
          (alert, false),
        for (final FleetAlert alert in _alerts.acknowledged)
          if (alert.serverId == _session.serverId) (alert, true),
      ])
        _fromAlert(alert, _take(alone, alert), aside),
    ];
    _open = <Problem>[
      ...raised.where((Problem problem) => !problem.acknowledged),
      ...alone.map(_fromIncident),
    ]..sort(_byUrgency);
    _earlier = <Problem>[
      ...raised.where((Problem problem) => problem.acknowledged),
      for (final Incident incident in known)
        if (!incident.open) _fromIncident(incident),
    ];
  }

  static Incident? _take(List<Incident> alone, FleetAlert alert) {
    for (final Incident incident in alone) {
      if (!_metricsOf(incident).contains(alert.metricId)) continue;
      alone.remove(incident);
      return incident;
    }
    return null;
  }

  Problem _fromAlert(FleetAlert alert, Incident? incident, bool aside) =>
      Problem(
        id: alert.metricId,
        title: alert.title,
        tone: alert.severity == AlertSeverity.critical
            ? WorkTone.problem
            : WorkTone.warning,
        since: _firstOf(_alerts.onsetOf(alert), incident),
        alert: alert,
        incident: incident,
        acknowledged: aside,
      );

  /// A server may write an incident down long after the value passed the
  /// limit, or know of one from before the stored values.
  static Onset _firstOf(Onset passed, Incident? incident) =>
      incident != null && incident.startedAt.isBefore(passed.at)
      ? Onset(incident.startedAt, exact: true)
      : passed;

  static Problem _fromIncident(Incident incident) => Problem(
    id: incident.id,
    title: incident.start.title,
    tone: incident.start.severity.toUpperCase() == 'CRITICAL'
        ? WorkTone.problem
        : WorkTone.warning,
    since: Onset(incident.startedAt, exact: true),
    incident: incident,
  );

  static int _byUrgency(Problem a, Problem b) {
    final int rank = b.tone.index.compareTo(a.tone.index);
    return rank != 0 ? rank : a.since.at.compareTo(b.since.at);
  }

  @override
  void dispose() {
    if (disposed) return;
    _alerts.removeListener(_changed);
    _live.watch(_session.serverId).removeListener(_look);
    incidents?.dispose();
    super.dispose();
  }
}

/// The one with [id], which may be the id of its incident.
Problem? problemIn(Iterable<Problem> problems, String id) => problems
    .where((Problem each) => each.id == id || each.incident?.id == id)
    .firstOrNull;
