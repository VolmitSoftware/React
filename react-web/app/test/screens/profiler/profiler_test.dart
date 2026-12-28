import 'package:react_web/frame/place_view.dart' show HeaderTab;
import 'package:react_web/sample/sample_metrics.dart' show SampleJson;
import 'package:react_web/screens/profiler/profiler_view.dart';
import 'package:test/test.dart';

import '../../support/screen_tester.dart';

/// The profiler of a server that has sampled for six minutes.
final class _Profiler {
  _Profiler({
    TestServer? server,
    String view = '',
    double width = 1600,
    bool hovers = true,
  }) : server = server ?? TestServer.named('Survival') {
    tester = ScreenTester.open(
      servers: <TestServer>[this.server],
      address: '/server/s1/profiler$view',
      width: width,
      hovers: hovers,
    )..wait();
  }

  final TestServer server;
  late final ScreenTester tester;

  PageDriver get page => tester.page;

  Iterable<String> get asked =>
      server.calls.where((String call) => call.startsWith('GET profiler'));

  /// The last request for [part].
  String asksFor(String part) =>
      asked.lastWhere((String call) => call.contains(part));

  SampleJson get sampler => server.answers['profiler']! as SampleJson;

  PageFind row(String start) => page.button(RegExp('^$start'));

  void tap(PageFind what) {
    what.tap();
    tester.wait();
  }
}

/// Changes a sampler that runs into one that is off, with [samples].
void Function(SampleJson) _off({int samples = 36000}) => (SampleJson answers) {
  final SampleJson sampler = answers['profiler']! as SampleJson;
  sampler
    ..['running'] = false
    ..['samples'] = samples
    ..['stopsAt'] = null;
  if (samples > 0) return;
  for (final String path in answers.keys.toList()) {
    if (!path.startsWith('profiler/')) continue;
    final SampleJson empty = <String, Object?>{'samples': 0};
    for (final String list in <String>[
      'owners',
      'methods',
      'roots',
      'threads',
    ]) {
      empty[list] = <Object?>[];
    }
    answers[path] = empty;
  }
};

void main() {
  group('the plugins', () {
    test('a picked one says more in the dock', () {
      final _Profiler profiler = _Profiler();
      profiler.page.text('Running 6 min 0 s').mustExist();
      profiler.tap(profiler.row('Iris, Profiler share'));
      final PageDriver page = profiler.page;
      page.heading('Iris').mustExist();
      page.heading('Hot methods').mustExist();
      page.link('Open in Plugins').mustExist();
      page.mustBeSound();
      profiler.tap(
        page.button(RegExp(r'^BukkitChunkGenerator\.onChunkLoad, ')),
      );
      page.heading('BukkitChunkGenerator.onChunkLoad').mustExist();
      page
          .text(
            'art.arcane.iris.engine.platform.BukkitChunkGenerator.onChunkLoad',
          )
          .mustExist();
    });

    test('one of them alone is a filter that comes off again', () {
      final _Profiler profiler = _Profiler();
      profiler.tap(profiler.row('Iris, Profiler share'));
      profiler.tap(profiler.page.button('Only Iris'));
      expect(profiler.tester.address, endsWith('?view=methods&owner=Iris'));
      expect(
        profiler.asksFor('tree'),
        allOf(contains('owner=Iris'), contains('minPercent=0.1')),
      );
      expect(profiler.row('net.minecraft').exists, isFalse);
      expect(profiler.row(r'art\.arcane\.iris').exists, isTrue);
      profiler.page.mustBeSound();
      final PageFind chip = profiler.page.byId('profile-only');
      expect(chip.name, 'Only Iris');
      profiler.tap(chip);
      expect(profiler.tester.address, endsWith('?view=methods'));
      expect(profiler.row(r'net\.minecraft').exists, isTrue);
    });

    test('sort by each column', () {
      final _Profiler profiler = _Profiler();
      profiler.tap(profiler.page.byId('profile-plugins-by-name'));
      expect(
        profiler.page.button(RegExp(', Profiler share')).first.name,
        startsWith('BlueMap'),
      );
    });

    test('are called mods where the server has mods', () {
      final _Profiler profiler = _Profiler(
        server: TestServer.named(
          'Survival',
          change: (SampleJson answers) => (answers['identity']! as SampleJson)
            ..['platform'] = 'modded'
            ..['ownerNoun'] = 'mod',
        ),
      );
      expect(profiler.page.tab('Mods').isSelected, isTrue);
      expect(profiler.page.byId('profile-plugins-by-name').name, 'Mod');
    });
  });

  group('the methods', () {
    test('a filter and a plugin narrow the list', () {
      final _Profiler profiler = _Profiler(view: '?view=methods');
      final PageDriver page = profiler.page;
      page.field('Filter methods').edit('hashmap');
      profiler.tester.wait();
      expect(page.button(RegExp(', Self ')).count, 1);
      page.field('Filter methods').edit('zzz');
      profiler.tester.wait();
      page.text('No method contains “zzz”').mustExist();
      page.field('Filter methods').edit('');
      page.field('Plugin').choose('Iris');
      profiler.tester.wait();
      expect(profiler.row(r'java\.').exists, isFalse);
      expect(profiler.row(r'art\.arcane\.iris').exists, isTrue);
      page.mustBeSound();
    });

    test('one leads to its busiest place in the call tree', () {
      final _Profiler profiler = _Profiler(view: '?view=methods');
      profiler.tap(profiler.row(r'java\.util\.HashMap\.get'));
      profiler.page.button('Copy Method').mustExist();
      profiler.tap(profiler.page.button('Show in the call tree'));
      expect(profiler.tester.address, endsWith('?view=tree'));
      expect(profiler.row(r'java\.util\.HashMap\.get').exists, isTrue);
      profiler.page.button('Show in the call tree').mustBeGone();
    });
  });

  group('the call tree', () {
    const String children = r'net\.minecraft\.server\.MinecraftServer\.tick';

    test('keeps what a person closed and opened across a refresh', () {
      final _Profiler profiler = _Profiler(view: '?view=tree');
      final int open = profiler.page.button(RegExp(', Total ')).count;
      expect(open, greaterThan(12));
      profiler.row('Contents, ${children}Server\$').tap();
      profiler.tester.wait(Duration.zero);
      expect(profiler.row('${children}Children').exists, isFalse);
      final int asked = profiler.asked.length;
      profiler.tester.wait(const Duration(seconds: 5));
      expect(profiler.asked.length, greaterThan(asked));
      expect(profiler.row('${children}Children').exists, isFalse);
      profiler.tap(profiler.page.button('Close all'));
      expect(profiler.row(r'net\.minecraft').exists, isFalse);
      expect(profiler.page.button('Close all').isDisabled, isTrue);
    });

    test('a row says how deep it lies', () {
      final _Profiler profiler = _Profiler(view: '?view=tree');
      expect(profiler.row('Server thread').name, endsWith(', Level 1'));
      expect(profiler.row('${children}Server,').name, endsWith(', Level 3'));
      expect(profiler.row('${children}Children').name, endsWith(', Level 4'));
    });

    test('a filter shows its hits with what is above them', () {
      final _Profiler profiler = _Profiler(view: '?view=tree');
      profiler.page.field('Filter methods').edit('getblockstate');
      profiler.tester.wait();
      expect(profiler.row('Server thread').exists, isTrue);
      expect(
        profiler
            .row(r'net\.minecraft\.world\.level\.Level\.getBlockState')
            .exists,
        isTrue,
      );
      profiler.page.field('Filter methods').edit('zzz');
      profiler.tester.wait();
      profiler.page.text('No method contains “zzz”').mustExist();
    });

    test('a folded row opens its frames', () {
      final _Profiler profiler = _Profiler(
        view: '?view=tree',
        server: TestServer.named(
          'Survival',
          change: (SampleJson answers) => answers['profiler/tree'] = _folded,
        ),
      );
      final PageFind folded = profiler.row(r'\(2 frames\)');
      profiler.tap(folded.last);
      profiler.page.text('java.lang.Thread.run').mustExist();
      profiler.page.text('java.util.concurrent.FutureTask.run').mustExist();
      profiler.page.mustBeSound();
    });
  });

  group('the flame graph', () {
    PageFind box(_Profiler profiler, String start) =>
        profiler.page.role('gridcell', RegExp('^$start'));

    test('a press zooms in, and the zoom holds across a refresh', () {
      final _Profiler profiler = _Profiler(view: '?view=flame');
      profiler.tap(box(profiler, 'EntityTickList'));
      expect(box(profiler, 'All threads').exists, isFalse);
      profiler.page.heading('EntityTickList.forEach').mustExist();
      profiler.page.button('All threads').mustExist();
      profiler.tester.wait(const Duration(seconds: 5));
      expect(box(profiler, 'All threads').exists, isFalse);
      profiler.page.mustBeSound();
      // The box on top leads back out by one.
      profiler.tap(box(profiler, 'EntityTickList'));
      expect(box(profiler, r'ServerLevel\.tick,').exists, isTrue);
      profiler.tap(profiler.page.button('All threads'));
      expect(box(profiler, 'All threads').exists, isTrue);
    });

    test('goes by keys as one stop', () {
      final _Profiler profiler = _Profiler(view: '?view=flame');
      final PageFind graph = profiler.page.byId('profile-flame');
      graph.focus();
      for (int step = 0; step < 6; step++) {
        graph.press('ArrowDown');
      }
      graph.press('Enter');
      profiler.tester.wait();
      profiler.page.heading('EntityTickList.forEach').mustExist();
      expect(box(profiler, 'All threads').exists, isFalse);
      graph.press('Backspace');
      profiler.tester.wait();
      expect(box(profiler, r'ServerLevel\.tick,').exists, isTrue);
      graph
        ..press('Home')
        ..press('Enter');
      profiler.tester.wait();
      expect(box(profiler, r'MinecraftServer\.tickChildren').exists, isTrue);
    });
  });

  test('the threads say their state and their share', () {
    final _Profiler profiler = _Profiler(view: '?view=threads');
    profiler.page
        .role('group', RegExp('^Server thread, Thread state RUNNABLE'))
        .mustExist();
    profiler.page.mustBeSound();
  });

  group('the sampler', () {
    test('starts with what the dock says, and stops', () {
      final _Profiler profiler = _Profiler(
        server: TestServer.named('Survival', change: _off()),
      );
      final PageDriver page = profiler.page;
      page.text('Off, 6 min 0 s of samples kept').mustExist();
      page.field('Interval').choose('5 ms');
      page.field('Threads').choose('All threads');
      page.field('Stops after').choose('30 min');
      page.mustBeSound();
      profiler.tap(page.button('Start'));
      expect(profiler.sampler['intervalMs'], 5);
      expect(profiler.sampler['threads'], 'all');
      final int length =
          (profiler.sampler['stopsAt']! as int) -
          (profiler.sampler['startedAt']! as int);
      expect(length, const Duration(minutes: 30).inMilliseconds);
      page.text(RegExp('^Running')).mustExist();
      page.text('5 ms').mustExist();
      page.text(RegExp('^30 min, 29 min')).mustExist();
      profiler.tap(page.button('Stop'));
      page.text(RegExp(r'^Off, .+ of samples kept$')).mustExist();
      expect(profiler.sampler['running'], isFalse);
    });

    test('its samples are deleted after a question', () {
      final _Profiler profiler = _Profiler(
        server: TestServer.named('Survival', change: _off()),
      );
      final PageDriver page = profiler.page;
      profiler.tap(page.button('More actions'));
      profiler.tap(page.menuItem('Clear 36,000 samples'));
      page.dialog('Clear 36,000 samples?').button('Cancel').tap();
      profiler.tester.wait();
      expect(profiler.server.writes, isEmpty);
      profiler.tap(page.button('More actions'));
      profiler.tap(page.menuItem('Clear 36,000 samples'));
      page.dialog('Clear 36,000 samples?').button('Clear').tap();
      profiler.tester.wait();
      expect(profiler.server.writes, <String>['POST profiler']);
      expect(profiler.sampler['samples'], 0);
    });

    test('a running one offers no clearing', () {
      final _Profiler profiler = _Profiler();
      profiler.tap(profiler.page.button('More actions'));
      profiler.page.menuItem('Refresh now').mustExist();
      profiler.page.menuItem(RegExp('^Clear')).mustBeGone();
    });

    test('a refused start says why and can be done again', () {
      final TestServer server = TestServer.named('Survival', change: _off())
        ..faults['POST profiler'] = (409, 'conflict');
      final _Profiler profiler = _Profiler(server: server);
      profiler.tap(profiler.page.button('Start'));
      profiler.page.text('The profiler did not start').mustExist();
      server.faults.clear();
      profiler.tap(profiler.page.button('Start'));
      expect(profiler.sampler['running'], isTrue);
    });

    test('paused updates ask nothing, and the choice is kept', () {
      final _Profiler profiler = _Profiler();
      profiler.page.field('Update every').choose('Paused');
      profiler.tester.wait();
      profiler.page.text(RegExp(r'^Running .*, updates paused$')).mustExist();
      // The mark beside the name of the place still asks for the state.
      int asked() => profiler.asked
          .where((String call) => call.contains('profiler/'))
          .length;
      final int before = asked();
      profiler.tester.wait(const Duration(seconds: 30));
      expect(asked(), before);
      expect(
        profiler.tester.host.kept.read('reactor.profiler.refresh'),
        'paused',
      );
      profiler.tap(profiler.page.button('More actions'));
      profiler.tap(profiler.page.menuItem('Refresh now'));
      expect(asked(), greaterThan(before));
    });

    test('idle threads are asked for once they are switched on', () {
      final _Profiler profiler = _Profiler();
      profiler.tap(profiler.page.byId('profiler-idle'));
      expect(profiler.asksFor('tree'), contains('idle=true'));
    });
  });

  test('a saved profile can be opened from the message', () {
    final _Profiler profiler = _Profiler();
    profiler.tap(profiler.page.button('Save a snapshot'));
    expect(profiler.server.writes, <String>['POST snapshots']);
    profiler.page.text('Snapshot saved').mustExist();
    profiler.tap(profiler.page.button('Open'));
    expect(profiler.tester.address, contains('/profiler/snapshot/'));
  });

  group('says so', () {
    test('when the server has no profiler', () {
      final TestServer server = TestServer.named('Survival')
        ..faults['*'] = (404, 'not_found');
      server.faults.clear();
      for (final String path in <String>[
        'profiler',
        'profiler/owners',
        'profiler/hot',
        'profiler/tree',
        'profiler/threads',
      ]) {
        server.faults[path] = (404, 'not_found');
      }
      final _Profiler profiler = _Profiler(server: server);
      profiler.page.text('This server has no profiler').mustExist();
      profiler.page.button('Start').mustBeGone();
      profiler.page.tab().mustBeGone();
    });

    test('when nothing was sampled yet', () {
      final _Profiler profiler = _Profiler(
        server: TestServer.named('Survival', change: _off(samples: 0)),
      );
      profiler.page.text('Off').mustExist();
      profiler.page.text('No samples yet').mustExist();
      expect(profiler.page.button('Start').count, 2);
      mustBeOff(
        profiler.page,
        profiler.page.button('Save a snapshot'),
        'No samples yet',
      );
      profiler.page.mustBeSound();
    });

    test('when the first answer fails, with a way to try again', () {
      final TestServer server = TestServer.named('Survival')
        ..faults['profiler'] = (500, 'broken');
      final _Profiler profiler = _Profiler(server: server);
      profiler.page.text('Could not load the profile').mustExist();
      // It stands from the start, so that nothing beside it moves later.
      expect(profiler.page.button('Start').isDisabled, isTrue);
      server.faults.clear();
      profiler.tap(profiler.page.button('Try again'));
      profiler.page.button('Stop').mustExist();
      profiler.row('Iris, Profiler share').mustExist();
    });

    test('when a later answer fails, and keeps what it has', () {
      final _Profiler profiler = _Profiler();
      profiler.server.faults['profiler'] = (500, 'broken');
      profiler.tester.wait(const Duration(seconds: 5));
      profiler.page.text(RegExp('^From ')).mustExist();
      profiler.row('Iris, Profiler share').mustExist();
    });
  });

  test('on a phone a picked plugin opens Details', () {
    final _Profiler profiler = _Profiler(width: 390, hovers: false);
    profiler.tap(profiler.row('Iris, Profiler share'));
    expect(profiler.page.tab('Details').isSelected, isTrue);
    profiler.page.heading('Hot methods').mustExist();
    profiler.page.mustBeSound();
    profiler.tap(profiler.page.button('Only Iris'));
    expect(profiler.page.tab('Methods').isSelected, isTrue);
    profiler.tap(profiler.page.button('More actions'));
    profiler.page.menuItem('Save a snapshot').mustExist();
  });

  test('a header with room for its tabs is one line', () {
    final List<HeaderTab> tabs = profileTabs(mods: false, snapshots: true);
    expect(profileTabsRoom(tabs), inInclusiveRange(700, 820));
  });
}

final SampleJson _folded = <String, Object?>{
  'samples': 100,
  'roots': <Object?>[
    _node('Server thread', <Object?>[
      <String, Object?>{
        ..._node('(2 frames)', <Object?>[
          _node('art.arcane.iris.Engine.tick', const <Object?>[]),
        ]),
        'collapsed': <String>[
          'java.lang.Thread.run',
          'java.util.concurrent.FutureTask.run',
        ],
      },
    ]),
  ],
};

SampleJson _node(String method, List<Object?> children) => <String, Object?>{
  'method': method,
  'owner': 'Iris',
  'ownerName': 'Iris',
  'total': 100,
  'self': children.isEmpty ? 100 : 0,
  'children': children,
};
