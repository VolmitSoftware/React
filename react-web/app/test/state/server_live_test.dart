import 'package:react_web/model/sampler_sample.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/state/connection_manager.dart' show ConnState;
import 'package:react_web/state/server_live.dart';
import 'package:test/test.dart';

import '../support/snapshots.dart';

void main() {
  final ServerSnapshot values = testSnapshot(<SamplerSample>[
    testSample('ticks-per-second', 20),
  ]);
  FleetServerLive server(ConnState state, {String? fingerprint}) =>
      FleetServerLive(
        id: 's1',
        name: 'Survival',
        state: state,
        snapshot: values,
        fingerprint: fingerprint,
      );

  test('should keep values that nobody confirms apart from current ones', () {
    expect(currentFleetSnapshot(server(ConnState.live)), same(values));
    expect(currentFleetSnapshot(server(ConnState.connecting)), isNull);
    expect(currentFleetSnapshot(server(ConnState.offline)), isNull);
  });

  test('should know two pairings of one server by its fingerprint', () {
    expect(server(ConnState.live, fingerprint: 'fp').serverKey, 'fp');
    expect(server(ConnState.live, fingerprint: '').serverKey, 'entry:s1');
    expect(server(ConnState.live).serverKey, 'entry:s1');
  });
}
