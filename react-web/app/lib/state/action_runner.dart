import 'dart:async';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/action_descriptor.dart';
import '../routes/place.dart';
import '../routes/route_state.dart';
import 'actions_controller.dart';
import 'messages.dart';
import 'server_session.dart';
import 'use_counts.dart';

/// Whether [action] has to ask something before it runs.
bool asksFirst(ActionDescriptor action) =>
    action.destructive || action.params.isNotEmpty;

/// Queues actions and says what became of them, also when the person has
/// gone to another place by then.
class ActionRunner {
  ActionRunner(this._route, this._messages, this._used);

  final RouteState _route;
  final Messages _messages;
  final UseCounts _used;

  /// Queues [action] and answers with the error, if any. [quiet] leaves the
  /// error to the caller, such as a dialog that shows it itself.
  Future<Object?> run(
    ServerSession server,
    ActionDescriptor action, {
    Map<String, Object?> values = const <String, Object?>{},
    bool quiet = false,
  }) async {
    final ActionsController runs = server.actions;
    final Object? error = await runs.execute(
      action.id,
      values,
      action.destructive,
    );
    if (error != null) {
      if (!quiet) {
        _messages.failed(
          _id(server, action),
          reactorText(SharedText.toastActionFailed, <String, Object?>{
            'action': action.name,
            'server': shortName(server.label),
          }),
          error: error,
        );
      }
      return error;
    }
    _used.count(action.id);
    _messages.done(
      _id(server, action),
      reactorText(SharedText.toastQueued, <String, Object?>{
        'action': action.name,
      }),
    );
    _follow(server, action, runs.recent.first.ticketId);
    return null;
  }

  static String _id(ServerSession server, ActionDescriptor action) =>
      'action ${server.serverId} ${action.id}';

  void _follow(ServerSession server, ActionDescriptor action, String ticket) {
    final ActionsController runs = server.actions;
    void look() {
      final ActionExecution? run = runs.recent
          .where((ActionExecution each) => each.ticketId == ticket)
          .firstOrNull;
      if (run != null && !run.state.finished) return;
      runs.removeListener(look);
      if (run == null) return;
      final Place place = _route.place;
      if (place is ConsolePlace && place.serverId == server.serverId) return;
      final Map<String, Object?> names = <String, Object?>{
        'action': action.name,
        'server': shortName(server.label),
      };
      final MessageAction open = MessageAction(
        reactorText(SharedText.startOpen),
        () => _route.go(ConsolePlace(server.serverId)),
      );
      if (run.state == ActionTicketState.done) {
        _messages.done(
          _id(server, action),
          reactorText(SharedText.toastActionDone, names),
          action: open,
        );
      } else {
        _messages.failed(
          _id(server, action),
          reactorText(SharedText.toastActionFailed, names),
          retry: open,
        );
      }
    }

    runs.addListener(look);
  }
}
