/// What one chart draws: the times, and a line of values for each of them.
library;

/// What the values of a line are: the averages, or the lowest and highest
/// reading behind each average.
enum SeriesBound { average, lowest, highest }

final class SeriesLine {
  const SeriesLine(this.id, this.values, {this.bound = SeriesBound.average});

  /// The sampler.
  final String id;
  final List<double> values;
  final SeriesBound bound;
}

final class SeriesView {
  const SeriesView({
    this.times = const <DateTime>[],
    this.lines = const <SeriesLine>[],
    this.step = Duration.zero,
    this.loading = false,
    this.error,
  });

  final List<DateTime> times;

  /// As many values as [times], one line per sampler with data, then the
  /// lowest and highest of a sampler that is alone.
  final List<SeriesLine> lines;

  /// How far two stored values lie apart; zero for live frames.
  final Duration step;

  /// An answer is on its way. What is already there still shows.
  final bool loading;

  /// Why there is nothing to show.
  final Object? error;

  bool get isEmpty => times.isEmpty;
}
