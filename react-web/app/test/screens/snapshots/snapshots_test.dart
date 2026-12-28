import 'dart:convert';
import 'dart:io';

import 'package:react_web/model/heatmap.dart' show HeatmapCell;
import 'package:react_web/routes/place.dart' show SnapshotPlace;
import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:react_web/screens/map/map_surface.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

/// The snapshots of a server that keeps two profiles and a heatmap.
final class _Snapshots {
  _Snapshots({
    TestServer? server,
    String? opens,
    double width = 1600,
    bool hovers = true,
  }) : server = server ?? TestServer.named('Survival') {
    tester = ScreenTester.open(
      servers: <TestServer>[this.server],
      address: '/server/s1/profiler?tab=snapshots',
      width: width,
      hovers: hovers,
      slots: SlotRegistry<Widget>()
        ..register<MapSurface>(mapSlot, (MapSurface surface) {
          this.surface = surface;
          return const SizedBox();
        }),
    )..wait();
    if (opens == null) return;
    // The place alone, as a link leads to it.
    tester.go(SnapshotPlace('s1', idOf(opens) ?? opens));
    if (page.byId('map').exists) {
      page.byId('map').place(const BoxArea(0, 0, 1050, 720));
    }
    tester.wait();
  }

  /// The id of the oldest snapshot of [kind].
  String? idOf(String kind) =>
      (server.answers['snapshots']! as List<Object?>)
              .cast<SampleJson>()
              .map((SampleJson each) => each['meta']! as SampleJson)
              .where((SampleJson meta) => meta['kind'] == kind)
              .firstOrNull?['id']
          as String?;

  final TestServer server;
  late final ScreenTester tester;
  MapSurface? surface;

  PageDriver get page => tester.page;

  /// The rows of the list.
  PageFind get rows => page.link(RegExp(', Taken '));
  PageFind row(String name) => page.link(RegExp('^$name, Taken '));

  Iterable<String> get lists => server.calls.where(
    (String call) => RegExp(r'^GET snapshots(\?|$)').hasMatch(call),
  );

  void tap(PageFind what) {
    what.tap();
    tester.wait();
  }

  /// Opens the menu of the row of [name].
  void menuOf(String name) {
    row(name).hover();
    tester.wait();
    tap(page.button(RegExp('^More actions, $name')));
  }
}

void main() {
  group('the list', () {
    test('has the newest first, by what tells them apart', () {
      final _Snapshots list = _Snapshots();
      list.page.text('3 snapshots').mustExist();
      // The own label of the server says only the kind and the time.
      expect(list.rows.first.name, startsWith('Profile, Taken 2026-11-20 '));
      expect(list.rows.last.name, startsWith('Before the update, Taken '));
      list.page.mustBeSound();
      list.tap(list.page.byId('snapshots-by-name'));
      expect(list.rows.first.name, startsWith('Before the update'));
    });

    test('one kind alone is asked for and stays in the address', () {
      final _Snapshots list = _Snapshots();
      list.page.field('Kind').choose('Heatmap');
      list.tester.wait();
      expect(list.lists.last, 'GET snapshots?kind=heatmap');
      expect(list.tester.address, endsWith('?tab=snapshots&kind=heatmap'));
      expect(list.rows.count, 1);
      list.page.text('1 snapshot').mustExist();
      list.page.field('Kind').choose('All kinds');
      list.tester.wait();
      expect(list.rows.count, 3);
    });

    test('asks again every 30 seconds', () {
      final _Snapshots list = _Snapshots();
      final int before = list.lists.length;
      list.tester.wait(const Duration(seconds: 65));
      expect(list.lists.length - before, 2);
    });

    test('saves the file that the server names', () {
      final _Snapshots list = _Snapshots();
      list.row('Heatmap').hover();
      list.tester.wait();
      list.tap(list.page.role('group', 'Snapshots').button('Export, Heatmap'));
      final MapEntry<String, List<int>> file =
          list.tester.host.saved.entries.single;
      expect(file.key, startsWith('react-'));
      expect(file.key, endsWith('.json.gz'));
      final Object? text = jsonDecode(utf8.decode(gzip.decode(file.value)));
      expect(text, isA<Map<String, Object?>>());
    });

    test('a file that cannot be had offers another try', () {
      final _Snapshots list = _Snapshots();
      final TestServer server = list.server;
      server.faults['snapshots/${list.idOf('heatmap')}/export'] = (
        500,
        'broken',
      );
      list.row('Heatmap').hover();
      list.tester.wait();
      list.tap(list.page.role('group', 'Snapshots').button('Export, Heatmap'));
      list.page.text('Could not export the snapshot').mustExist();
      server.faults.clear();
      list.tap(list.page.button('Try again'));
      expect(list.tester.host.saved, hasLength(1));
    });

    test('deletes one after a question', () {
      final _Snapshots list = _Snapshots();
      list.menuOf('Heatmap');
      list.tap(list.page.menuItem('Delete'));
      final PageFind question = list.page.dialog(
        'Delete the heatmap from 09:30?',
      );
      list.tap(question.button('Cancel'));
      expect(list.server.writes, isEmpty);
      list.menuOf('Heatmap');
      list.tap(list.page.menuItem('Delete'));
      list.tap(question.button('Delete'));
      expect(list.server.writes.single, startsWith('DELETE snapshots/'));
      list.page.text('Deleted the heatmap from 09:30').mustExist();
      expect(list.rows.count, 2);
      list.page.mustBeSound();
    });

    test('names a snapshot that has a name before it deletes it', () {
      final _Snapshots list = _Snapshots();
      list.menuOf('Before the update');
      list.tap(list.page.menuItem('Delete'));
      final PageFind question = list.page.dialog('Delete Before the update?');
      list.tap(question.button('Delete'));
      expect(list.rows.count, 2);
    });

    test('says when there are none and where they come from', () {
      TestServer empty(String role) => TestServer.named(
        'Survival',
        role: role,
        change: (SampleJson answers) => answers['snapshots'] = <Object?>[],
      );
      final _Snapshots list = _Snapshots(server: empty('operator'));
      list.page.text('No snapshots').mustExist();
      list.page.text('Save one from the Profiler or the Map').mustExist();
      final _Snapshots viewer = _Snapshots(server: empty('viewer'));
      viewer.page.text('No snapshots').mustExist();
      viewer.page.text('Save one from the Profiler or the Map').mustBeGone();
    });

    test('says when the server cannot keep any', () {
      final _Snapshots list = _Snapshots(
        server: TestServer.named('Survival')
          ..faults['snapshots'] = (404, 'not_found'),
      );
      list.page.text('This server cannot keep snapshots').mustExist();
      list.page.field('Kind').mustBeGone();
    });

    test('a failed first answer can be tried again, a later one is marked', () {
      final TestServer server = TestServer.named('Survival')
        ..faults['snapshots'] = (500, 'broken');
      final _Snapshots list = _Snapshots(server: server);
      list.page.text('Could not load the snapshots').mustExist();
      server.faults.clear();
      list.tap(list.page.button('Try again'));
      expect(list.rows.count, 3);
      server.faults['snapshots'] = (500, 'broken');
      list.tester.wait(const Duration(seconds: 31));
      expect(list.rows.count, 3);
      list.page.text(RegExp('^From ')).mustExist();
    });

    test('goes back and forth between the views and the list', () {
      final _Snapshots list = _Snapshots();
      list.tap(list.page.tab('Threads'));
      expect(list.tester.address, endsWith('/profiler?view=threads'));
      list.tap(list.page.tab('Snapshots'));
      expect(list.tester.address, endsWith('?tab=snapshots'));
      expect(list.rows.count, 3);
    });
  });

  group('an open profile', () {
    test('has the five views and no sampler', () {
      final _Snapshots list = _Snapshots();
      list.tap(list.row('Before the update'));
      final PageDriver page = list.page;
      page.text('Before the update').mustExist();
      page.text(RegExp('^2026-11-18 11:30, ')).mustExist();
      page.button(RegExp('^Iris, Profiler share')).mustExist();
      page.button('Start').mustBeGone();
      page.button('Stop').mustBeGone();
      page.byId('profiler-idle').mustBeGone();
      page.role('group', 'Taken').mustExist();
      page.role('group', 'Samples').mustExist();
      page.mustBeSound();
      list.tap(page.tab('Call tree'));
      expect(list.tester.address, contains('?view=tree'));
      page.button(RegExp('^Server thread, ')).mustExist();
      list.tap(page.tab('Plugins'));
      list.tap(page.button(RegExp('^Iris, Profiler share')));
      page.heading('Hot methods').mustExist();
      page.button('Only Iris').mustBeGone();
      list.tap(page.link('Back'));
      expect(list.rows.count, 3);
    });

    test('is never asked for again', () {
      final _Snapshots open = _Snapshots(opens: 'profile');
      open.tester.wait(const Duration(minutes: 2));
      expect(
        open.server.calls.where((String call) => call.contains('snapshots/')),
        hasLength(1),
      );
    });

    test('goes back to the list once it is deleted', () {
      final _Snapshots open = _Snapshots(opens: 'profile');
      open.tap(open.page.button('More actions'));
      open.tap(open.page.menuItem('Delete'));
      open.tap(open.page.dialog().button('Delete'));
      expect(open.tester.address, endsWith('?tab=snapshots'));
      expect(open.rows.count, 2);
    });
  });

  group('an open heatmap', () {
    _Snapshots heatmap() => _Snapshots(opens: 'heatmap');

    test('shows its own cells and asks for no others', () {
      final _Snapshots open = heatmap();
      open.page.text('Saved grid').mustExist();
      for (final String fact in <String>[
        'Entity pressure',
        'minecraft:world',
        'Radius in chunks',
      ]) {
        open.page.text(fact).mustExist();
      }
      expect(open.page.tab().exists, isFalse);
      final MapFrame frame = open.surface!.frame;
      expect(frame.grid, isNotNull);
      open.page.run(
        () => open.surface!.onMove((
          x: frame.sight.x + 40,
          z: frame.sight.z,
          pixels: frame.sight.pixels,
        )),
      );
      open.tester.wait();
      expect(open.surface!.frame.sight.x, frame.sight.x + 40);
      expect(
        open.server.calls.where((String call) => call.contains('heatmaps/')),
        isEmpty,
      );
      open.page.mustBeSound();
    });

    test('says what is in a picked cell', () {
      final _Snapshots open = heatmap();
      final HeatmapCell cell = open.surface!.frame.grid!.cells.first;
      open.page.run(() => open.surface!.onPick((x: cell.x, z: cell.z)));
      open.tester.wait();
      open.page.heading('Chunk ${cell.x}, ${cell.z}').mustExist();
      open.tap(open.page.button('Copy position'));
      expect(open.tester.host.copied, hasLength(1));
      open.page.heading('Teleport').mustBeGone();
    });

    test('can be saved as a picture', () {
      final _Snapshots open = heatmap();
      open.tap(open.page.button('More actions'));
      open.tap(open.page.menuItem('Save as a picture'));
      final MapEntry<String, List<int>> file =
          open.tester.host.saved.entries.single;
      expect(file.key, 'react-heatmap-Survival-20261120-093000.png');
      expect(utf8.decode(file.value), contains('2026-11-20 09:30'));
    });
  });

  group('one that does not open', () {
    test('says when it is gone', () {
      final TestServer server = TestServer.named('Survival')
        ..faults['snapshots/snap-gone'] = (404, 'not_found');
      final _Snapshots open = _Snapshots(server: server, opens: 'snap-gone');
      open.page.text('This snapshot is no longer on the server').mustExist();
      open.tap(open.page.link('Snapshots'));
      expect(open.rows.count, 3);
    });

    test('can be tried again after a failure', () {
      final TestServer server = TestServer.named('Survival')
        ..faults['snapshots/snap-one'] = (500, 'broken');
      final _Snapshots open = _Snapshots(server: server, opens: 'snap-one');
      open.page.text('Could not load the snapshot').mustExist();
      // Now it is not there any more, which a try finds out.
      server.faults['snapshots/snap-one'] = (404, 'not_found');
      open.tap(open.page.button('Try again'));
      open.page.text('This snapshot is no longer on the server').mustExist();
    });
  });

  test('on a phone a row says name, time, what it shows and size', () {
    final _Snapshots list = _Snapshots(width: 390, hovers: false);
    expect(list.page.tab('Snapshots').isSelected, isTrue);
    expect(list.rows.first.name, contains('Size'));
    list.page.text('Entity Pressure · minecraft:world · r8').mustExist();
    list.page.role('group', 'Snapshots').button('Export, Heatmap').mustExist();
    list.page.mustBeSound();
  });
}
