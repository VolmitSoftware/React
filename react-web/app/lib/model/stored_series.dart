/// One sampler over one stored range, from the pages of `GET
/// /metrics/history`, extended with the live frames that came after them.
library;

import 'dart:math' as math;

import 'metric_history.dart';

class StoredSeries {
  StoredSeries({
    required this.points,
    required this.step,
    required this.span,
    required this.askedAt,
    required this._through,
  });

  /// Oldest first.
  final List<MetricHistoryPoint> points;

  /// How far the server put two points apart.
  final Duration step;

  /// The length of the window; zero keeps every point.
  final Duration span;
  final DateTime askedAt;

  /// The newest reading that [points] holds.
  DateTime _through;
  bool _gapped = false;

  /// True once live frames skipped three points or more: the server holds
  /// what the page missed.
  bool get gapped => _gapped;

  /// Adds one live reading. One that the server has already counted is left
  /// out.
  void add(DateTime at, double value) {
    if (!value.isFinite || !at.isAfter(_through)) return;
    _through = at;
    final MetricHistoryPoint? last = points.lastOrNull;
    final int stepMs = math.max(1, step.inMilliseconds);
    final int ahead = last == null
        ? 1
        : at.difference(last.at).inMilliseconds ~/ stepMs;
    if (last != null && ahead < 1) {
      points.last = MetricHistoryPoint(
        at: last.at,
        average: (last.average * last.count + value) / (last.count + 1),
        minimum: math.min(last.minimum, value),
        maximum: math.max(last.maximum, value),
        last: value,
        count: last.count + 1,
      );
      return;
    }
    if (last != null && ahead > 3) _gapped = true;
    points.add(
      MetricHistoryPoint(
        at: last == null
            ? at
            : last.at.add(Duration(milliseconds: ahead * stepMs)),
        average: value,
        minimum: value,
        maximum: value,
        last: value,
        count: 1,
      ),
    );
    if (span == Duration.zero) return;
    final DateTime oldest = at.subtract(span);
    int left = 0;
    while (left < points.length && points[left].at.isBefore(oldest)) {
      left++;
    }
    if (left > 0) points.removeRange(0, left);
  }
}
