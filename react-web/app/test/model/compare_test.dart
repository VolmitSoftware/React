library;

import 'package:react_web/model/compare.dart';
import 'package:react_web/state/connection_manager.dart';
import 'package:react_web/state/server_live.dart';
import 'package:test/test.dart';

import '../support/snapshots.dart';

MetricReading _reading(String name, double value) =>
    (id: name, name: name, sample: testSample('tick-time', value));

List<String> _names(List<MetricReading> readings) => <String>[
  for (final MetricReading reading in readings) reading.name,
];

void main() {
  final List<MetricReading> readings = <MetricReading>[
    _reading('Mid', 30),
    _reading('Low', 10),
    _reading('High', 50),
  ];

  group('rankReadings', () {
    test('puts the lowest first where lower is better', () {
      for (final String cost in <String>[
        'tick-time',
        'memory-used',
        'incident-score',
        'gc-time-percent',
        'player-ping-p95',
      ]) {
        expect(_names(rankReadings(readings, cost)), <String>[
          'Low',
          'Mid',
          'High',
        ], reason: cost);
      }
    });

    test('puts the highest first where higher is better', () {
      expect(_names(rankReadings(readings, 'ticks-per-second')), <String>[
        'High',
        'Mid',
        'Low',
      ]);
    });

    test('servers that read the same share a rank and keep name order', () {
      final List<MetricReading> ranked = rankReadings(<MetricReading>[
        (
          id: 'c',
          name: 'Purpur',
          sample: testSample('ticks-per-second', 19.98, display: '20'),
        ),
        (
          id: 'a',
          name: 'Folia',
          sample: testSample('ticks-per-second', 19.99, display: '20'),
        ),
        (
          id: 'b',
          name: 'Paper',
          sample: testSample('ticks-per-second', 18.5, display: '18.5'),
        ),
      ], 'ticks-per-second');
      expect(_names(ranked), <String>['Folia', 'Purpur', 'Paper']);
      expect(competitionRanks(ranked), <int>[1, 1, 3]);
    });
  });

  group('readMetric', () {
    test('reads a server paired twice once', () {
      final List<MetricReading> read = readMetric(<FleetServerLive>[
        liveServer(
          'a1',
          'Alpha',
          fingerprint: 'f1',
          samplers: <String, double>{'tick-time': 10},
        ),
        liveServer(
          'a2',
          'Alpha',
          fingerprint: 'f1',
          samplers: <String, double>{'tick-time': 10},
        ),
        liveServer(
          'b',
          'Beta',
          fingerprint: 'f2',
          samplers: <String, double>{'tick-time': 20},
        ),
      ], 'tick-time');
      expect(_names(read), <String>['Alpha', 'Beta']);
    });

    test('leaves out servers without a connection or without the value', () {
      final List<MetricReading> read = readMetric(<FleetServerLive>[
        liveServer(
          'a',
          'Cached',
          state: ConnState.offline,
          samplers: <String, double>{'tick-time': 10},
        ),
        liveServer('b', 'Empty'),
        liveServer('c', 'Live', samplers: <String, double>{'tick-time': 20}),
      ], 'tick-time');
      expect(_names(read), <String>['Live']);
    });
  });
}
