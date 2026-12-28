library;

import 'package:react_web/model/metric_history.dart';
import 'package:react_web/model/stored_series.dart';
import 'package:test/test.dart';

final DateTime _start = DateTime(2026);

DateTime _after(int seconds) => _start.add(Duration(seconds: seconds));

StoredSeries _series({
  Duration span = Duration.zero,
  int count = 1,
  bool empty = false,
}) => StoredSeries(
  points: <MetricHistoryPoint>[
    if (!empty)
      MetricHistoryPoint(
        at: _start,
        average: 10,
        minimum: 8,
        maximum: 12,
        last: 10,
        count: count,
      ),
  ],
  step: const Duration(minutes: 1),
  span: span,
  askedAt: _start,
  through: _start,
);

void main() {
  test('a reading in the newest step joins its average and bounds', () {
    final StoredSeries series = _series(count: 3)..add(_after(30), 14);
    final MetricHistoryPoint point = series.points.single;
    expect(point.average, 11);
    expect(point.minimum, 8);
    expect(point.maximum, 14);
    expect(point.last, 14);
    expect(point.count, 4);
  });

  test('a later reading opens a step on the grid of the server', () {
    final StoredSeries series = _series()..add(_after(130), 14);
    expect(series.points, hasLength(2));
    expect(series.points.last.at, _after(120));
    expect(series.gapped, isFalse);
  });

  test('leaves out what the server counted, and what is no number', () {
    final StoredSeries series = _series()
      ..add(_start, 90)
      ..add(_after(90), double.nan);
    expect(series.points.single.average, 10);
  });

  test('a skip of three steps is a gap', () {
    final StoredSeries series = _series()..add(_after(240), 14);
    expect(series.gapped, isTrue);
  });

  test('the window keeps its length', () {
    final StoredSeries series = _series(span: const Duration(minutes: 2))
      ..add(_after(60), 1)
      ..add(_after(120), 2)
      ..add(_after(180), 3);
    expect(series.points.first.at, _after(60));
    expect(series.points, hasLength(3));
  });

  test('starts empty where the server stored nothing', () {
    final StoredSeries series = _series(empty: true)..add(_after(5), 3);
    expect(series.points.single.at, _after(5));
  });
}
