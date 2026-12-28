import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../frame/frame_state.dart';
import '../../model/alert_thresholds.dart';
import '../../model/limits.dart';
import '../../model/metric_catalog.dart';
import '../../model/range_history.dart';
import '../../model/reading.dart';
import '../../model/sampler_sample.dart';
import '../../model/series_view.dart';
import '../../plot/time_chart.dart';
import '../../state/notifier.dart';
import '../../state/problem_desk.dart';
import '../../ui/ui.dart';
import '../metrics/metric_rows.dart';
import '../metrics/range_tool.dart';
import '../metrics/series_follow.dart';
import 'now_model.dart';

/// The tick time with its limit and what happened meanwhile.
class TickChart extends StatelessWidget {
  const TickChart(this.model, {super.key});

  final NowModel model;

  /// Half the height on a phone would hide the list under it.
  static const double _tall = 220;
  static const double _low = 180;

  /// The line over the chart, with the gap under it.
  static const double _over = 32;

  static const BoxStyle _part = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    shrink: 0,
    padding: Insets.symmetric(
      vertical: Length.px(8),
      horizontal: Length.px(textInset),
    ),
  );
  static const BoxStyle _title = BoxStyle(
    margin: Insets.zero,
    fontSize: Length.rem(.875),
    weight: 600,
    shrink: 0,
  );

  List<ChartMark> _marks() => <ChartMark>[
    for (final Problem problem in <Problem>[
      ...model.problems,
      ...model.earlier,
    ])
      if (problem.incident case final incident?)
        ChartMark(
          id: problem.id,
          at: incident.startedAt,
          label: problem.title,
          tone: problem.endedAt == null ? problem.tone : WorkTone.neutral,
        ),
  ];

  @override
  Widget build(
    BuildContext context,
  ) => Follow<(String, bool, bool, double, bool)>(
    of: <Watchable>[
      model.live,
      model.server.catalog,
      model.console.preferences,
      model.console.frame,
    ],
    pick: () => (
      model.chartId,
      model.console.preferences.advanced,
      model.snapshot != null,
      model.console.frame.fit == FrameFit.phone ? _low : _tall,
      model.server.catalog.absent,
    ),
    builder: (BuildContext context, (String, bool, bool, double, bool) now) {
      final (String id, bool advanced, bool known, double height, _) = now;
      final MetricRow row = metricRow(id);
      final String title = row.name(null, modded: false);
      final Widget heading = StyledBox.text(
        title,
        tag: BoxTag.h2,
        styles: const <BoxStyle>[_title],
      );
      return StyledBox(
        styles: const <BoxStyle>[_part],
        children: <Widget>[
          if (known)
            _chart(title, heading, row, advanced: advanced, height: height)
          else ...<Widget>[
            heading,
            StyledBox(
              styles: <BoxStyle>[
                BoxStyle(height: Length.px(height + _over - 20)),
              ],
            ),
          ],
        ],
      );
    },
  );

  Widget _chart(
    String title,
    Widget heading,
    MetricRow row, {
    required bool advanced,
    required double height,
  }) {
    final List<String> details = advanced ? row.details : const <String>[];
    return SeriesFollow(
      server: model.server,
      id: row.id,
      companions: details,
      offers: model.offers,
      builder: (BuildContext context, SeriesView series, ChartRange range) =>
          Follow<(AlertThresholds, String, String?)>(
            of: <Watchable>[model.console.alerts, model],
            pick: () => (
              model.console.alerts.limits,
              _marks().map((ChartMark mark) => mark.hashCode).join(' '),
              model.picked?.id,
            ),
            builder:
                (BuildContext context, (AlertThresholds, String, String?) now) {
                  final SamplerSample? sample = model.snapshot?.sampler(row.id);
                  return TimeChart(
                    id: 'now-chart',
                    label: title,
                    series: series,
                    range: range,
                    names: <String, String>{
                      row.id: title,
                      for (final String id in details)
                        id: percentileOf(id) ?? nameOfId(id),
                    },
                    dashed: details.toSet(),
                    unit: chartUnitOf(sample, <double>[
                      for (final SeriesLine line in series.lines)
                        ...line.values,
                    ]),
                    limit: limitOf(row.id, now.$1),
                    height: height,
                    marks: _marks(),
                    picked: now.$3,
                    onMark: model.pick,
                    // The first of several names is the same one.
                    lead: series.lines.length > 1
                        ? StyledBox(
                            styles: const <BoxStyle>[BoxStyle.spokenOnly],
                            children: <Widget>[heading],
                          )
                        : heading,
                    showsNewest: false,
                    tools: RangeTool(model.server, offers: model.offers),
                    retry: model.server.series?.retry,
                  );
                },
          ),
    );
  }
}
