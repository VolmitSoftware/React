import 'package:react_web/model/environment_info.dart';
import 'package:react_web/model/metric_catalog.dart';
import 'package:react_web/model/metric_history.dart';
import 'package:react_web/model/plugin_api_pack.dart';
import 'package:react_web/model/sampler_sample.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/screens/metrics/metric_rows.dart';
import 'package:test/test.dart';

ServerSnapshot _frame(Map<String, double> values) => ServerSnapshot(
  byId: <String, SamplerSample>{
    for (final MapEntry<String, double> each in values.entries)
      each.key: SamplerSample(
        id: each.key,
        name: each.key,
        suffix: '',
        value: each.value,
        display: '${each.value}',
        min: each.value,
        max: each.value,
        history: const <double>[],
      ),
  },
  at: DateTime(2026),
);

MetricHistoryDescriptor _stored(String id, {String name = '', int days = 3}) =>
    MetricHistoryDescriptor(
      id: id,
      name: name.isEmpty ? id : name,
      suffix: 'ms',
      firstAt: DateTime(2026),
      lastAt: DateTime(2026, 2, days),
      available: false,
    );

EnvironmentMount _mount(String path, {String type = 'ext4'}) =>
    EnvironmentMount(
      name: 'disk',
      mount: path,
      description: '',
      type: type,
      totalBytes: 100,
      freeBytes: 40,
      usableBytes: 40,
    );

PluginApiPack _pack() => PluginApiPack.fromJson(<String, Object?>{
  'id': 'shop',
  'name': 'Shop pack',
  'targetPlugin': 'Shop',
  'metrics': <Map<String, Object?>>[
    <String, Object?>{
      'id': 'sales',
      'samplerId': 'api-shop-sales',
      'displayName': 'Shop Sales',
      'available': false,
      'availabilityReason': 'plugin-missing',
    },
  ],
});

void main() {
  late FirstSeen seen;
  setUp(() => seen = FirstSeen());

  MetricSource source(
    Map<String, double> values, {
    List<MetricHistoryDescriptor> catalog = const <MetricHistoryDescriptor>[],
    List<EnvironmentMount> mounts = const <EnvironmentMount>[],
    List<PluginApiPack> packs = const <PluginApiPack>[],
  }) => MetricSource(
    snapshot: _frame(values),
    seen: seen,
    catalog: catalog,
    mounts: mounts,
    packs: packs,
  );

  List<String> idsOf(List<MetricHeading> headings) => <String>[
    for (final MetricHeading heading in headings)
      for (final MetricLine line in heading.lines) line.id,
  ];

  test('a costly mod that comes later goes under the others', () {
    List<String> mods(Map<String, double> values) => <String>[
      for (final String id in idsOf(source(values).headings(MetricGroup.world)))
        if (id.startsWith('worldgen-mod-')) id,
    ];
    expect(
      mods(<String, double>{'worldgen-mod-b': 5, 'worldgen-mod-a': 2}),
      <String>['worldgen-mod-b', 'worldgen-mod-a'],
    );
    expect(
      mods(<String, double>{
        'worldgen-mod-b': 1,
        'worldgen-mod-a': 2,
        'worldgen-mod-c': 9,
      }),
      <String>['worldgen-mod-b', 'worldgen-mod-a', 'worldgen-mod-c'],
    );
  });

  test('what has no reading says when it had the last one', () {
    final MetricSource some = source(
      <String, double>{'ticks-per-second': 20},
      catalog: <MetricHistoryDescriptor>[_stored('tick-time')],
    );
    final MetricLine tick = some
        .headings(MetricGroup.ticks)
        .first
        .lines
        .singleWhere((MetricLine line) => line.id == 'tick-time');
    expect(tick.missing, isTrue);
    expect(tick.lastAt, DateTime(2026, 2, 3));
  });

  test('disks stand in for the space of the server folder', () {
    final MetricSource some = source(
      <String, double>{'disk-usable': 4},
      mounts: <EnvironmentMount>[
        _mount('/srv'),
        _mount('/proc', type: 'proc'),
      ],
    );
    expect(
      idsOf(some.headings(MetricGroup.host)),
      allOf(contains(mountId('/srv')), isNot(contains('disk-usable'))),
    );
    final MetricHeading system = some
        .headings(MetricGroup.host)
        .singleWhere((MetricHeading each) => each.folds);
    expect(idsOf(<MetricHeading>[system]), <String>[mountId('/proc')]);
    expect(
      idsOf(
        source(<String, double>{'disk-usable': 4}).headings(MetricGroup.host),
      ),
      contains('disk-usable'),
    );
  });

  test('a pack names its metrics, with the reason of a missing one', () {
    final MetricSource some = source(
      const <String, double>{},
      packs: <PluginApiPack>[_pack()],
    );
    final MetricHeading shop = some.headings(MetricGroup.plugins).single;
    expect(shop.title, 'Shop pack');
    expect(shop.lines.single.name, 'Sales');
    expect(shop.lines.single.reason, 'plugin-missing');
    expect(some.groupOf('api-shop-sales'), MetricGroup.plugins);
  });

  test('what only the history knows has a row and is found by its name', () {
    final MetricSource some = source(
      <String, double>{'ticks-per-second': 20},
      catalog: <MetricHistoryDescriptor>[
        _stored('gone-rate', name: 'Gone Rate'),
      ],
    );
    expect(idsOf(some.headings(MetricGroup.other)), <String>['gone-rate']);
    expect(idsOf(some.found('gone')), <String>['gone-rate']);
    expect(some.lineOf('gone-rate').name, 'Gone Rate');
  });

  test('a short name says what it is of outside its group', () {
    final MetricSource some = source(const <String, double>{});
    expect(some.lineOf('disk-read-rate').name, 'Disk: Read');
    expect(some.lineOf('memory-used').name, 'Memory: Used');
    expect(some.lineOf('some-old-rate').name, 'Some old rate');
  });

  test('every word of the search has to be there', () {
    final MetricSource some = source(<String, double>{
      'disk-read-rate': 1,
      'disk-write-rate': 1,
    });
    expect(idsOf(some.found('disk  READ')), <String>['disk-read-rate']);
    expect(idsOf(some.found('disk ping')), isEmpty);
  });

  test('a percentile has a short name beside its line', () {
    expect(percentileOf('tick-ms-p95'), 'P95');
    expect(percentileOf('tick-time'), isNull);
  });
}
