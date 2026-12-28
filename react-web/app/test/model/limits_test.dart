import 'package:arcane_ui/workbench.dart' show WorkTone;
import 'package:react_web/model/alert_thresholds.dart';
import 'package:react_web/model/limits.dart';
import 'package:react_web/model/metric_history.dart';
import 'package:react_web/model/onset.dart';
import 'package:test/test.dart';

const AlertThresholds _limits = AlertThresholds();

MetricHistoryPoint _point(int minute, double value) => MetricHistoryPoint(
  at: DateTime(2026, 11, 20, 14, minute),
  average: value,
  minimum: value,
  maximum: value,
  last: value,
  count: 1,
);

void main() {
  group('toneOf', () {
    const List<(String, double, WorkTone)> at = <(String, double, WorkTone)>[
      ('ticks-per-second', 18, WorkTone.neutral),
      ('ticks-per-second', 17.9, WorkTone.warning),
      ('ticks-per-second', 10, WorkTone.warning),
      ('ticks-per-second', 9.9, WorkTone.problem),
      ('tick-time', 50, WorkTone.neutral),
      ('tick-time', 50.1, WorkTone.warning),
      ('tick-time', 500, WorkTone.warning),
      ('incident-score', 50, WorkTone.neutral),
      ('incident-score', 51, WorkTone.warning),
      ('incident-score', 70, WorkTone.problem),
      ('gc-time-percent', 15, WorkTone.neutral),
      ('gc-time-percent', 15.1, WorkTone.warning),
      ('player-ping-p95', 200, WorkTone.neutral),
      ('player-ping-p95', 201, WorkTone.warning),
      ('jvm-heap-utilization', 90, WorkTone.neutral),
      ('jvm-heap-utilization', 91, WorkTone.warning),
      (kDiskUse, 79, WorkTone.neutral),
      (kDiskUse, 80, WorkTone.warning),
      (kDiskUse, 90, WorkTone.problem),
      ('players', 9000, WorkTone.neutral),
    ];
    for (final (String id, double value, WorkTone tone) in at) {
      test('should be ${tone.name} for $id at $value', () {
        expect(toneOf(id, value, _limits), tone);
      });
    }

    test('should judge the figure that a person reads', () {
      expect(toneOf('ticks-per-second', 17.96, _limits), WorkTone.neutral);
      expect(toneOf('tick-time', 50.04, _limits), WorkTone.neutral);
    });

    test('should follow the limits that a person sets', () {
      final AlertThresholds strict = _limits.copyWith(msptWarn: 40);
      expect(toneOf('tick-time', 45, strict), WorkTone.warning);
      expect(limitOf('tick-time', strict), 40);
    });

    test('should have no rule for a value without a limit', () {
      expect(limitOf('players', _limits), isNull);
    });
  });

  group('onsetIn', () {
    bool low(double value) => value < 15;

    test('should be the first value of the last bad stretch', () {
      final Onset? onset = onsetIn(<MetricHistoryPoint>[
        _point(0, 10),
        _point(1, 20),
        _point(2, 12),
        _point(3, 11),
      ], low);
      expect(onset, Onset(DateTime(2026, 11, 20, 14, 2), exact: true));
    });

    test('should be open when all of them are bad', () {
      final Onset? onset = onsetIn(<MetricHistoryPoint>[
        _point(0, 10),
        _point(1, 9),
      ], low);
      expect(onset!.exact, isFalse);
      expect(onset.at, DateTime(2026, 11, 20, 14));
      expect(onset.text(DateTime(2026, 11, 20, 15)), '1 h or longer');
    });

    test('should be now when the newest value is still fine', () {
      expect(
        onsetIn(<MetricHistoryPoint>[_point(0, 20), _point(1, 20)], low),
        Onset(DateTime(2026, 11, 20, 14, 1), exact: true),
      );
      expect(onsetIn(const <MetricHistoryPoint>[], low), isNull);
    });
  });
}
