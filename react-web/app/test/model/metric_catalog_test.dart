library;

import 'package:react_web/model/metric_catalog.dart';
import 'package:react_web/model/sampler_sample.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:test/test.dart';

import '../support/snapshots.dart';

Iterable<MetricRow> get _rows => <MetricRow>[
  for (final List<MetricSection> sections in kMetricGroups.values)
    for (final MetricSection section in sections) ...section.rows,
];

List<String> _ids(Iterable<SamplerSample> samples) => <String>[
  for (final SamplerSample sample in samples) sample.id,
];

void main() {
  group('the table of rows', () {
    test('names every value once', () {
      final List<String> ids = <String>[
        for (final MetricRow row in _rows) row.id,
      ];
      expect(ids.toSet(), hasLength(ids.length));
      for (final String id in ids) {
        expect(metricRow(id).id, id);
      }
    });

    test('charts only values that have a row themselves', () {
      final Set<String> ids = <String>{
        for (final MetricRow row in _rows) row.id,
      };
      for (final MetricRow row in _rows) {
        expect(ids, containsAll(row.companions), reason: row.id);
        expect(ids, containsAll(row.details), reason: row.id);
        if (row.companions.isNotEmpty) {
          expect(row.companions, contains(row.id));
        }
      }
    });

    test('Simple always has something to show in its groups', () {
      for (final MetricGroup group in kMetricGroups.keys) {
        final bool simple = kMetricGroups[group]!.any(
          (MetricSection section) =>
              section.rows.any((MetricRow row) => !row.advanced),
        );
        expect(simple, !group.advanced, reason: group.name);
      }
    });
  });

  group('metricGroupOf', () {
    test('finds fixed rows, prefixes, plugins and the rest', () {
      expect(metricGroupOf('tick-time'), MetricGroup.ticks);
      expect(metricGroupOf('jvm-heap-utilization'), MetricGroup.memory);
      expect(metricGroupOf('network-out-create'), MetricGroup.host);
      expect(metricGroupOf('worldgen-mod-terralith'), MetricGroup.world);
      expect(metricGroupOf('player-ping-p95'), MetricGroup.players);
      expect(metricGroupOf('wormholes-portals'), MetricGroup.plugins);
      expect(
        metricGroupOf('iris-biome-chunk-share-pie-map'),
        MetricGroup.world,
        reason: 'the map stands with the other hot spots',
      );
      expect(metricGroupOf('react-jobs-queue'), MetricGroup.react);
      expect(metricGroupOf('something-new'), MetricGroup.other);
    });
  });

  group('names', () {
    test('plugins are mods on a modded server', () {
      expect(MetricGroup.plugins.title(modded: false), 'Plugins');
      expect(MetricGroup.plugins.title(modded: true), 'Mods');
      expect(MetricGroup.memory.title(modded: true), 'Memory');
      expect(MetricGroup.react.title(modded: false), 'React');
    });

    test('a row has our name, else the name of the server, else its id', () {
      final SamplerSample sample = testSample(
        'x',
        1,
        name: 'Loader',
        suffix: '%',
      );
      expect(metricRow('tick-time').name(sample, modded: false), 'Tick time');
      expect(metricRow('x').name(sample, modded: false), 'Loader');
      expect(metricRow('x').name(null, modded: false), 'x');
    });

    test('withoutPluginName drops only a leading plugin name', () {
      expect(withoutPluginName('Iris Pregen Queue', 'Iris'), 'Pregen Queue');
      expect(withoutPluginName('Iris', 'Iris'), 'Iris');
      expect(
        withoutPluginName('Total Iris Chunks', 'Iris'),
        'Total Iris Chunks',
      );
    });
  });

  group('meterShare', () {
    double? share(String id, Map<String, double> values) => meterShare(
      metricRow(id),
      testSnapshot(<SamplerSample>[
        for (final MapEntry<String, double> each in values.entries)
          testSample(each.key, each.value),
      ]),
    );

    test('a percent is its own share and never leaves the meter', () {
      expect(
        share('processor-process-load', <String, double>{
          'processor-process-load': 25,
        }),
        0.25,
      );
      expect(
        share('processor-process-load', <String, double>{
          'processor-process-load': 140,
        }),
        1,
      );
    });

    test('used memory is a part of the heap', () {
      expect(
        share('memory-used', <String, double>{
          'memory-used': 512,
          'jvm-heap-utilization': 40,
          'jvm-heap-max': 1024,
        }),
        0.4,
      );
      expect(
        share('memory-used', <String, double>{
          'memory-used': 512,
          'jvm-heap-max': 1024,
        }),
        0.5,
      );
      expect(
        share('memory-used', <String, double>{'memory-used': 512}),
        isNull,
      );
    });

    test('memory of the machine is a part of used and free', () {
      expect(
        share('physical-memory-used', <String, double>{
          'physical-memory-used': 30,
          'physical-memory-free': 10,
        }),
        0.75,
      );
      expect(
        share('physical-memory-used', <String, double>{
          'physical-memory-used': 30,
        }),
        isNull,
      );
    });

    test('a value without a meter or without a reading has none', () {
      expect(share('tick-time', <String, double>{'tick-time': 20}), isNull);
      expect(share('processor-process-load', <String, double>{}), isNull);
    });
  });

  group('samplers found by name', () {
    final ServerSnapshot snapshot = testSnapshot(<SamplerSample>[
      for (int index = 0; index < 10; index++)
        testSample('worldgen-mod-$index', index.toDouble()),
      testSample('chunk-loader-a', 1),
      testSample('chunk-loader-b', 2),
      testSample('chunk-loader-gone', 9, available: false),
      testSample('tick-time', 20),
      testSample('iris-b', 1, name: 'Iris Zebra'),
      testSample('iris-a', 1, name: 'Iris Apple'),
      testSample('iris-biome-chunk-share-pie-map', 1),
      testSample('adapt-off', 1, available: false),
      testSample('pack-value', 1),
      testSample('new-value', 1, name: 'New'),
    ]);

    MetricSection section(String prefix) => kMetricGroups[MetricGroup.world]!
        .singleWhere((MetricSection each) => each.prefixes.contains(prefix));

    test('stand largest first without the unavailable ones', () {
      expect(_ids(foundSamples(section('chunk-loader-'), snapshot)), <String>[
        'chunk-loader-b',
        'chunk-loader-a',
      ]);
    });

    test('the mods that generate the world are the eight most costly', () {
      final List<String> ids = _ids(
        foundSamples(section('worldgen-mod-'), snapshot),
      );
      expect(ids, hasLength(8));
      expect(ids.first, 'worldgen-mod-9');
      expect(ids, isNot(contains('worldgen-mod-1')));
    });

    test('plugins hold their values by name, without empty plugins', () {
      final Map<String, List<SamplerSample>> found =
          availableIntegrationSamples(snapshot);
      expect(found.keys, <String>['Iris']);
      expect(_ids(found['Iris']!), <String>['iris-a', 'iris-b']);
    });

    test('Other holds exactly what no group shows', () {
      expect(
        _ids(otherSamples(snapshot, packs: <String>{'pack-value'})),
        <String>['new-value', 'worldgen-mod-0', 'worldgen-mod-1'],
      );
    });
  });
}
