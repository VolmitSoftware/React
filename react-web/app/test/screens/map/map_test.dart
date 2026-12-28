import 'package:react_web/model/heatmap.dart';
import 'package:react_web/screens/map/map_surface.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/screens/map/map_model.dart';
import 'package:react_web/screens/map/map_stage.dart';
import 'package:react_web/state/connection_manager.dart';
import 'package:react_web/state/server_session.dart';
import 'package:test/test.dart';

import '../../state/support/fake_react_client.dart';
import '../../support/screen_tester.dart';

/// The map of a server, with a stand-in for what the browser paints.
final class _Map {
  _Map({
    TestServer? server,
    String address = '/server/s1/map',
    double width = 1600,
    bool hovers = true,
    String language = 'en-US',
  }) : server = server ?? TestServer.named('Survival') {
    tester = ScreenTester.open(
      host: TestHost(
        servers: <TestServer>[this.server],
        address: address,
        languages: <String>[language],
      ),
      width: width,
      hovers: hovers,
      slots: SlotRegistry<Widget>()
        ..register<MapSurface>(mapSlot, (MapSurface surface) {
          this.surface = surface;
          return const SizedBox();
        }),
    );
    if (page.byId('map').exists) {
      page.byId('map').place(const BoxArea(0, 0, 1050, 720));
    }
    tester.wait();
  }

  final TestServer server;
  late final ScreenTester tester;
  MapSurface? surface;

  PageDriver get page => tester.page;
  PageFind get map => page.byId('map');
  MapFrame get frame => surface!.frame;

  Iterable<String> get grids =>
      server.calls.where((String call) => call.startsWith('GET heatmaps/'));

  /// What the last request asked for.
  Map<String, String> get asked =>
      Uri.parse(grids.last.substring(4)).queryParameters;

  void pick(int x, int z) {
    page.run(() => surface!.onPick((x: x, z: z)));
    tester.wait();
  }
}

void main() {
  test('starts at the spawn with eight chunks around it', () {
    final _Map map = _Map();
    expect(map.frame.grid, isNotNull);
    expect(map.frame.sight.x, map.frame.grid!.spawnChunkX + .5);
    expect(map.frame.sight.pixels, closeTo(700 / 17, 1e-9));
    expect(map.tester.address, contains('r=8'));
    expect(map.tester.address, contains('map=entity-pressure-heatmap'));
    expect(map.page.text(RegExp(r'^Data from \d\d:\d\d:\d\d$')).exists, isTrue);
    map.page.mustBeSound();
  });

  test('an address names world, heatmap, place and zoom', () {
    final _Map map = _Map(
      address:
          '/server/s1/map?world=minecraft%3Aworld_nether'
          '&map=entity-pressure-heatmap&x=-120&z=340&r=20',
    );
    expect(map.asked['world'], 'minecraft:world_nether');
    expect(map.grids.last, contains('entity-pressure-heatmap'));
    expect(
      (map.asked['centerChunkX'], map.asked['centerChunkZ']),
      ('-8', '21'),
    );
    expect(map.page.field('Heatmap').value, 'Entity pressure');
    // It leads to a chunk, so that chunk is the picked one.
    expect(map.frame.picked, isNotNull);
  });

  test('another world or heatmap keeps the place and the zoom', () {
    final _Map map = _Map(address: '/server/s1/map?x=800&z=160&r=20');
    final MapSight before = map.frame.sight;
    map.page.field('World').choose('world_nether');
    map.tester.wait();
    expect(map.asked['world'], 'minecraft:world_nether');
    expect(map.frame.sight, before);
    map.page.field('Heatmap').choose('Chunk load/gen cost');
    map.tester.wait();
    expect(map.grids.last, contains('chunk-load-gen-cost-map'));
    expect(map.frame.sight, before);
    expect(map.tester.address, contains('x=800&z=160'));
    expect(
      map.tester.address,
      contains('map=chunk-load-gen-cost-map'),
      reason: 'a reload brings the same heatmap back',
    );
  });

  test('a drag moves the picture at once and asks at most every 250 ms', () {
    final _Map map = _Map();
    final int before = map.grids.length;
    final MapSight from = map.frame.sight;
    for (int step = 1; step <= 60; step++) {
      map.page.run(
        () => map.surface!.onMove((
          x: from.x + step,
          z: from.z,
          pixels: from.pixels,
        )),
      );
      map.tester.wait(const Duration(milliseconds: 16));
      expect(map.frame.sight.x, from.x + step);
    }
    // 960 ms.
    expect(map.grids.length - before, inInclusiveRange(3, 5));
    map.tester.wait();
    expect(map.asked['centerChunkX'], '${(from.x + 60).floor()}');
    expect(map.tester.address, contains('x=${((from.x + 60) * 16).floor()}'));
  });

  test('says what is in a picked cell', () {
    final _Map map = _Map();
    map.page.text('Pick a cell').mustExist();
    final HeatmapCell cell = map.frame.grid!.cells.first;
    map.pick(cell.x, cell.z);
    map.page.heading('Chunk ${cell.x}, ${cell.z}').mustExist();
    map.page
        .text(
          '${cell.x * 16} to ${cell.x * 16 + 15}, '
          '${cell.z * 16} to ${cell.z * 16 + 15}',
        )
        .mustExist();
    map.page.text('${cell.score.toStringAsFixed(2)}%').mustExist();
    map.page.text('${cell.samples}').mustExist();
    map.page.button('Copy position').tap();
    map.tester.wait();
    expect(map.tester.host.copied, <String>[
      'minecraft:world ${cell.x * 16 + 8} ${cell.z * 16 + 8}',
    ]);
    map.page.mustBeSound();
  });

  test('a cell without samples says so', () {
    final _Map map = _Map();
    final HeatmapGrid grid = map.frame.grid!;
    final Map<(int, int), HeatmapCell> cells = grid.indexCells();
    int x = grid.originChunkX;
    while (cells.containsKey((x, grid.originChunkZ))) {
      x++;
    }
    map.pick(x, grid.originChunkZ);
    // Peak, average and the colour of such a cell.
    expect(map.page.text('No samples').count, 3);
  });

  test('is one stop for Tab and all of it goes by keys', () {
    final _Map map = _Map();
    map.map.focus();
    map.map.press('ArrowRight');
    map.tester.wait();
    final HeatmapTarget first = map.frame.picked!;
    map.map.press('ArrowRight');
    map.map.press('ArrowUp');
    map.tester.wait();
    expect(map.frame.picked!.originChunkX, first.originChunkX + 1);
    expect(map.frame.picked!.originChunkZ, first.originChunkZ - 1);
    expect(map.page.byId('map-cell').words, startsWith('Chunk '));

    final MapSight before = map.frame.sight;
    map.map.press('Shift+ArrowRight');
    map.tester.wait();
    expect(map.frame.sight.x, closeTo(before.x + 8.5, 1e-9));
    map.map.press('+');
    map.tester.wait();
    expect(map.frame.sight.pixels, greaterThan(before.pixels));
    map.map.press('Home');
    map.tester.wait();
    expect(map.frame.sight.x, map.frame.grid!.spawnChunkX + .5);
    map.map.press('ArrowRight');
    map.map.press('Enter');
    map.tester.wait();
    expect(map.tester.host.copied, hasLength(1));
  });

  test('the buttons zoom, go home and show the border', () {
    final _Map map = _Map();
    final double before = map.frame.sight.pixels;
    map.page.button('Zoom out').tap();
    map.tester.wait();
    expect(map.frame.sight.pixels, lessThan(before));
    map.page.button('Show the whole border').tap();
    map.tester.wait();
    final HeatmapWorldBorder border = map.frame.border!;
    expect(
      map.frame.sight.pixels * border.sizeBlocks / 16,
      lessThanOrEqualTo(701),
    );
    expect(map.page.button('Zoom in').isDisabled, isFalse);
  });

  test('takes a place by its numbers, in blocks or chunks', () {
    final _Map map = _Map();
    map.page.button('More actions').choose('Go to a place');
    map.tester.wait();
    final PageFind dialog = map.page.dialog('Go to a place');
    dialog.field('X').edit('-5000');
    dialog.field('Z').edit('1.5');
    map.tester.wait();
    dialog
        .text('Enter a whole number between -30,000,000 and 30,000,000.')
        .mustExist();
    expect(dialog.button('Show').isDisabled, isTrue);
    dialog.field('Z').edit('320');
    map.tester.wait();
    map.page.mustBeSound();
    dialog.button('Show').tap();
    map.tester.wait();
    map.page.dialog().mustBeGone();
    expect(
      (map.asked['centerChunkX'], map.asked['centerChunkZ']),
      ('-313', '20'),
    );
    expect(map.frame.picked, isNotNull);
  });

  test('saves the map as a snapshot and offers to open it', () {
    final _Map map = _Map();
    map.page.button('Save a snapshot').tap();
    map.tester.wait();
    expect(map.server.writes, <String>['POST snapshots']);
    map.page.text('Snapshot saved').mustExist();
    map.page.button('Open').tap();
    map.tester.wait();
    expect(map.tester.address, contains('/profiler/snapshot/'));
  });

  test('a world that was added shows without a reload', () {
    final _Map map = _Map();
    final List<Object?> worlds = map.server.answers['worlds']! as List<Object?>;
    worlds.add(<String, Object?>{
      ...worlds.first! as Map<String, Object?>,
      'key': 'minecraft:arena',
      'name': 'arena',
    });
    map.page.run(() => map.tester.console.server!.worlds.now().ignore());
    map.tester.wait();
    map.page.field('World').choose('arena');
    map.tester.wait();
    expect(map.asked['world'], 'minecraft:arena');
  });

  test('a map without worlds or heatmaps says which is missing', () {
    final _Map noWorlds = _Map(
      server: TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) =>
            answers['worlds'] = <Object?>[],
      ),
    );
    noWorlds.page.text('No worlds').mustExist();
    final _Map noMaps = _Map(
      server: TestServer.named(
        'Survival',
        change: (Map<String, Object?> answers) =>
            answers['heatmaps'] = <Object?>[],
      ),
    );
    noMaps.page.text('No heatmaps').mustExist();
  });

  test('a grid that is refused gives the reason and no second try', () {
    final TestServer server = TestServer.named('Survival')
      ..faults['heatmaps/entity-pressure-heatmap'] = (403, 'forbidden');
    final _Map map = _Map(server: server);
    map.page.text('Could not load Entity pressure').mustExist();
    map.page.text('This account does not have access.').mustExist();
    map.page.button('Try again').mustBeGone();
    map.tester.wait(const Duration(minutes: 1));
    expect(map.grids, hasLength(1));
  });

  test('a grid that failed can be tried again', () {
    final TestServer server = TestServer.named('Survival')
      ..faults['heatmaps/entity-pressure-heatmap'] = (500, 'broken');
    final _Map map = _Map(server: server);
    server.faults.clear();
    map.page.button('Try again').tap();
    map.tester.wait();
    expect(map.frame.grid, isNotNull);
  });

  test('old cells stay when an update fails, and are marked', () {
    final _Map map = _Map();
    map.server.faults['heatmaps/entity-pressure-heatmap'] = (500, 'broken');
    map.tester.wait(const Duration(seconds: 12));
    expect(map.frame.grid, isNotNull);
    map.page.text(RegExp('^Data from')).mustBeGone();
    map.page.text(RegExp('^From ')).mustExist();
  });

  test('on a phone a tap says what is there, and the tab says more', () {
    final _Map map = _Map(width: 390, hovers: false);
    final HeatmapCell cell = map.frame.grid!.cells.first;
    map.pick(cell.x, cell.z);
    map.page.text('${cell.score.toStringAsFixed(2)}%').mustExist();
    map.page.button('Details').mustBeGone();
    map.page.tab('Chunk ${cell.x}, ${cell.z}').tap();
    map.tester.wait();
    map.page.button('Copy position').mustExist();
    map.page.mustBeSound();
  });

  test('comes back where it was left', () {
    final _Map map = _Map(address: '/server/s1/map?x=800&z=160&r=20');
    final MapSight before = map.frame.sight;
    map.tester.go(const NowPlace('s1'));
    map.tester.go(const MapPlace('s1'));
    map.tester.wait();
    expect(map.frame.sight, before);
    expect(map.tester.address, contains('x=808&z=168'));
  });

  test('a page from the right keeps the minus sign in front', () {
    final _Map map = _Map(
      address: '/server/s1/map?x=-60&z=-30',
      language: 'he-IL',
    );
    map.page.heading(RegExp('\u2066-4\u2069, \u2066-2\u2069\$')).mustExist();
    expect(readingOf(map.page, 'r.-1.-1.mca'), BoxReading.ofText);
  });

  test('says when the way to a server carries no heatmaps', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester tester = ScreenTester.open(
      servers: <TestServer>[server],
    );
    final FakeReactClient client = FakeReactClient();
    final ServerSession session = ServerSession(
      credential: server.credential,
      client: client,
      connection: ConnectionManager(client),
    );
    final MapModel model = MapModel(tester.console, session);
    addTearDown(session.dispose);
    addTearDown(model.dispose);
    tester
      ..showPart(MapStage(model))
      ..wait();
    tester.page.text('The map needs a live connection.').mustExist();
  });
}
