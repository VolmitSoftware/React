import 'package:clock/clock.dart';

import '../model/alert.dart';
import '../model/server_snapshot.dart';
import 'alert_engine.dart';
import 'alert_store.dart';
import 'server_live.dart';

/// The entry that speaks for each server, by [FleetServerLive.serverKey]: of
/// two pairings with the same server the one with live data.
Map<String, FleetServerLive> speakingEntries(List<FleetServerLive> servers) {
  final Map<String, FleetServerLive> speaking = <String, FleetServerLive>{};
  for (final FleetServerLive server in servers) {
    final FleetServerLive? current = speaking[server.serverKey];
    if (current == null ||
        (currentFleetSnapshot(current) == null &&
            currentFleetSnapshot(server) != null)) {
      speaking[server.serverKey] = server;
    }
  }
  return speaking;
}

/// Every alert that [servers] raise under the saved limits, also the
/// acknowledged ones. A server paired twice raises them once.
List<FleetAlert> openFleetAlerts(
  List<FleetServerLive> servers,
  AlertStore store,
) {
  final Map<String, FleetServerLive> speaking = speakingEntries(servers);
  return store.reconcile(
    AlertEngine.computeFleet(
      servers: <({String id, String name, ServerSnapshot? snapshot})>[
        for (final FleetServerLive server in speaking.values)
          (
            id: server.id,
            name: server.name,
            snapshot: currentFleetSnapshot(server),
          ),
      ],
      thresholds: store.thresholds,
      now: clock.now(),
    ),
    reporting: <String>{
      for (final FleetServerLive server in speaking.values)
        if (currentFleetSnapshot(server) != null) server.id,
    },
  );
}
