library;

import 'dart:async';

import 'package:clock/clock.dart';
import 'package:react_web/model/metric_history.dart';
import 'package:react_web/model/range_history.dart';
import 'package:react_web/model/sampler_sample.dart';
import 'package:react_web/model/series_view.dart';
import 'package:react_web/model/server_snapshot.dart';
import 'package:react_web/service/client_interfaces.dart';
import 'package:react_web/state/range_pick.dart';
import 'package:react_web/state/series_store.dart';
import 'package:test/test.dart';

const int _to = 1763000000000 ~/ 10000 * 10000;

RangeHistory _range(ChartRange range, double value) =>
    RangeHistory.fromJson(<String, Object?>{
      'range': range.id,
      'stepMs': range.step.inMilliseconds,
      'fromMs': _to - ChartRange.buckets * range.step.inMilliseconds,
      'toMs': _to,
      'series': <Map<String, Object?>>[
        <String, Object?>{
          'id': 'tick-time',
          'values': List<double>.filled(ChartRange.buckets, value),
        },
      ],
    });

typedef _PageCall = ({
  List<String>? ids,
  DateTime? from,
  DateTime? to,
  String? cursor,
});

/// Answers buckets with [value], and pages with [pages] in their order.
class _Client implements IHistoryClient {
  final List<ChartRange> asked = <ChartRange>[];
  final List<List<String>?> idsAsked = <List<String>?>[];
  Object? failWith;
  double value = 5;
  Completer<void>? gate;
  final List<_PageCall> pageCalls = <_PageCall>[];
  List<List<MetricHistoryPoint>> pages = <List<MetricHistoryPoint>>[
    <MetricHistoryPoint>[],
  ];
  bool endless = false;
  List<MetricHistoryDescriptor> catalog = const <MetricHistoryDescriptor>[];

  @override
  Future<RangeHistory> metricRange(
    ChartRange range, {
    List<String>? ids,
  }) async {
    asked.add(range);
    idsAsked.add(ids);
    if (gate != null) await gate!.future;
    final Object? failure = failWith;
    if (failure != null) throw failure;
    return _range(range, value);
  }

  @override
  Future<List<MetricHistoryDescriptor>> historyCatalog() async => catalog;

  @override
  Future<MetricHistoryPage> historyPage({
    List<String>? ids,
    DateTime? from,
    DateTime? to,
    int maxPoints = 1200,
    int pageSize = 256,
    String? cursor,
  }) async {
    pageCalls.add((ids: ids, from: from, to: to, cursor: cursor));
    if (gate != null) await gate!.future;
    final Object? failure = failWith;
    if (failure != null) throw failure;
    final int page = int.parse(cursor ?? '0');
    final List<MetricHistoryPoint> points = pages[page % pages.length];
    final DateTime through = points.isEmpty ? _at(_to) : points.last.at;
    return MetricHistoryPage(
      resolution: const Duration(minutes: 1),
      throughAt: through,
      nextCursor: endless || page + 1 < pages.length ? '${page + 1}' : null,
      series: <MetricHistorySeries>[
        MetricHistorySeries(suffix: '', points: points),
      ],
    );
  }
}

DateTime _at(int ms) => DateTime.fromMillisecondsSinceEpoch(ms);

MetricHistoryPoint _point(int minute, double value) => MetricHistoryPoint(
  at: _at(_to).add(Duration(minutes: minute)),
  average: value,
  minimum: value - 1,
  maximum: value + 1,
  last: value,
  count: 1,
);

ServerSnapshot _frame(
  int atMs,
  Map<String, double> values, {
  List<double> times = const <double>[],
  List<double> history = const <double>[],
}) => ServerSnapshot(
  byId: <String, SamplerSample>{
    for (final MapEntry<String, double> entry in values.entries)
      entry.key: SamplerSample(
        id: entry.key,
        name: entry.key,
        suffix: '',
        value: entry.value,
        display: '${entry.value}',
        min: entry.value,
        max: entry.value,
        history: history,
      ),
  },
  at: _at(atMs),
  times: times,
);

Future<void> _settle() => pumpEventQueue();

const Set<String> _tick = <String>{'tick-time'};
const Set<String> _tps = <String>{'tps'};

void main() {
  late _Client client;
  late StreamController<ServerSnapshot> frames;
  late StreamController<void> returns;
  late SeriesStore store;

  setUp(() {
    client = _Client();
    frames = StreamController<ServerSnapshot>.broadcast(sync: true);
    returns = StreamController<void>.broadcast(sync: true);
    store = SeriesStore(
      client,
      frames.stream,
      pick: RangePick(),
      returns: returns.stream,
    );
  });

  tearDown(() async {
    store.dispose();
    await frames.close();
    await returns.close();
  });

  double lastOf(String id, ChartRange range) =>
      store.view(id, range).lines.first.values.last;

  test('asks for nothing before a chart does', () async {
    await _settle();
    expect(store.view('tick-time', ChartRange.hour).isEmpty, isTrue);
    expect(client.asked, isEmpty);
    expect(client.pageCalls, isEmpty);
  });

  group('ranges that the server keeps in buckets', () {
    test('load once, in one request for every chart', () async {
      int notified = 0;
      store.addListener(() => notified++);
      store.want(<String>{'tick-time', 'memory-used'}, ChartRange.hour);
      expect(store.view('tick-time', ChartRange.hour).loading, isTrue);
      await _settle();
      final SeriesView view = store.view('tick-time', ChartRange.hour);
      expect(view.loading, isFalse);
      expect(view.times, hasLength(360));
      expect(view.step, const Duration(seconds: 10));
      expect(client.asked, <ChartRange>[ChartRange.hour]);
      expect(client.idsAsked.single, kChartSamplerIds);
      expect(notified, greaterThanOrEqualTo(2));

      store.want(const <String>{}, ChartRange.live);
      store.want(_tick, ChartRange.hour);
      await _settle();
      expect(client.asked, <ChartRange>[ChartRange.hour]);
    });

    test('are all extended by live frames', () async {
      store.want(_tick, ChartRange.hour);
      await _settle();
      store.want(_tick, ChartRange.day);
      await _settle();
      frames.add(_frame(_to + 1000, <String, double>{'tick-time': 40}));
      expect(lastOf('tick-time', ChartRange.day), 40);
      expect(lastOf('tick-time', ChartRange.hour), 40);
      expect(client.asked, <ChartRange>[ChartRange.hour, ChartRange.day]);
    });

    test('show beside a chart with another range', () async {
      store.want(
        _tick,
        ChartRange.day,
        also: const <ChartRange, Set<String>>{ChartRange.hour: _tick},
      );
      await _settle();
      expect(client.asked, <ChartRange>[ChartRange.day, ChartRange.hour]);
      expect(store.view('tick-time', ChartRange.day).isEmpty, isFalse);
      expect(store.view('tick-time', ChartRange.hour).isEmpty, isFalse);
      frames.add(_frame(_to + 1000, <String, double>{'tick-time': 40}));
      expect(lastOf('tick-time', ChartRange.hour), 40);
    });

    test('show the error until a retry works', () async {
      client.failWith = StateError('offline');
      store.want(_tick, ChartRange.sixHours);
      await _settle();
      final SeriesView failed = store.view('tick-time', ChartRange.sixHours);
      expect(failed.error, isA<StateError>());
      expect(failed.loading, isFalse);
      expect(failed.isEmpty, isTrue);

      client.failWith = null;
      store.retry();
      expect(store.view('tick-time', ChartRange.sixHours).loading, isTrue);
      await _settle();
      final SeriesView view = store.view('tick-time', ChartRange.sixHours);
      expect(view.error, isNull);
      expect(view.isEmpty, isFalse);
    });

    for (final bool early in <bool>[false, true]) {
      test('load by themselves once the server is back'
          '${early ? ', also what still waits' : ''}', () async {
        client.failWith = StateError('offline');
        if (early) client.gate = Completer<void>();
        store.want(_tick, ChartRange.sixHours);
        await _settle();
        if (early) {
          returns.add(null);
          client.gate!.completeError(StateError('offline'));
          client
            ..gate = null
            ..failWith = null;
        } else {
          client.failWith = null;
          returns.add(null);
        }
        await _settle();
        expect(client.asked, hasLength(2));
        final SeriesView view = store.view('tick-time', ChartRange.sixHours);
        expect(view.error, isNull);
        expect(view.isEmpty, isFalse);

        returns.add(null);
        await _settle();
        expect(client.asked, hasLength(2), reason: 'nothing had failed');
      });
    }

    test('load again on show after a gap in the live frames', () async {
      store.want(_tick, ChartRange.hour);
      await _settle();
      client.value = 9;
      frames.add(_frame(_to + 1000, <String, double>{'tick-time': 7}));
      frames.add(_frame(_to + 60000, <String, double>{'tick-time': 8}));
      await _settle();
      expect(client.asked, <ChartRange>[ChartRange.hour, ChartRange.hour]);
      expect(
        store.view('tick-time', ChartRange.hour).lines.first.values.first,
        9,
      );
    });

    test('are dropped by a gap while hidden until they show again', () async {
      store.want(_tick, ChartRange.hour);
      await _settle();
      store.want(const <String>{}, ChartRange.live);
      frames.add(_frame(_to + 1000, <String, double>{'tick-time': 7}));
      frames.add(_frame(_to + 60000, <String, double>{'tick-time': 8}));
      await _settle();
      expect(client.asked, <ChartRange>[ChartRange.hour]);
      store.want(_tick, ChartRange.hour);
      await _settle();
      expect(client.asked, <ChartRange>[ChartRange.hour, ChartRange.hour]);
    });

    test('do not take the place of the range picked after them', () async {
      client.gate = Completer<void>();
      store.want(_tick, ChartRange.hour);
      store.want(_tick, ChartRange.day);
      client.gate!.complete();
      await _settle();
      expect(store.view('tick-time', ChartRange.day).step, ChartRange.day.step);
    });
  });

  group('ranges in pages', () {
    test('ask for 7 and 30 days up to the newest frame', () async {
      frames.add(_frame(_to, <String, double>{'tps': 20}));
      store.want(_tps, ChartRange.week);
      store.want(_tps, ChartRange.month);
      await _settle();
      expect(client.asked, isEmpty);
      expect(client.pageCalls, hasLength(2));
      final _PageCall week = client.pageCalls.first;
      final _PageCall month = client.pageCalls.last;
      expect(week.ids, <String>['tps']);
      expect(week.to, _at(_to + 1));
      expect(week.to!.difference(week.from!), const Duration(days: 7));
      expect(month.to!.difference(month.from!), const Duration(days: 30));
    });

    test('ask from the first stored value for everything', () async {
      client.catalog = <MetricHistoryDescriptor>[
        MetricHistoryDescriptor(
          id: 'tps',
          name: 'TPS',
          suffix: '',
          firstAt: _at(5000),
          lastAt: _at(_to),
        ),
        MetricHistoryDescriptor(
          id: 'never',
          name: 'Never',
          suffix: '',
          firstAt: _at(0),
          lastAt: _at(0),
        ),
      ];
      store.want(_tps, ChartRange.all);
      await _settle();
      expect(client.pageCalls.single.from, _at(5000));

      store.want(const <String>{'never'}, ChartRange.all);
      await _settle();
      expect(client.pageCalls, hasLength(1));
      final SeriesView view = store.view('never', ChartRange.all);
      expect(view.isEmpty, isTrue);
      expect(view.error, isNull);
      expect(view.loading, isFalse);
    });

    test('join their pages in the order of time, with both bounds', () async {
      client.pages = <List<MetricHistoryPoint>>[
        <MetricHistoryPoint>[_point(2, 12), _point(3, 13)],
        <MetricHistoryPoint>[_point(0, 10), _point(1, 11)],
      ];
      store.want(_tps, ChartRange.hour);
      await _settle();
      expect(client.pageCalls, hasLength(2));
      expect(client.pageCalls.last.cursor, '1');
      expect(client.pageCalls.last.ids, isNull);
      expect(client.pageCalls.last.from, isNull);
      final SeriesView view = store.view('tps', ChartRange.hour);
      expect(view.step, const Duration(minutes: 1));
      expect(
        view.lines.map((SeriesLine line) => line.bound),
        SeriesBound.values,
      );
      expect(view.lines[0].values, <double>[10, 11, 12, 13]);
      expect(view.lines[1].values, <double>[9, 10, 11, 12]);
      expect(view.lines[2].values, <double>[11, 12, 13, 14]);
    });

    test('stop with an error after 64 pages', () async {
      client.endless = true;
      store.want(_tps, ChartRange.week);
      await _settle();
      expect(client.pageCalls, hasLength(64));
      expect(store.view('tps', ChartRange.week).error, isA<StateError>());
    });

    test('are asked again only after 30 seconds', () async {
      DateTime now = _at(_to);
      await withClock(Clock(() => now), () async {
        store.want(_tps, ChartRange.hour);
        await _settle();
        store.want(const <String>{}, ChartRange.live);
        now = now.add(const Duration(seconds: 29));
        store.want(_tps, ChartRange.hour);
        await _settle();
        expect(client.pageCalls, hasLength(1));

        store.want(const <String>{}, ChartRange.live);
        now = now.add(const Duration(seconds: 1));
        store.want(_tps, ChartRange.hour);
        await _settle();
        expect(client.pageCalls, hasLength(2));
      });
    });

    test('keep eight answers besides the ones on screen', () async {
      for (int index = 0; index <= SeriesStore.keptAnswers; index++) {
        store.want(<String>{'sampler-$index'}, ChartRange.hour);
        await _settle();
      }
      final int asked = client.pageCalls.length;
      store.want(const <String>{'sampler-1'}, ChartRange.hour);
      await _settle();
      expect(client.pageCalls, hasLength(asked));
      store.want(const <String>{'sampler-0'}, ChartRange.hour);
      await _settle();
      expect(client.pageCalls, hasLength(asked + 1));
    });

    test('grow with the live frames and load again after a gap', () async {
      DateTime now = _at(_to);
      await withClock(Clock(() => now), () async {
        client.pages = <List<MetricHistoryPoint>>[
          <MetricHistoryPoint>[_point(0, 10)],
        ];
        store.want(_tps, ChartRange.hour);
        await _settle();
        frames.add(_frame(_to + 30000, <String, double>{'tps': 20}));
        expect(lastOf('tps', ChartRange.hour), 15);
        now = now.add(const Duration(minutes: 9));
        frames.add(_frame(_to + 540000, <String, double>{'tps': 18}));
        expect(client.pageCalls, hasLength(2));
      });
    });
  });

  group('live', () {
    test('shows the frames after the stored values before them', () async {
      client.pages = <List<MetricHistoryPoint>>[
        <MetricHistoryPoint>[_point(-2, 10), _point(-1, 11), _point(0, 99)],
      ];
      frames.add(
        _frame(
          _to + 2000,
          <String, double>{'tps': 20},
          times: <double>[_to + 0.0, _to + 1000.0, _to + 2000.0],
          history: const <double>[18, 19, 20],
        ),
      );
      store.want(_tps, ChartRange.live);
      await _settle();
      final _PageCall call = client.pageCalls.single;
      expect(call.to!.difference(call.from!), SeriesStore.liveLead);
      final SeriesView view = store.view('tps', ChartRange.live);
      expect(view.lines.single.values, <double>[10, 11, 18, 19, 20]);
      expect(view.times.last, _at(_to + 2000));
    });

    test('a failed lead leaves the frames without an error', () async {
      client.failWith = StateError('no history');
      frames.add(
        _frame(
          _to,
          <String, double>{'tps': 20},
          times: <double>[_to + 0.0],
          history: const <double>[20],
        ),
      );
      store.want(_tps, ChartRange.live);
      await _settle();
      final SeriesView view = store.view('tps', ChartRange.live);
      expect(view.lines.single.values, <double>[20]);
      expect(view.error, isNull);
    });
  });

  test('companions share the times that all of them have', () async {
    frames.add(
      _frame(
        _to + 1000,
        <String, double>{'a': 2, 'b': 2},
        times: <double>[_to + 0.0, _to + 1000.0],
        history: const <double>[1, 2],
      ),
    );
    final SeriesView view = store.view(
      'a',
      ChartRange.live,
      companions: const <String>['b', 'missing'],
    );
    expect(view.lines.map((SeriesLine line) => line.id), <String>['a', 'b']);
    expect(view.times, hasLength(2));
  });

  test('a view stays the same object until something changes', () async {
    store.want(_tick, ChartRange.hour);
    await _settle();
    final SeriesView first = store.view('tick-time', ChartRange.hour);
    expect(store.view('tick-time', ChartRange.hour), same(first));
    frames.add(_frame(_to + 1000, <String, double>{'tick-time': 40}));
    expect(store.view('tick-time', ChartRange.hour), isNot(same(first)));
  });

  test('a pick of the range reaches the listeners', () {
    int notified = 0;
    store.addListener(() => notified++);
    store.pick.select(ChartRange.month);
    expect(notified, 1);
  });

  test('nothing is asked after dispose', () async {
    final SeriesStore other = SeriesStore(
      client,
      frames.stream,
      pick: RangePick(),
    );
    other.dispose();
    other.want(_tick, ChartRange.hour);
    frames.add(_frame(_to + 1000, <String, double>{'tick-time': 7}));
    await _settle();
    expect(client.asked, isEmpty);
  });
}
