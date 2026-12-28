import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/ages.dart';
import '../../model/limits.dart';
import '../../model/metric_catalog.dart';
import '../../model/metric_history.dart';
import '../../model/range_history.dart';
import '../../model/reading.dart';
import '../../model/sampler_sample.dart';
import '../../model/series_view.dart';
import '../../plot/time_chart.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'metric_rows.dart';
import 'metrics_model.dart';
import 'series_follow.dart';
import 'series_sum.dart';

/// The picked metric over time, with its figures under it. It fills the
/// height that it gets, or is as high as [height] asks.
class MetricChart extends StatelessWidget {
  const MetricChart(this.model, {this.height, super.key});

  final MetricsModel model;

  /// Of the chart alone. Null fills the pane.
  final double? height;

  /// What stands over and under the lines, with the padding.
  static const double around = 90;
  static const double _padding = 16;
  static const String _pane = 'metric-chart-pane';
  static const String _stack = 'metric-chart-stack';

  static const BoxStyle _part = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(4),
    shrink: 0,
    padding: Insets.symmetric(
      vertical: Length.px(8),
      horizontal: Length.px(textInset),
    ),
  );
  static const BoxStyle _fills = BoxStyle(
    grow: 1,
    shrink: 1,
    basis: Length.zero,
    minHeight: Length.zero,
    overflowY: BoxOverflow.hidden,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    id: _pane,
    styles: <BoxStyle>[_part, if (height == null) _fills],
    children: <Widget>[
      _Look(
        model,
        builder:
            (
              BuildContext context,
              MetricLine line,
              List<ChartRange> offers, {
              required bool made,
            }) => height == null
            ? _Filled(
                builder: (double height) =>
                    _chart(line, offers, height, made: made),
              )
            : _chart(line, offers, height!, made: made),
      ),
    ],
  );

  Widget _chart(
    MetricLine line,
    List<ChartRange> offers,
    double height, {
    required bool made,
  }) {
    final List<String> companions = model.companionsOf(line.id);
    if (made) {
      return Follow<SeriesView>(
        of: <Watchable>[?model.host],
        pick: () => model.host!.series(line.id, companions: companions),
        builder: (BuildContext context, SeriesView series) =>
            _drawn(line, companions, series, ChartRange.live, height),
      );
    }
    return SeriesFollow(
      server: model.server,
      id: line.id,
      companions: companions,
      offers: offers,
      builder: (BuildContext context, SeriesView series, ChartRange range) =>
          _drawn(line, companions, series, range, height),
    );
  }

  Widget _drawn(
    MetricLine line,
    List<String> companions,
    SeriesView series,
    ChartRange range,
    double height,
  ) {
    final SamplerSample? sample = model.sampleOf(line.id);
    final ChartUnit unit = chartUnitOf(sample, <double>[
      for (final SeriesLine each in series.lines) ...each.values,
    ], unit: line.unit);
    return StyledBox(
      id: _stack,
      styles: const <BoxStyle>[
        BoxStyle(
          display: BoxDisplay.flex,
          direction: FlexDirection.column,
          rowGap: Length.px(4),
          shrink: 0,
        ),
      ],
      children: <Widget>[
        Follow<double?>(
          of: <Watchable>[model.console.alerts],
          pick: () => limitOf(line.id, model.console.alerts.limits),
          builder: (BuildContext context, double? limit) => TimeChart(
            id: 'metric-chart',
            label: line.name,
            series: series,
            range: range,
            names: <String, String>{
              line.id: companions.isEmpty ? line.name : _nameOf(line.id),
              for (final String id in companions)
                id: percentileOf(id) ?? _nameOf(id),
            },
            dashed: model.detailsOf(line.id).toSet(),
            unit: unit,
            limit: limit,
            height: height,
            retry: model.server.series?.retry,
            showsNewest: false,
          ),
        ),
        _Figures(
          model,
          line: line,
          series: series,
          range: range,
          sample: sample,
          unit: unit,
        ),
      ],
    );
  }

  String _nameOf(String id) =>
      metricRow(id)
          .name(model.sampleOf(id), modded: model.server.identity.modded);
}

/// Builds the chart again when another metric is picked, or when what it can
/// show changes.
class _Look extends StatelessWidget {
  const _Look(this.model, {required this.builder});

  final MetricsModel model;
  final Widget Function(
    BuildContext context,
    MetricLine line,
    List<ChartRange> offers, {
    required bool made,
  })
  builder;

  @override
  Widget build(BuildContext context) => Follow<String?>(
    of: <Watchable>[model, model.server.catalog, model.live, ?model.host],
    pick: () => switch (model.picked) {
      final MetricLine line => <Object>[
        line.shape,
        model.advanced,
        model.madeHere(line.id),
        model.offers.length,
      ].join('\n'),
      null => null,
    },
    builder: (BuildContext context, String? _) => switch (model.picked) {
      final MetricLine line => builder(
        context,
        line,
        model.offers,
        made: model.madeHere(line.id),
      ),
      null => nothing,
    },
  );
}

/// Gives the chart the height that its pane has left beside the lines over
/// and under it.
class _Filled extends StatefulWidget {
  const _Filled({required this.builder});

  final Widget Function(double height) builder;

  @override
  State<_Filled> createState() => _FilledState();
}

class _FilledState extends State<_Filled> {
  static const double _least = 96;
  double _height = 280;
  final List<VoidCallback> _stops = <VoidCallback>[];

  @override
  void initState() {
    final PageWindow window = PageWindow.of(context);
    _stops
      ..add(window.onSize(MetricChart._pane, _measure))
      ..add(window.onSize(MetricChart._stack, _measure));
  }

  @override
  void dispose() {
    for (final VoidCallback stop in _stops) {
      stop();
    }
  }

  void _measure() {
    if (!mounted) return;
    final PageWindow window = PageWindow.of(context);
    final double? all = window.areaOf(MetricChart._pane)?.height;
    if (all == null || all == 0) return;
    final double beside = switch (window.areaOf(MetricChart._stack)?.height) {
      final double stack when stack > _height =>
        stack - _height + MetricChart._padding,
      _ => MetricChart.around,
    };
    final double left = (all - beside).floorToDouble();
    final double next = left < _least ? _least : left;
    if (next != _height) setState(() => _height = next);
  }

  @override
  Widget build(BuildContext context) => widget.builder(_height);
}

/// "Average 41 ms, Lowest 18 ms, Highest 142 ms", and how the values were
/// taken. The header has the one from now.
class _Figures extends StatelessWidget {
  const _Figures(
    this.model, {
    required this.line,
    required this.series,
    required this.range,
    required this.sample,
    required this.unit,
  });

  final MetricsModel model;
  final MetricLine line;
  final SeriesView series;
  final ChartRange range;
  final SamplerSample? sample;
  final ChartUnit unit;

  static const String _container = 'figures';
  static const BoxWhen _narrow = BoxWhen.boxAtMost(
    Length.px(560),
    container: _container,
  );
  static const BoxStyle _box = BoxStyle(container: _container, shrink: 0);
  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(20),
    minHeight: Length.px(36),
    minWidth: Length.zero,
    tabularFigures: true,
    whiteSpace: WhiteSpace.nowrap,
    on: <BoxOn>[BoxOn(_narrow, BoxStyle(columnGap: Length.px(8)))],
  );
  static const BoxStyle _figure = BoxStyle(
    display: BoxDisplay.flex,
    columnGap: Length.px(6),
    minWidth: Length.zero,
    on: <BoxOn>[
      BoxOn(
        _narrow,
        BoxStyle(direction: FlexDirection.column, grow: 1, basis: Length.zero),
      ),
    ],
  );
  static const BoxStyle _name = BoxStyle(
    on: <BoxOn>[BoxOn(_narrow, BoxStyle(fontSize: Length.rem(.75)))],
  );
  static const BoxStyle _value = BoxStyle(weight: 600);
  static const BoxStyle _how = BoxStyle(
    grow: 1,
    minWidth: Length.zero,
    textAlign: TextAlign.end,
    on: <BoxOn>[BoxOn(_narrow, BoxStyle(display: BoxDisplay.none))],
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final SeriesSum? sum = SeriesSum.of(series);
    final String how = _taken(sum);
    return StyledBox(
      id: 'metric-figures',
      styles: const <BoxStyle>[_box],
      children: <Widget>[
        StyledBox(
          styles: const <BoxStyle>[_row],
          children: <Widget>[
            if (sum != null) ...<Widget>[
              if (sample == null)
                _entry(context, c, WatchText.metricsLast, _write(sum.last)),
              _entry(context, c, WatchText.metricsAverage, _write(sum.average)),
              _entry(context, c, WatchText.metricsLowest, _write(sum.lowest)),
              _entry(context, c, WatchText.metricsHighest, _write(sum.highest)),
            ],
            StyledBox.text(
              how,
              title: how,
              styles: <BoxStyle>[
                oneLine,
                _how,
                BoxStyle(color: c.muted),
              ],
            ),
          ],
        ),
      ],
    );
  }

  Widget _entry(
    BuildContext context,
    WorkColors c,
    WatchText name,
    String value,
  ) => StyledBox(
    styles: const <BoxStyle>[_figure],
    children: <Widget>[
      StyledBox.text(
        reactorText(name),
        styles: <BoxStyle>[
          _name,
          BoxStyle(color: c.muted),
        ],
      ),
      StyledBox.text(
        value,
        reading: sideFor(context, value),
        styles: const <BoxStyle>[_value],
      ),
    ],
  );

  String _write(double value) => switch (sample) {
    final SamplerSample now => readingAt(now, value).text,
    null => unit.write(value / unit.per, 1),
  };

  /// "every 10 s, 360 values, stored since 2026-11-02".
  String _taken(SeriesSum? sum) {
    final MetricHistoryDescriptor? stored = model.advanced
        ? model.storedOf(line.id)
        : null;
    return <String>[
      if (line.lastAt case final DateTime last)
        reactorText(WatchText.metricsLastValue, <String, Object?>{
          'date': dayText(last),
        }),
      if (sum != null) ...<String>[
        if (range.stored && series.step > Duration.zero)
          reactorText(WatchText.metricsEvery, <String, Object?>{
            'step': ageText(DateTime(2000), DateTime(2000).add(series.step)),
          }),
        reactorText(WatchText.metricsCount, <String, Object?>{
          'count': sum.count,
        }),
      ],
      if (stored != null && stored.hasSamples)
        reactorText(WatchText.metricsStoredSince, <String, Object?>{
          'date': dayText(stored.firstAt),
        }),
    ].join(', ');
  }
}

/// "2026-11-02".
String dayText(DateTime at) => stampText(at).substring(0, 10);
