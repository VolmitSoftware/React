import '../../model/series_view.dart';

/// The line under a chart in figures.
final class SeriesSum {
  const SeriesSum({
    required this.last,
    required this.average,
    required this.lowest,
    required this.highest,
    required this.count,
  });

  final double last;
  final double average;
  final double lowest;
  final double highest;
  final int count;

  /// Of the first line of [series], with the readings behind its averages
  /// where the server has kept them. Null without values.
  static SeriesSum? of(SeriesView series) {
    final List<double> values =
        series.lines.firstOrNull?.values ?? const <double>[];
    if (values.isEmpty) return null;
    final String id = series.lines.first.id;
    double sum = 0;
    double lowest = double.infinity;
    double highest = double.negativeInfinity;
    for (final double value in values) {
      sum += value;
      if (value < lowest) lowest = value;
      if (value > highest) highest = value;
    }
    for (final SeriesLine line in series.lines) {
      if (line.id != id || line.bound == SeriesBound.average) continue;
      for (final double value in line.values) {
        if (value < lowest) lowest = value;
        if (value > highest) highest = value;
      }
    }
    return SeriesSum(
      last: values.last,
      average: sum / values.length,
      lowest: lowest,
      highest: highest,
      count: values.length,
    );
  }
}
