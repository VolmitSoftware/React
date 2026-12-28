import 'dart:async';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../model/action_descriptor.dart';
import '../../routes/place.dart';
import '../../state/actions_controller.dart';
import '../../state/connection_manager.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../ui/gate.dart';
import 'command_model.dart';
import 'log_model.dart';

final class ConsoleModel extends PlaceModel {
  ConsoleModel(this.console, this.server)
    : log = LogModel(console, server),
      command = CommandModel(server);

  static const String dockId = 'console';

  final ReactConsole console;
  final ServerSession server;
  final LogModel log;
  final CommandModel command;

  bool _shown = false;
  List<String> _order = const <String>[];
  String? _asked;
  bool _answers = false;
  String? _pointed;
  int _points = 0;
  String? _open;

  ActionsController get _runs => server.actions;
  Watchable get _live => console.live.watch(server.serverId);

  @override
  void open(ConsolePlace place) {
    if (!_shown) {
      _shown = true;
      _order = const <String>[];
      _runs.addListener(_look);
      _live.addListener(_look);
      console.roles.addListener(_look);
      log.open();
    }
    _asked = place.action;
    _look();
  }

  @override
  void close() {
    if (!_shown) return;
    _shown = false;
    _asked = null;
    _runs.removeListener(_look);
    _live.removeListener(_look);
    console.roles.removeListener(_look);
    log.close();
  }

  /// What the server offers, with the most used first. The order holds until
  /// the person comes back, so that a run moves nothing under the pointer.
  List<ActionDescriptor> get actions {
    final Map<String, ActionDescriptor> known = <String, ActionDescriptor>{
      for (final ActionDescriptor action in _runs.actions) action.id: action,
    };
    return <ActionDescriptor>[
      for (final String id in _order) ?known.remove(id),
      ...known.values,
    ];
  }

  ActionDescriptor? actionOf(String id) => _runs.actions
      .where((ActionDescriptor action) => action.id == id)
      .firstOrNull;

  /// The run whose message shows.
  String? get openRun => _open;

  void toggleRun(String ticketId) {
    _open = _open == ticketId ? null : ticketId;
    notifyListeners();
  }

  /// The action that the address asked for and that may not run, for the
  /// focus.
  String? get pointed => _pointed;
  int get points => _points;

  void _look() {
    if (_order.isEmpty && _runs.actions.isNotEmpty) {
      _order = <String>[
        for (final ActionDescriptor action in console.used.order(_runs.actions))
          action.id,
      ];
      notifyListeners();
    }
    if (_asked == null || _answers || !_runs.hasValue) return;
    if (server.connection.state != ConnState.live) return;
    _answers = true;
    // The address changes, and that must not happen while it is being read.
    scheduleMicrotask(_answer);
  }

  /// Opens what the address asks for, once: Back and a reload do not ask
  /// again.
  void _answer() {
    _answers = false;
    final String? id = _asked;
    if (id == null || !_shown || disposed) return;
    _asked = null;
    console.route.change(ConsolePlace(server.serverId));
    final ActionDescriptor? action = actionOf(id);
    if (action == null) return;
    if (grantFor(server, needOf(action)) is Allowed) {
      console.runAction(server, action, asks: true);
      return;
    }
    console.frame.showDock(dockId);
    _pointed = id;
    _points++;
    notifyListeners();
  }

  @override
  List<Watchable> get watches => <Watchable>[
    log,
    ...grantSources(console, server),
  ];

  @override
  Object? get headerState => (
    log.lines.count,
    log.lines.shown.length,
    log.query,
    log.levels,
    log.paused,
    log.held,
    log.dropped,
    log.reconnecting,
    log.stale?.readAt,
    log.error,
    log.grant is Allowed,
  );

  @override
  void dispose() {
    close();
    log.dispose();
    command.dispose();
    super.dispose();
  }
}
