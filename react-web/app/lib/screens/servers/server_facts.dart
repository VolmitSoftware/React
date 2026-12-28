/// What the lists of servers say about one of them, in the same words.
library;

import 'package:clock/clock.dart';

import '../../console.dart';
import '../../frame/live_marks.dart';
import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/alert.dart';
import '../../model/network_info.dart';
import '../../model/onset.dart';
import '../../model/sampler_sample.dart';
import '../../model/server_snapshot.dart';
import '../../routes/place.dart';
import '../../state/server_live.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../state/standing.dart';

/// The metrics whose value has a column beside the problem.
const Set<String> _inColumns = <String>{'ticks-per-second', 'tick-time'};

/// The values of [id] that somebody confirms now.
ServerSnapshot? snapshotOf(ReactConsole console, String id) =>
    switch (console.live.server(id)) {
      final FleetServerLive server => currentFleetSnapshot(server),
      null => null,
    };

int? playersOf(ReactConsole console, String id) =>
    switch (snapshotOf(console, id)?.sampler('players')) {
      final SamplerSample sample => sample.value.round(),
      null => null,
    };

String playersText(int count) => count == 1
    ? reactorText(ServersText.serversOnePlayer)
    : reactorText(SharedText.countPlayers, <String, Object?>{'count': count});

/// "Low TPS +2", "No answer", "Healthy", or for a proxy "2 of 3 servers
/// online".
String problemText(ReactConsole console, ServerSession session) {
  final Standing standing = standingOf(console, session.serverId);
  switch (standing) {
    case Standing.critical || Standing.warning:
      final List<FleetAlert> alerts = console.alerts.of(session.serverId);
      final FleetAlert worst = alerts.first;
      return inOneLine(<String>[
        worst.title,
        if (!_inColumns.contains(worst.metricId))
          console.alerts.valueText(worst),
        if (alerts.length > 1) '+${alerts.length - 1}',
      ], between: ' ');
    case Standing.healthy:
      if (console.network.of(session.serverId)?.value
          case final NetworkInfo network) {
        return reactorText(ServersText.serversOnline, <String, Object?>{
          'online': onlineIn(network),
          'total': network.servers.length,
        });
      }
    case Standing.ended ||
        Standing.otherServer ||
        Standing.noAnswer ||
        Standing.checking ||
        Standing.waiting:
      break;
  }
  return standing.text;
}

int onlineIn(NetworkInfo network) => network.servers
    .where((NetworkServer each) => each.status == NetworkServerStatus.online)
    .length;

/// Since when the server stands as [problemText] says. Null where nobody
/// knows, and for one without a problem.
Onset? problemSince(ReactConsole console, ServerSession session) {
  final String id = session.serverId;
  switch (standingOf(console, id)) {
    case Standing.critical || Standing.warning:
      return console.alerts.onsetOf(console.alerts.of(id).first);
    case Standing.noAnswer:
      final DateTime? answered = console.live.server(id)?.lastSeen;
      if (answered != null) return Onset(answered, exact: true);
      if (_seenByProxy(console, session) case final DateTime seen) {
        return Onset(seen, exact: true);
      }
      final DateTime? silent = console.live.silentSince(id);
      return silent == null ? null : Onset(silent, exact: false);
    case Standing.ended:
      final DateTime? end = session.credential.expiresAt;
      return end == null || end.isAfter(clock.now())
          ? null
          : Onset(end, exact: true);
    case Standing.otherServer ||
        Standing.checking ||
        Standing.waiting ||
        Standing.healthy:
      return null;
  }
}

/// When the proxy in front of the server last heard from it.
DateTime? _seenByProxy(ReactConsole console, ServerSession session) {
  final NetworkInfo? network = console.network
      .of(session.credential.networkOf ?? '')
      ?.value;
  for (final NetworkServer each
      in network?.servers ?? const <NetworkServer>[]) {
    if (each.name == session.credential.networkServer) return lastContact(each);
  }
  return null;
}

/// When [server] last spoke to its proxy.
DateTime? lastContact(NetworkServer? server) => switch (server?.lastSeenMs) {
  final int at when at > 0 => DateTime.fromMillisecondsSinceEpoch(at),
  _ => null,
};

/// Now of the server, with its worst problem picked.
NowPlace nowOf(ReactConsole console, String id) =>
    NowPlace(id, problem: console.alerts.of(id).firstOrNull?.metricId);

/// Servers behind a proxy have its pairing.
PairPlace pairAgain(ServerSession session) =>
    PairPlace(server: session.credential.networkOf ?? session.serverId);

/// Whatever a row of the server shows changes with one of these.
List<Watchable> factsOf(ReactConsole console, ServerSession session) =>
    <Watchable>[
      console.live.watch(session.serverId),
      console.alerts,
      session.identity,
      console.network,
      ?console.network.of(session.serverId),
    ];
