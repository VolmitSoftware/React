import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:react_web/screens/map/map_surface.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

/// What each role can do on the Map, in the Profiler and with snapshots. What
/// a person may not do stands there with the reason, and sends nothing.
void main() {
  const String needsOperator = 'Needs the Operator role';
  const String needsAdmin = 'Needs the Admin role';
  const String noConnection = 'No live connection';

  late MapSurface surface;

  ScreenTester open(TestServer server, String address, {bool lost = false}) {
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[server],
      address: '/server/s1/$address',
      slots: SlotRegistry<Widget>()
        ..register<MapSurface>(mapSlot, (MapSurface next) {
          surface = next;
          return const SizedBox();
        }),
    );
    if (tester.page.byId('map').exists) {
      tester.page.byId('map').place(const BoxArea(0, 0, 1050, 720));
    }
    tester.wait();
    if (lost) {
      server.down = true;
      tester.wait(const Duration(minutes: 1));
    }
    return tester;
  }

  /// A button is there and can be used, or is there with [reason].
  void expectButton(ScreenTester tester, String name, String? reason) {
    if (reason == null) {
      expect(tester.page.button(name).isDisabled, isFalse, reason: name);
      return;
    }
    mustBeOff(
      tester.page,
      tester.page.button(RegExp('^$name(?:, .*)?\$')),
      reason,
    );
    tester.page.press('Enter');
    tester.wait();
  }

  void pickCell(ScreenTester tester) {
    tester.page.run(() => surface.onPick((x: 1, z: 1)));
    tester.wait();
  }

  void Function(SampleJson) off() =>
      (SampleJson answers) => (answers['profiler']! as SampleJson)
        ..['running'] = false
        ..['stopsAt'] = null;

  for (final (String role, String? operate, String? teleport)
      in <(String, String?, String?)>[
        ('viewer', needsOperator, needsAdmin),
        ('operator', null, needsAdmin),
        ('admin', null, null),
      ]) {
    group(role, () {
      test('on the map', () {
        final TestServer server = TestServer.named('Survival', role: role);
        final ScreenTester tester = open(server, 'map');
        pickCell(tester);
        expectButton(tester, 'Save a snapshot', operate);
        expectButton(tester, 'Teleport', teleport);
        // Everybody can look and copy.
        expectButton(tester, 'Copy position', null);
        expect(server.writes, isEmpty);
        if (teleport != null) {
          expect(server.calls, isNot(contains(startsWith('GET players'))));
        }
      });

      test('in the profiler', () {
        final TestServer server = TestServer.named(
          'Survival',
          role: role,
          change: off(),
        );
        final ScreenTester tester = open(server, 'profiler');
        expectButton(tester, 'Start', operate);
        expectButton(tester, 'Save a snapshot', operate);
        expect(server.writes, isEmpty);
        expect(tester.page.field('Interval').isDisabled, operate != null);
        tester.page.button('More actions').tap();
        tester.wait();
        final PageFind clear = tester.page.menuItem(RegExp('^Clear'));
        expect(clear.isDisabled, operate != null);
        expect(tester.page.menuItem('Refresh now').isDisabled, isFalse);
      });

      test('with the snapshots', () {
        final TestServer server = TestServer.named('Survival', role: role);
        final ScreenTester tester = open(server, 'profiler?tab=snapshots');
        tester.page.link(RegExp('^Heatmap')).hover();
        tester.wait();
        final PageFind list = tester.page.role('group', 'Snapshots');
        list.button(RegExp('^Export, ')).first.tap();
        tester.wait();
        expect(tester.host.saved, hasLength(1));
        list.button(RegExp('^More actions, Heatmap')).tap();
        tester.wait();
        final PageFind delete = tester.page.menuItem(RegExp('^Delete'));
        expect(delete.isDisabled, operate != null);
        if (operate != null) expect(delete.words, contains(operate));
        expect(server.writes, isEmpty);
      });
    });
  }

  group('without a live connection', () {
    test('the map keeps its cells and sends nothing', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = open(server, 'map', lost: true);
      pickCell(tester);
      expect(surface.frame.grid, isNotNull);
      expectButton(tester, 'Save a snapshot', noConnection);
      expectButton(tester, 'Teleport', noConnection);
      expect(server.writes, isEmpty);
    });

    test('the profiler keeps its profile and sends nothing', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = open(server, 'profiler', lost: true);
      tester.page.button(RegExp('^Iris, Profiler share')).mustExist();
      expectButton(tester, 'Stop', noConnection);
      expectButton(tester, 'Save a snapshot', noConnection);
      expect(server.writes, isEmpty);
    });

    test('a snapshot cannot be deleted', () {
      final TestServer server = TestServer.named('Survival');
      final ScreenTester tester = open(
        server,
        'profiler?tab=snapshots',
        lost: true,
      );
      tester.page.link(RegExp('^Heatmap')).hover();
      tester.wait();
      tester.page
          .role('group', 'Snapshots')
          .button(RegExp('^More actions, Heatmap'))
          .tap();
      tester.wait();
      final PageFind delete = tester.page.menuItem(RegExp('^Delete'));
      expect(delete.isDisabled, isTrue);
      expect(delete.words, contains(noConnection));
      expect(server.writes, isEmpty);
    });
  });
}
