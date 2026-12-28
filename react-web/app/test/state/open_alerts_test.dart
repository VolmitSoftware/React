library;

import 'package:react_web/model/alert.dart';
import 'package:react_web/state/alert_store.dart';
import 'package:react_web/state/connection_manager.dart';
import 'package:react_web/state/server_live.dart';
import 'package:react_web/state/memory_fleet_storage.dart';
import 'package:react_web/state/open_alerts.dart';
import 'package:test/test.dart';

import '../support/snapshots.dart';

final FleetServerLive _critical = liveServer(
  'b',
  'Beta',
  samplers: <String, double>{'ticks-per-second': 5.0},
);
final FleetServerLive _healthy = liveServer(
  'a',
  'Alpha',
  samplers: <String, double>{'ticks-per-second': 20.0},
);

void main() {
  group('openFleetAlerts', () {
    test('raises alerts from live servers only', () {
      final List<FleetAlert> open = openFleetAlerts(<FleetServerLive>[
        _healthy,
        _critical,
        liveServer(
          'd',
          'Cached',
          state: ConnState.offline,
          samplers: <String, double>{'ticks-per-second': 5.0},
        ),
      ], AlertStore(InMemoryFleetStorage()));

      expect(open, hasLength(1));
      expect(open.single.serverId, 'b');
      expect(open.single.severity, AlertSeverity.critical);
    });

    test('keeps a degraded server with its last snapshot', () {
      final List<FleetAlert> open = openFleetAlerts(<FleetServerLive>[
        liveServer(
          'b',
          'Beta',
          state: ConnState.degraded,
          samplers: <String, double>{'ticks-per-second': 5.0},
        ),
      ], AlertStore(InMemoryFleetStorage()));

      expect(open, hasLength(1));
    });

    test('counts a server that was paired twice once, from live data', () {
      final List<FleetAlert> open = openFleetAlerts(<FleetServerLive>[
        liveServer(
          'old',
          'Beta',
          state: ConnState.offline,
          samplers: <String, double>{'ticks-per-second': 5.0},
          fingerprint: 'fp-beta',
        ),
        liveServer(
          'new',
          'Beta',
          samplers: <String, double>{'ticks-per-second': 5.0},
          fingerprint: 'fp-beta',
        ),
      ], AlertStore(InMemoryFleetStorage()));

      expect(open.map((FleetAlert alert) => alert.serverId), <String>['new']);
    });
  });
}
