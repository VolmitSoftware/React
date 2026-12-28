import '../../console.dart';
import '../../frame/place_view.dart';
import '../../model/alert.dart';
import '../../routes/place.dart';
import '../../state/server_live.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../state/standing.dart';

/// Why the list has no open alert.
enum NoAlerts {
  /// All is well.
  none,

  /// Some that the filters leave out.
  filtered,

  /// The servers have not said anything yet.
  waiting,

  /// Not one server answers.
  silent,
}

final class AlertsModel extends PlaceModel {
  AlertsModel(this.console);

  final ReactConsole console;

  AlertsPlace _place = const AlertsPlace();
  bool _acknowledgedOpen = false;

  AlertSeverity? get severity => _place.severity;

  /// The id of the server whose alerts show.
  String? get server => _place.server;
  ServerSession? get serverSession =>
      server == null ? null : console.fleet.sessionFor(server!);
  bool get filters => severity != null || server != null;
  bool get acknowledgedOpen => _acknowledgedOpen;

  @override
  void open(AlertsPlace place) {
    _place = place;
    notifyListeners();
  }

  @override
  void close() {}

  void show({AlertSeverity? severity, String? server}) =>
      console.route.change(AlertsPlace(severity: severity, server: server));

  set acknowledgedOpen(bool next) {
    _acknowledgedOpen = next;
    notifyListeners();
  }

  /// Critical first, then the oldest.
  List<FleetAlert> get openAlerts => _filtered(console.alerts.open);
  List<FleetAlert> get acknowledged => _filtered(console.alerts.acknowledged);

  List<FleetAlert> _filtered(List<FleetAlert> alerts) {
    // Of two entries for one server only one has the alerts.
    final String? key = server == null
        ? null
        : console.live.server(server!)?.serverKey;
    return <FleetAlert>[
      for (final FleetAlert alert in alerts)
        if ((severity == null || alert.severity == severity) &&
            (server == null ||
                alert.serverId == server ||
                key != null &&
                    console.live.server(alert.serverId)?.serverKey == key))
          alert,
    ];
  }

  /// What to say in place of open alerts.
  NoAlerts get reason {
    if (console.alerts.open.isNotEmpty) return NoAlerts.filtered;
    final List<FleetServerLive> servers = console.live.servers;
    if (servers.any(
      (FleetServerLive each) => currentFleetSnapshot(each) != null,
    )) {
      return filters ? NoAlerts.filtered : NoAlerts.none;
    }
    return servers.every(
          (FleetServerLive each) => switch (Link.of(each)) {
            Link.live || Link.checking => false,
            Link.noAnswer || Link.ended || Link.otherServer => true,
          },
        )
        ? NoAlerts.silent
        : NoAlerts.waiting;
  }

  /// The rows and what stands around them. A value changes in its row alone.
  Object get tableState => (
    _stateOf(openAlerts),
    _stateOf(acknowledged),
    reason,
    _acknowledgedOpen,
    severity,
    server,
  );

  static String _stateOf(List<FleetAlert> alerts) => <String>[
    for (final FleetAlert alert in alerts)
      '${alert.key} ${alert.severity.name} ${alert.threshold} '
          '${alert.serverName}',
  ].join('\n');

  @override
  List<Watchable> get watches => <Watchable>[console.alerts, console.fleet];

  @override
  Object get headerState => (
    _stateOf(console.alerts.open),
    severity,
    server,
    <String>[
      for (final ServerSession session in console.fleet.sessions)
        '${session.serverId} ${session.label}',
    ].join('\n'),
  );
}
