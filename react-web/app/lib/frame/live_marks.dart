import 'package:arcane_ui/arcane_ui.dart';

import '../console.dart';
import '../state/server_live.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';
import '../state/standing.dart';
import '../ui/follow.dart';
import '../ui/marks.dart';

/// How the server with [id] stands now.
Standing standingOf(ReactConsole console, String id) {
  final FleetServerLive? server = console.live.server(id);
  return server == null
      ? Standing.checking
      : Standing.of(server, console.alerts.worstOf(id));
}

/// The mark of a server that keeps itself right.
class LiveMark extends StatelessWidget {
  const LiveMark(this.server, {super.key});

  final ServerSession server;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<Standing>(
      of: <Watchable>[console.live.watch(server.serverId), console.alerts],
      pick: () => standingOf(console, server.serverId),
      builder: (BuildContext context, Standing now) => StandingMark(now),
    );
  }
}
