library;

import 'package:arcane_ui/arcane_ui.dart' show MemoryHistory;
import 'package:react_web/model/alert.dart';
import 'package:react_web/model/metric_catalog.dart';
import 'package:react_web/model/snapshot.dart';
import 'package:react_web/routes/addresses.dart';
import 'package:react_web/routes/place.dart';
import 'package:react_web/routes/route_state.dart';
import 'package:test/test.dart';

const String _code = 'RCT3.eyJ2IjozfQ';

/// Every address of the old page, what it opens, and the address after that.
const List<(String, Place, String)> _addresses = <(String, Place, String)>[
  ('/', StartPlace(), '/'),
  ('/fleet', ServersPlace(), '/fleet'),
  ('/fleet?tab=servers', ServersPlace(), '/fleet'),
  (
    '/fleet?tab=compare',
    ServersPlace(compare: 'ticks-per-second'),
    '/fleet?compare=ticks-per-second',
  ),
  (
    '/fleet?compare=players&tag=eu&edit=s1',
    ServersPlace(compare: 'players', tag: 'eu', edit: 's1'),
    '/fleet?compare=players&tag=eu&edit=s1',
  ),
  ('/alerts', AlertsPlace(), '/alerts'),
  (
    '/alerts?severity=critical&server=s1',
    AlertsPlace(severity: AlertSeverity.critical, server: 's1'),
    '/alerts?severity=critical&server=s1',
  ),
  ('/alerts?severity=loud', AlertsPlace(), '/alerts'),
  ('/settings', SettingsPlace(), '/settings'),
  ('/settings?tab=general', SettingsPlace(), '/settings'),
  ('/settings?tab=servers', ServersPlace(), '/fleet'),
  (
    '/settings?tab=alerts',
    SettingsPlace(section: SettingsSection.alerts),
    '/settings?tab=alerts',
  ),
  ('/pair', PairPlace(), '/pair'),
  ('/pair?server=s1', PairPlace(server: 's1'), '/pair?server=s1'),
  ('/server/s1', NowPlace('s1'), '/server/s1'),
  (
    '/server/s1?problem=tick-time',
    NowPlace('s1', problem: 'tick-time'),
    '/server/s1?problem=tick-time',
  ),
  ('/server/s1/incidents', NowPlace('s1'), '/server/s1'),
  ('/server/s1/network', NowPlace('s1'), '/server/s1'),
  (
    '/server/s1/performance',
    MetricsPlace('s1', group: MetricGroup.ticks),
    '/server/s1/metrics?group=ticks',
  ),
  (
    '/server/s1/performance?tab=ticks',
    MetricsPlace('s1', group: MetricGroup.ticks),
    '/server/s1/metrics?group=ticks',
  ),
  (
    '/server/s1/performance?tab=events',
    MetricsPlace('s1', group: MetricGroup.ticks),
    '/server/s1/metrics?group=ticks',
  ),
  (
    '/server/s1/performance?tab=memory',
    MetricsPlace('s1', group: MetricGroup.memory),
    '/server/s1/metrics?group=memory',
  ),
  (
    '/server/s1/performance?tab=host',
    MetricsPlace('s1', group: MetricGroup.host),
    '/server/s1/metrics?group=host',
  ),
  (
    '/server/s1/performance?tab=internals',
    MetricsPlace('s1', group: MetricGroup.react),
    '/server/s1/metrics?group=react',
  ),
  (
    '/server/s1/activity?tab=chunks',
    MetricsPlace('s1', group: MetricGroup.world),
    '/server/s1/metrics?group=world',
  ),
  ('/server/s1/metrics', MetricsPlace('s1'), '/server/s1/metrics'),
  (
    '/server/s1/metrics?metric=gc-pause-p95',
    MetricsPlace('s1', metric: 'gc-pause-p95'),
    '/server/s1/metrics?metric=gc-pause-p95',
  ),
  ('/server/s1/metrics?group=what', MetricsPlace('s1'), '/server/s1/metrics'),
  ('/server/s1/map', MapPlace('s1'), '/server/s1/map'),
  (
    '/server/s1/map?world=world&map=entity-pressure&x=-120&z=200&r=8',
    MapPlace(
      's1',
      world: 'world',
      map: 'entity-pressure',
      x: -120,
      z: 200,
      radius: 8,
    ),
    '/server/s1/map?world=world&map=entity-pressure&x=-120&z=200&r=8',
  ),
  ('/server/s1/profiler', ProfilerPlace('s1'), '/server/s1/profiler'),
  ('/server/s1/profiler?tab=live', ProfilerPlace('s1'), '/server/s1/profiler'),
  (
    '/server/s1/profiler?view=flame&owner=iris',
    ProfilerPlace('s1', view: ProfileViewKind.flame, owner: 'iris'),
    '/server/s1/profiler?view=flame&owner=iris',
  ),
  (
    '/server/s1/profiler?view=nothing',
    ProfilerPlace('s1'),
    '/server/s1/profiler',
  ),
  (
    '/server/s1/profiler?tab=snapshots',
    SnapshotsPlace('s1'),
    '/server/s1/profiler?tab=snapshots',
  ),
  (
    '/server/s1/profiler?tab=snapshots&kind=heatmap',
    SnapshotsPlace('s1', kind: SnapshotKind.heatmap),
    '/server/s1/profiler?tab=snapshots&kind=heatmap',
  ),
  (
    '/server/s1/profiler/snapshot/abc',
    SnapshotPlace('s1', 'abc'),
    '/server/s1/profiler/snapshot/abc',
  ),
  (
    '/server/s1/profiler/snapshot/abc?view=threads',
    SnapshotPlace('s1', 'abc', view: ProfileViewKind.threads),
    '/server/s1/profiler/snapshot/abc?view=threads',
  ),
  ('/server/s1/plugins', PluginsPlace('s1'), '/server/s1/plugins'),
  (
    '/server/s1/plugins?tab=installed',
    PluginsPlace('s1'),
    '/server/s1/plugins',
  ),
  (
    '/server/s1/plugins?tab=integrations',
    MetricsPlace('s1', group: MetricGroup.plugins),
    '/server/s1/metrics?group=plugins',
  ),
  (
    '/server/s1/plugins?tab=packs',
    PacksPlace('s1'),
    '/server/s1/plugins?tab=packs',
  ),
  (
    '/server/s1/plugins?tab=packs&pack=new',
    PacksPlace('s1', pack: PacksPlace.newPack),
    '/server/s1/plugins?tab=packs&pack=new',
  ),
  (
    '/server/s1/plugins/My%20Plugin',
    PluginsPlace('s1', owner: 'My Plugin'),
    '/server/s1/plugins/My%20Plugin',
  ),
  ('/server/s1/console', ConsolePlace('s1'), '/server/s1/console'),
  ('/server/s1/actions', ConsolePlace('s1'), '/server/s1/console'),
  (
    '/server/s1/actions?action=collect-garbage',
    ConsolePlace('s1', action: 'collect-garbage'),
    '/server/s1/console?action=collect-garbage',
  ),
  ('/server/s1/tuning', TuningPlace('s1'), '/server/s1/tuning'),
  ('/server/s1/tuning?tab=features', TuningPlace('s1'), '/server/s1/tuning'),
  (
    '/server/s1/tuning?tab=tweaks',
    TuningPlace('s1', kind: 'tweaks'),
    '/server/s1/tuning?kind=tweaks',
  ),
  (
    '/server/s1/tuning?tab=worlds',
    TuningPlace('s1', tab: TuningTab.worlds),
    '/server/s1/tuning?tab=worlds',
  ),
  (
    '/server/s1/tuning?tab=config',
    TuningPlace('s1', tab: TuningTab.config),
    '/server/s1/tuning?tab=config',
  ),
  ('/server/s1/', NowPlace('s1'), '/server/s1'),
];

void main() {
  group('placeAt', () {
    for (final (String address, Place place, String after) in _addresses) {
      test('$address opens $after', () {
        expect(placeAt(Uri.parse(address)), place);
        expect(placeAt(Uri.parse(address)).address.toString(), after);
        expect(placeAt(place.address), place, reason: 'the way back');
      });
    }

    test('an address without a place says so and stays as it is', () {
      for (final String address in <String>[
        '/nothing',
        '/server',
        '/server/s1/governors',
        '/server/s1/profiler/snapshot',
        '/%E0%A4%A',
      ]) {
        final Uri uri = Uri.parse(address);
        expect(placeAt(uri), isA<UnknownPlace>(), reason: address);
        expect(placeAt(uri).address, uri);
      }
    });

    test('an id with a slash keeps its place', () {
      const Place place = PluginsPlace('s1', owner: 'a/b');
      expect(placeAt(place.address), place);
    });
  });

  group('the same place of another server', () {
    test('keeps group, metric, view, tab and filter', () {
      expect(
        const MetricsPlace(
          'a',
          group: MetricGroup.host,
          metric: 'disk-usable',
        ).on('b').address.toString(),
        '/server/b/metrics?group=host&metric=disk-usable',
      );
      expect(
        const TuningPlace(
          'a',
          kind: 'changed',
          query: 'hopper',
        ).on('b').address.toString(),
        '/server/b/tuning?kind=changed&q=hopper',
      );
      expect(
        const ProfilerPlace(
          'a',
          view: ProfileViewKind.tree,
          owner: 'iris',
        ).on('b').address.toString(),
        '/server/b/profiler?view=tree',
      );
    });

    test('drops what belongs to one server', () {
      expect(const NowPlace('a', problem: 'x').on('b'), const NowPlace('b'));
      expect(
        const MapPlace(
          'a',
          world: 'w',
          map: 'm',
          x: 1,
          z: 2,
          radius: 3,
        ).on('b'),
        const MapPlace('b', map: 'm'),
      );
      expect(const SnapshotPlace('a', 'x').on('b'), const SnapshotsPlace('b'));
      expect(
        const PluginsPlace('a', owner: 'x').on('b'),
        const PluginsPlace('b'),
      );
      expect(const PacksPlace('a', pack: 'x').on('b'), const PacksPlace('b'));
      expect(
        const ConsolePlace('a', action: 'x').on('b'),
        const ConsolePlace('b'),
      );
    });
  });

  group('RouteState', () {
    (MemoryHistory, RouteState) open(String address, {bool fromDisk = false}) {
      final MemoryHistory history = MemoryHistory(Uri.parse(address));
      return (history, RouteState(history, fromDisk: fromDisk));
    }

    test('an old address is replaced by the new one, without a step', () {
      final (MemoryHistory history, RouteState route) = open(
        '/server/s1/performance?tab=memory',
      );
      expect(route.place, const MetricsPlace('s1', group: MetricGroup.memory));
      expect(history.snapshot(), <String>['/server/s1/metrics?group=memory']);
    });

    test('the code of a pairing link leaves the address at once', () {
      final (MemoryHistory history, RouteState route) = open('/pair#$_code');
      expect(route.place, const PairPlace());
      expect(history.snapshot(), <String>['/pair']);
      expect(route.takePairingCode(), _code);
      expect(route.takePairingCode(), isNull);
    });

    test('a second link in the same tab gives its own code', () {
      final (MemoryHistory history, RouteState route) = open('/fleet');
      int told = 0;
      route.addListener(() => told++);
      history.open(Uri.parse('/pair#$_code'));
      expect(told, 1);
      expect(route.takePairingCode(), _code);
      expect(history.location.toString(), '/pair');
    });

    test('a damaged link is not taken for none', () {
      final (MemoryHistory history, RouteState route) = open('/pair#RCT2.abc');
      expect(route.takePairingCode(), 'RCT2.abc');
      expect(history.snapshot(), <String>['/pair']);
      history.open(Uri.parse('/pair#'));
      expect(route.takePairingCode(), isNull);
      history.open(Uri.parse('/fleet#hello'));
      expect(route.takePairingCode(), isNull);
    });

    test('go adds a step, change does not, Back returns', () {
      final (MemoryHistory history, RouteState route) = open('/fleet');
      route
        ..go(const MetricsPlace('s1'))
        ..change(const MetricsPlace('s1', metric: 'tick-time'))
        ..go(const MetricsPlace('s1', metric: 'tick-time'));
      expect(history.snapshot(), <String>[
        '/fleet',
        '/server/s1/metrics?metric=tick-time',
      ]);
      history.back();
      expect(route.place, const ServersPlace());
    });

    test('back goes to the list that opened the thing, else puts it there', () {
      final (MemoryHistory history, RouteState route) = open(
        '/server/s1/profiler?tab=snapshots&kind=profile',
      );
      route
        ..go(const SnapshotPlace('s1', 'abc'))
        ..change(const SnapshotPlace('s1', 'abc', view: ProfileViewKind.flame))
        ..back(const SnapshotsPlace('s1'));
      expect(
        route.place,
        const SnapshotsPlace('s1', kind: SnapshotKind.profile),
      );
      expect(history.snapshot(), hasLength(1));

      final (MemoryHistory other, RouteState direct) = open(
        '/server/s1/profiler/snapshot/abc',
      );
      direct.back(const SnapshotsPlace('s1'));
      expect(direct.place, const SnapshotsPlace('s1'));
      expect(other.snapshot(), hasLength(1));
    });

    test('a link from disk stands behind the hash', () {
      expect(
        open('/', fromDisk: true).$2.href(const NowPlace('s1')),
        '#/server/s1',
      );
      expect(open('/').$2.href(const NowPlace('s1')), '/server/s1');
    });
  });
}
