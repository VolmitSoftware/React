import 'dart:async';

import 'package:clock/clock.dart';

import '../model/metric_history.dart';
import '../model/range_history.dart';
import '../model/sampler_sample.dart';
import '../model/series_view.dart';
import '../model/server_snapshot.dart';
import '../model/stored_series.dart';
import '../service/client_interfaces.dart';
import 'loads.dart';
import 'notifier.dart';
import 'range_pick.dart';

/// What is asked for in one go: a sampler over a range, or with a null id
/// the buckets of every chart sampler.
typedef _Ask = (String? id, ChartRange range);

/// The series of one server's charts. A chart says with [want] what is on
/// screen and reads it with [view]. An answer loads once, live frames then
/// extend it. Owned by the server's session.
class SeriesStore extends Notifier {
  SeriesStore(
    this._client,
    Stream<ServerSnapshot> frames, {
    required this.pick,
    this._latest,
    Stream<void> returns = const Stream<void>.empty(),
  }) {
    _frames = frames.listen(_onFrame);
    _returns = returns.listen((void _) => _onReturn());
    pick.addListener(_changed);
  }

  /// Answers for single samplers that stay after their chart has gone.
  static const int keptAnswers = 8;

  /// How long such an answer shows again without asking.
  static const Duration freshFor = Duration(seconds: 30);

  /// How far a live chart reaches back into what the server stored, so that
  /// it does not start empty.
  static const Duration liveLead = Duration(minutes: 10);

  static const int _maxPoints = 1200;
  static const int _pageSize = 256;
  static const int _maxPages = 64;

  final IHistoryClient _client;
  final RangePick pick;
  late final StreamSubscription<ServerSnapshot> _frames;
  late final StreamSubscription<void> _returns;
  ServerSnapshot? _latest;
  Set<_Ask> _wanted = const <_Ask>{};
  final Map<ChartRange, RangeHistory> _buckets = <ChartRange, RangeHistory>{};
  final Map<_Ask, StoredSeries> _answers = <_Ask, StoredSeries>{};
  final Map<_Ask, Object> _errors = <_Ask, Object>{};
  final Map<_Ask, DateTime> _failedAt = <_Ask, DateTime>{};
  final Set<_Ask> _inFlight = <_Ask>{};

  /// Asked before the server was back, so that they may still fail.
  final Set<_Ask> _early = <_Ask>{};
  final Map<String, SeriesView> _views = <String, SeriesView>{};

  static _Ask _askFor(String id, ChartRange range) =>
      range.bucketed && kChartSamplerIds.contains(id)
      ? (null, range)
      : (id, range);

  /// Names the samplers on screen, in place of those named before, and asks
  /// for what is not there yet. [also] has those of charts with a range of
  /// their own.
  void want(
    Set<String> ids,
    ChartRange range, {
    Map<ChartRange, Set<String>> also = const <ChartRange, Set<String>>{},
  }) {
    if (disposed) return;
    final Set<_Ask> before = _wanted;
    _wanted = <_Ask>{
      for (final String id in ids) _askFor(id, range),
      for (final MapEntry<ChartRange, Set<String>> other in also.entries)
        for (final String id in other.value) _askFor(id, other.key),
    };
    bool asks = false;
    for (final _Ask ask in _wanted) {
      if (before.contains(ask)) continue;
      // Showing it again after an error asks again.
      _errors.remove(ask);
      final StoredSeries? answer = _answers[ask];
      final bool there = ask.$1 == null
          ? _buckets.containsKey(ask.$2)
          : answer != null && clock.now().difference(answer.askedAt) < freshFor;
      if (there) continue;
      asks = true;
      unawaited(_load(ask));
    }
    if (asks) _changed();
  }

  /// Asks again for what is on screen.
  void retry() {
    if (disposed || _wanted.isEmpty) return;
    for (final _Ask ask in _wanted) {
      _errors.remove(ask);
      unawaited(_load(ask));
    }
    _changed();
  }

  /// The server answers again: what failed meanwhile is asked once more.
  void _onReturn() {
    if (disposed) return;
    _early.addAll(_inFlight);
    if (_wanted.any(_errors.containsKey)) retry();
  }

  /// [id] and its [companions] over [range] on one time axis: only times at
  /// which each of them has a value. The same object until something changes.
  SeriesView view(
    String id,
    ChartRange range, {
    List<String> companions = const <String>[],
  }) {
    final List<String> ids = <String>[id, ...companions];
    return _views['${range.id}/${ids.join(',')}'] ??= range.stored
        ? _storedView(ids, range)
        : _liveView(ids);
  }

  Future<void> _load(_Ask ask) async {
    if (!_inFlight.add(ask)) return;
    try {
      if (ask.$1 case final String id) {
        final StoredSeries answer = await _page(id, ask.$2);
        if (disposed) return;
        _answers.remove(ask);
        _answers[ask] = answer;
        _evict();
      } else {
        final RangeHistory answer = await _client.metricRange(
          ask.$2,
          ids: kChartSamplerIds,
        );
        if (disposed) return;
        _buckets[ask.$2] = answer;
      }
      _errors.remove(ask);
    } on Object catch (failure) {
      if (disposed) return;
      _errors[ask] = failure;
      _failedAt[ask] = clock.now();
    } finally {
      _inFlight.remove(ask);
    }
    if (_early.remove(ask) && _errors.remove(ask) != null) {
      unawaited(_load(ask));
    }
    _changed();
  }

  Future<StoredSeries> _page(String id, ChartRange range) async {
    final DateTime asked = clock.now();
    // The server's own time, when a frame has told it.
    final DateTime to = (_latest?.at ?? asked).add(
      const Duration(milliseconds: 1),
    );
    final DateTime? from = switch (range) {
      ChartRange.live => to.subtract(liveLead),
      ChartRange.all => await _firstAt(id, to),
      _ => to.subtract(range.span),
    };
    final List<MetricHistoryPoint> points = <MetricHistoryPoint>[];
    Duration step = Duration.zero;
    DateTime through = to;
    String? cursor;
    int pages = 0;
    if (from != null) {
      do {
        if (++pages > _maxPages) {
          throw StateError('History response exceeded the page safety limit');
        }
        final MetricHistoryPage page = await _client.historyPage(
          ids: cursor == null ? <String>[id] : null,
          from: cursor == null ? from : null,
          to: cursor == null ? to : null,
          maxPoints: _maxPoints,
          pageSize: _pageSize,
          cursor: cursor,
        );
        if (page.series.isNotEmpty) points.addAll(page.series.first.points);
        step = page.resolution;
        through = page.throughAt;
        cursor = page.nextCursor;
      } while (cursor != null);
    }
    points.sort(
      (MetricHistoryPoint left, MetricHistoryPoint right) =>
          left.at.compareTo(right.at),
    );
    return StoredSeries(
      points: points,
      step: step,
      span: range == ChartRange.live ? liveLead : range.span,
      askedAt: asked,
      through: through,
    );
  }

  /// When the server began to store [id]; null when it never did.
  Future<DateTime?> _firstAt(String id, DateTime now) async {
    for (final MetricHistoryDescriptor entry
        in await _client.historyCatalog()) {
      if (entry.id == id) return entry.hasSamples ? entry.firstAt : null;
    }
    return now.subtract(ChartRange.month.span);
  }

  void _evict() {
    if (_answers.length <= keptAnswers) return;
    for (final _Ask ask in _answers.keys.toList()) {
      if (_wanted.contains(ask)) continue;
      _answers.remove(ask);
      if (_answers.length <= keptAnswers) return;
    }
  }

  void _onFrame(ServerSnapshot snapshot) {
    if (disposed) return;
    _latest = snapshot;
    if (_buckets.isNotEmpty) {
      final Map<String, double> values = <String, double>{
        for (final String id in kChartSamplerIds)
          if (snapshot.sampler(id) case final SamplerSample sample)
            id: sample.value,
      };
      for (final ChartRange range in _buckets.keys.toList()) {
        final RangeHistory history = _buckets[range]!;
        history.add(snapshot.at, values);
        if (!history.gapped) continue;
        // The server kept what the page missed. What is on screen is asked
        // for again, the rest when it shows again.
        if (_wanted.contains((null, range))) {
          unawaited(_load((null, range)));
        } else {
          _buckets.remove(range);
        }
      }
    }
    for (final _Ask ask in _answers.keys.toList()) {
      final StoredSeries answer = _answers[ask]!;
      final SamplerSample? sample = snapshot.sampler(ask.$1!);
      if (sample == null) continue;
      answer.add(snapshot.at, sample.value);
      if (!answer.gapped) continue;
      if (!_wanted.contains(ask)) {
        _answers.remove(ask);
      } else if (clock.now().difference(answer.askedAt) >= freshFor) {
        // Not on each frame: a server may store its values late.
        unawaited(_load(ask));
      }
    }
    // One answer may fail while the frames keep coming.
    for (final _Ask ask in _wanted) {
      final Object? error = _errors[ask];
      if (error != null &&
          worthAnotherTry(error) &&
          clock.now().difference(_failedAt[ask]!) >= freshFor) {
        unawaited(_load(ask));
      }
    }
    _changed();
  }

  void _changed() {
    _views.clear();
    if (!disposed) notifyListeners();
  }

  SeriesView _storedView(List<String> ids, ChartRange range) {
    final Set<_Ask> asks = <_Ask>{
      for (final String id in ids) _askFor(id, range),
    };
    final bool loading = asks.any(_inFlight.contains);
    if (asks.length == 1 && asks.single.$1 == null) {
      final RangeHistory? history = _buckets[range];
      if (history == null) {
        return SeriesView(loading: loading, error: _errors[asks.single]);
      }
      final RangeView view = history.view(ids);
      return SeriesView(
        times: view.times,
        lines: <SeriesLine>[
          for (final MapEntry<String, List<double>> line in view.values.entries)
            SeriesLine(line.key, line.value),
        ],
        step: range.step,
        loading: loading,
      );
    }
    final Map<String, Map<int, double>> series = <String, Map<int, double>>{};
    Duration step = Duration.zero;
    Object? error;
    for (final String id in ids) {
      final _Ask ask = _askFor(id, range);
      if (ask.$1 == null) {
        final RangeView? view = _buckets[range]?.view(<String>[id]);
        final List<double> values = view?.values[id] ?? const <double>[];
        series[id] = <int, double>{
          for (int index = 0; index < values.length; index++)
            view!.times[index].millisecondsSinceEpoch: values[index],
        };
      } else if (_answers[ask] case final StoredSeries answer) {
        if (answer.step > step) step = answer.step;
        series[id] = <int, double>{
          for (final MetricHistoryPoint point in answer.points)
            point.at.millisecondsSinceEpoch: point.average,
        };
      }
      if (series[id]?.isEmpty ?? true) error ??= _errors[ask];
    }
    series.removeWhere((String _, Map<int, double> values) => values.isEmpty);
    if (series.isEmpty) return SeriesView(loading: loading, error: error);
    if (ids.length == 1) {
      final List<MetricHistoryPoint> points = _answers[asks.single]!.points;
      return SeriesView(
        times: <DateTime>[
          for (final MetricHistoryPoint point in points) point.at,
        ],
        lines: <SeriesLine>[
          SeriesLine(ids.single, <double>[
            for (final MetricHistoryPoint point in points) point.average,
          ]),
          SeriesLine(ids.single, <double>[
            for (final MetricHistoryPoint point in points) point.minimum,
          ], bound: SeriesBound.lowest),
          SeriesLine(ids.single, <double>[
            for (final MetricHistoryPoint point in points) point.maximum,
          ], bound: SeriesBound.highest),
        ],
        step: step,
        loading: loading,
      );
    }
    return _together(series, step: step, loading: loading);
  }

  /// The latest frames one by one, after the stored values before them.
  SeriesView _liveView(List<String> ids) {
    final List<double> stamps = _latest?.times ?? const <double>[];
    final Map<String, Map<int, double>> series = <String, Map<int, double>>{};
    for (final String id in ids) {
      final List<double> recent =
          _latest?.sampler(id)?.history ?? const <double>[];
      final int count = recent.length < stamps.length
          ? recent.length
          : stamps.length;
      final int first = count == 0
          ? _latest?.at.millisecondsSinceEpoch ?? 0
          : stamps[stamps.length - count].round();
      final StoredSeries? lead = _answers[(id, ChartRange.live)];
      final Map<int, double> values = <int, double>{
        for (final MetricHistoryPoint point
            in lead?.points ?? const <MetricHistoryPoint>[])
          if (point.at.millisecondsSinceEpoch < first)
            point.at.millisecondsSinceEpoch: point.average,
        for (int index = 0; index < count; index++)
          stamps[stamps.length - count + index].round():
              recent[recent.length - count + index],
      };
      if (values.isNotEmpty) series[id] = values;
    }
    return _together(series);
  }

  static SeriesView _together(
    Map<String, Map<int, double>> series, {
    Duration step = Duration.zero,
    bool loading = false,
  }) {
    if (series.isEmpty) return SeriesView(loading: loading);
    final List<int> times = <int>[
      for (final int time in series.values.first.keys)
        if (series.values.every(
          (Map<int, double> values) => values.containsKey(time),
        ))
          time,
    ];
    return SeriesView(
      times: <DateTime>[
        for (final int time in times) DateTime.fromMillisecondsSinceEpoch(time),
      ],
      lines: <SeriesLine>[
        for (final MapEntry<String, Map<int, double>> line in series.entries)
          SeriesLine(line.key, <double>[
            for (final int time in times) line.value[time]!,
          ]),
      ],
      step: step,
      loading: loading,
    );
  }

  @override
  void dispose() {
    if (disposed) return;
    unawaited(_frames.cancel());
    unawaited(_returns.cancel());
    pick.removeListener(_changed);
    super.dispose();
  }
}
