/// How a server stands, in the few words that every place uses for it.
library;

import 'package:arcane_ui/workbench.dart' show WorkTone;

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/alert.dart';
import 'connection_manager.dart';
import 'server_live.dart';

/// The connection alone.
enum Link {
  live,
  checking,
  noAnswer,
  ended,
  otherServer;

  static Link of(FleetServerLive server) => switch (server.access) {
    ConnAccess.revoked => ended,
    ConnAccess.wrongServer => otherServer,
    ConnAccess.granted => switch (server.state) {
      ConnState.live => live,
      ConnState.connecting || ConnState.degraded => checking,
      ConnState.offline => noAnswer,
    },
  };

  String get text => reactorText(switch (this) {
    live => SharedText.linkOnline,
    checking => SharedText.startChecking,
    noAnswer => SharedText.linkNotReachable,
    ended => SharedText.pairEndedState,
    otherServer => SharedText.linkOtherServer,
  });
}

/// The connection and the worst open alert in one, in the order in which a
/// server needs a person.
enum Standing {
  ended(WorkTone.warning, SharedText.pairEndedState),
  otherServer(WorkTone.problem, SharedText.linkOtherServer),
  noAnswer(WorkTone.problem, SharedText.linkNotReachable),
  critical(WorkTone.problem, SharedText.statusCritical),
  warning(WorkTone.warning, SharedText.commonWarning),
  checking(WorkTone.neutral, SharedText.startChecking),
  waiting(WorkTone.neutral, SharedText.stateFirstValues),
  healthy(WorkTone.success, SharedText.commonHealthy);

  const Standing(this.tone, this._text);

  final WorkTone tone;
  final SharedText _text;

  String get text => reactorText(_text);

  /// [worst] is the worst open alert of the server.
  static Standing of(FleetServerLive server, AlertSeverity? worst) {
    switch (Link.of(server)) {
      case Link.ended:
        return ended;
      case Link.otherServer:
        return otherServer;
      case Link.noAnswer:
        return noAnswer;
      case Link.checking:
        if (currentFleetSnapshot(server) == null) return checking;
      case Link.live:
        if (server.snapshot == null) return waiting;
    }
    return switch (worst) {
      AlertSeverity.critical => critical,
      AlertSeverity.warning => warning,
      AlertSeverity.info || null => healthy,
    };
  }
}
