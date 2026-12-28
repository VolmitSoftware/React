import 'package:react_web/model/snapshot.dart' show SnapshotKind;
import 'package:react_web/routes/place.dart' show SnapshotPlace, TuningPlace;
import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:react_web/service/happy_eyeballs_client.dart' show RelayPath;
import 'package:test/test.dart';

import '../support/screen_tester.dart';
import '../support/test_server_key.dart';

/// The page of a server that only the relay leads to.
void main() {
  late TestServerKey key;

  setUpAll(() async => key = await TestServerKey.create());

  TestServer relayed() => TestServer.named('Survival', relayKey: key);

  /// The id of the oldest profile that [server] keeps.
  String profileOf(TestServer server) =>
      (server.answers['snapshots']! as List<Object?>)
              .cast<SampleJson>()
              .map((SampleJson each) => each['meta']! as SampleJson)
              .firstWhere(
                (SampleJson meta) => meta['kind'] == SnapshotKind.profile.name,
              )['id']!
          as String;

  test('answers that take longer than two seconds still arrive', () {
    final TestServer server = relayed();
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[server],
      address: '/server/s1/plugins',
    )..wait();
    expect(tester.console.fleet.sessions.single.activePath, RelayPath.relay);

    // A server that is reached directly has two seconds.
    server.delays['features'] = const Duration(seconds: 5);
    tester.go(const TuningPlace('s1'));
    tester.wait(const Duration(seconds: 3));
    tester.page.text('Loading features').mustExist();
    tester.wait(const Duration(seconds: 3));
    tester.page.role('switch', 'Entity Trimmer').mustExist();
  });

  test('a snapshot opens from its pieces', () {
    final TestServer server = relayed();
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[server],
      address: '/server/s1/profiler?tab=snapshots',
    )..wait();
    tester
      ..go(SnapshotPlace('s1', profileOf(server)))
      ..wait();
    tester.page.text('MythicMobs').mustExist();
  });

  test('one that is too large for the browser can still be saved', () {
    final TestServer server = relayed();
    final TestHost host = TestHost(
      servers: <TestServer>[server],
      address: '/server/s1/profiler?tab=snapshots',
    )..unpacksTo = 128 * 1024 * 1024 + 1;
    final ScreenTester tester = ScreenTester.open(host: host)..wait();
    tester
      ..go(SnapshotPlace('s1', profileOf(server)))
      ..wait();
    tester.page.text('This snapshot is too large for the browser').mustExist();
    tester.page.mustBeSound();
    tester.page.button('Export').last.tap();
    tester.wait();
    expect(host.saved.keys.single, endsWith('.json.gz'));
  });
}
