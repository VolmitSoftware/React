import '../model/server_snapshot.dart';
import 'connection_manager.dart';

class FleetServerLive {
  final String id;
  final String name;
  final ConnState state;
  final ServerSnapshot? snapshot;
  final DateTime? lastSeen;
  final String? fingerprint;
  final ConnAccess access;

  const FleetServerLive({
    required this.id,
    required this.name,
    required this.state,
    this.snapshot,
    this.lastSeen,
    this.fingerprint,
    this.access = ConnAccess.granted,
  });

  /// Entries paired to the same server share this key; rollups count each
  /// server once.
  String get serverKey =>
      fingerprint == null || fingerprint!.isEmpty ? 'entry:$id' : fingerprint!;
}

ServerSnapshot? currentFleetSnapshot(FleetServerLive server) {
  if (server.state == ConnState.connecting ||
      server.state == ConnState.offline) {
    return null;
  }
  return server.snapshot;
}
