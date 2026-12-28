import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../frame/frame_state.dart';
import '../../frame/go_to.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/environment_info.dart';
import '../../model/limits.dart';
import '../../model/metric_catalog.dart';
import '../../model/reading.dart';
import '../../model/sampler_sample.dart';
import '../../model/size_text.dart';
import '../../plot/small_lines.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'metric_chart.dart' show dayText;
import 'metric_rows.dart';
import 'metrics_model.dart';

/// Every metric of the group with its value and its last minutes. A press
/// shows it in the chart.
class MetricTable extends StatelessWidget {
  const MetricTable(this.model, {this.waits = false, super.key});

  final MetricsModel model;

  /// Whether not all rows are known yet.
  final bool waits;

  static const String tableId = 'metrics';

  /// Under this width a share shows as a meter and not as a line.
  static const double _meterBelow = 900;

  @override
  Widget build(BuildContext context) => Measured<bool>(
    id: 'metric-table',
    styles: const <BoxStyle>[
      BoxStyle(
        display: BoxDisplay.flex,
        direction: FlexDirection.column,
        shrink: 0,
      ),
    ],
    pick: (double? width) => width != null && width < _meterBelow,
    builder: (BuildContext context, bool small) => Follow<bool>(
      of: <Watchable>[model.console.frame],
      pick: () => model.console.frame.fit == FrameFit.phone,
      builder: (BuildContext context, bool phone) => Follow<Object?>(
        of: <Watchable>[model],
        // The model tells only when rows change.
        pick: () => (
          model.headings,
          model.picked?.id,
          model.systemOpen,
          model.advanced,
        ),
        builder: (BuildContext context, Object? _) => _table(phone, small),
      ),
    ),
  );

  Widget _table(bool phone, bool small) {
    final bool named = model.searching || model.group == MetricGroup.all;
    final bool modded = model.server.identity.modded;
    return WorkTable<MetricLine>.grouped(
      id: tableId,
      label: reactorText(SharedText.metricsTitle),
      columns: phone ? _phoneColumns() : _columns(small),
      waits: waits,
      groups: <TableGroup<MetricLine>>[
        if (!waits)
          for (final MetricHeading heading in model.headings)
            TableGroup<MetricLine>(
              id: heading.id,
              label: switch (heading.title) {
                final String title when named =>
                  '${heading.group.title(modded: modded)}: $title',
                null when named => heading.group.title(modded: modded),
                final String? title => title,
              },
              rows: heading.lines,
              open: !heading.folds || model.searching || model.systemOpen,
              onToggle: heading.folds && !model.searching
                  ? model.openSystem
                  : null,
              count: heading.folds ? heading.lines.length : null,
            ),
      ],
      keyOf: (MetricLine line) => line.id,
      active: model.picked?.id,
      onOpen: (MetricLine line) => model.pick(line.id),
      follows: (MetricLine _) => <Watchable>[
        model.live,
        model.console.alerts,
        ?model.host,
      ],
      arrangedBy: (model.group, model.query, model.advanced),
      tools: (MetricLine line) => <RowTool>[
        if (line.onMap && model.onMap(line.id))
          RowTool(
            reactorText(WatchText.nowShowOnMap),
            icon: ArcaneIcon.map,
            onPressed: () => openPlace(
              model.console,
              MapPlace(model.server.serverId, map: line.id),
            ),
          ),
      ],
    );
  }

  List<TableColumn<MetricLine>> _columns(bool small) {
    final bool advanced = model.advanced;
    final String span = reactorText(
      WatchText.metricsLastMinutes,
      <String, Object?>{'count': kLiveMinutes},
    );
    return <TableColumn<MetricLine>>[
      TableColumn<MetricLine>(
        'name',
        reactorText(WatchText.metricsMetric),
        text: (MetricLine line) => line.name,
        width: 150,
        share: 1,
      ),
      if (advanced) _idColumn(),
      TableColumn<MetricLine>(
        'now',
        reactorText(WatchText.metricsNow),
        text: _nowText,
        look: (MetricLine line) => (_toneOf(line), model.answers),
        cell: (MetricLine line) => _Now(model, line),
        priority: 1,
        // "854 of 931 GB"
        width: 140,
        end: true,
      ),
      TableColumn<MetricLine>(
        'line',
        span,
        text: _reach,
        look: _drawn,
        cell: (MetricLine line) => _Drawing(model, line, meters: small),
        spoken: false,
        priority: 2,
        width: small ? 108 : 176,
        end: true,
      ),
      if (advanced)
        TableColumn<MetricLine>(
          'values',
          reactorText(WatchText.metricsValues),
          text: (MetricLine line) => switch (model.sampleOf(line.id)) {
            final SamplerSample sample => '${sample.history.length}',
            null => '',
          },
          spoken: false,
          priority: 5,
          width: 64,
          end: true,
        ),
    ];
  }

  /// The line stands beside the value there, so that a row stays one line.
  List<TableColumn<MetricLine>> _phoneColumns() => <TableColumn<MetricLine>>[
    TableColumn<MetricLine>(
      'name',
      reactorText(WatchText.metricsMetric),
      text: (MetricLine line) => line.name,
    ),
    TableColumn<MetricLine>(
      'now',
      reactorText(WatchText.metricsNow),
      text: _nowText,
      look: (MetricLine line) => (_toneOf(line), model.answers, _drawn(line)),
      cell: (MetricLine line) => StyledBox(
        tag: BoxTag.span,
        styles: const <BoxStyle>[
          BoxStyle(
            display: BoxDisplay.flex,
            align: BoxAlign.center,
            justify: BoxAlign.end,
            columnGap: Length.px(10),
          ),
        ],
        children: <Widget>[
          _Drawing(model, line, meters: true),
          StyledBox(
            tag: BoxTag.span,
            styles: const <BoxStyle>[
              BoxStyle(
                display: BoxDisplay.flex,
                justify: BoxAlign.end,
                minWidth: Length.px(64),
              ),
            ],
            children: <Widget>[_Now(model, line)],
          ),
        ],
      ),
      priority: 1,
      end: true,
    ),
    if (model.advanced) _idColumn(),
  ];

  TableColumn<MetricLine> _idColumn() => TableColumn<MetricLine>(
    'id',
    reactorText(WatchText.metricsId),
    text: (MetricLine line) => model.host?.mount(line.id)?.name ?? line.id,
    cell: (MetricLine line) => _Id(model.host?.mount(line.id)?.name ?? line.id),
    spoken: false,
    priority: 4,
    width: 240,
  );

  String _nowText(MetricLine line) => valueTextOf(model, line);

  WorkTone _toneOf(MetricLine line) => toneOfLine(model, line);

  /// Changes with what the small line or the meter shows.
  Object? _drawn(MetricLine line) => switch (model.sampleOf(line.id)) {
    final SamplerSample sample => (
      Object.hashAll(sample.history),
      shareOf(model, line),
    ),
    null => null,
  };

  /// How far the small line reaches: "Lowest 8.1, Highest 8.4".
  String _reach(MetricLine line) {
    final SamplerSample? sample = model.sampleOf(line.id);
    // A disk hardly changes in minutes, and its row counts in bytes.
    if (sample == null || model.host?.mount(line.id) != null) return '';
    return <String>[
      '${reactorText(WatchText.metricsLowest)} '
          '${readingAt(sample, sample.min).text}',
      '${reactorText(WatchText.metricsHighest)} '
          '${readingAt(sample, sample.max).text}',
    ].join(', ');
  }
}

/// "119 ms", "212 of 480 GB", "Last value 2026-12-20" or "--".
String valueTextOf(MetricsModel model, MetricLine line) {
  if (model.host?.mount(line.id) case final EnvironmentMount mount) {
    return sizeOfTotal(mount.usedBytes.toDouble(), mount.totalBytes.toDouble());
  }
  final Reading reading = readingOf(model.sampleOf(line.id));
  if (reading.value != Reading.none.value) return reading.text;
  return switch (line.lastAt) {
    final DateTime last => reactorText(
      WatchText.metricsLastValue,
      <String, Object?>{'date': dayText(last)},
    ),
    null => Reading.none.value,
  };
}

/// How full a disk is counts, unless it is one that the system keeps full.
WorkTone toneOfLine(MetricsModel model, MetricLine line) {
  if (!model.answers) return WorkTone.neutral;
  if (model.host?.mount(line.id) case final EnvironmentMount mount) {
    return mount.isSystem
        ? WorkTone.neutral
        : toneOf(
            kDiskUse,
            mount.usedFraction * 100,
            model.console.alerts.limits,
          );
  }
  final SamplerSample? sample = model.sampleOf(line.id);
  return sample == null
      ? WorkTone.neutral
      : toneOf(line.id, sample.value, model.console.alerts.limits);
}

/// How much of a whole the value is, 0 to 1. Null for one without a whole.
double? shareOf(MetricsModel model, MetricLine line) {
  if (model.host?.mount(line.id) case final EnvironmentMount mount) {
    return mount.usedFraction;
  }
  return switch (model.snapshot) {
    final now? => meterShare(metricRow(line.id), now),
    null => null,
  };
}

/// "Not reported by this server: source unavailable".
String? reasonOf(MetricLine line) => !line.missing
    ? null
    : <String>[
        reactorText(SharedText.commonNotReported),
        if (line.reason.isNotEmpty) line.reason.replaceAll('-', ' '),
      ].join(': ');

class _Now extends StatelessWidget {
  const _Now(this.model, this.line);

  final MetricsModel model;
  final MetricLine line;

  @override
  Widget build(BuildContext context) {
    final String text = valueTextOf(model, line);
    final WorkColors c = WorkColors.of(context);
    final bool old = !model.answers || line.missing && line.lastAt != null;
    if (old || model.host?.mount(line.id) != null) {
      final WorkTone tone = toneOfLine(model, line);
      return StyledBox.text(
        text,
        reading: sideFor(context, text),
        title: reasonOf(line),
        styles: <BoxStyle>[
          oneLine,
          if (old)
            BoxStyle(color: c.muted)
          else if (tone != WorkTone.neutral)
            BoxStyle(color: c.inkOf(tone)),
        ],
      );
    }
    return ValueText(
      readingOf(model.sampleOf(line.id)),
      tone: toneOfLine(model, line),
      note: reasonOf(line),
    );
  }
}

/// The last minutes as a line, or how much of a whole it is as a meter.
class _Drawing extends StatelessWidget {
  const _Drawing(this.model, this.line, {required this.meters});

  final MetricsModel model;
  final MetricLine line;
  final bool meters;

  @override
  Widget build(BuildContext context) {
    final SamplerSample? sample = model.sampleOf(line.id);
    if (sample == null) return nothing;
    final WorkTone tone = toneOfLine(model, line);
    final EnvironmentMount? mount = model.host?.mount(line.id);
    if (meters || mount != null) {
      if (shareOf(model, line) case final double share) {
        final bool plain = tone == WorkTone.neutral;
        return WorkMeter(
          share,
          tone: plain && mount?.isSystem != true ? WorkTone.accent : tone,
        );
      }
    }
    return ValueLine(
      sample.history,
      id: '${MetricTable.tableId}-line-${line.id}',
      width: meters ? 64 : 160,
      tone: tone,
    );
  }
}

class _Id extends StatelessWidget {
  const _Id(this.id);

  final String id;

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox.text(
      id,
      reading: BoxReading.ofText,
      styles: <BoxStyle>[
        oneLine,
        monoOf(c),
        BoxStyle(color: c.muted),
      ],
    );
  }
}

final Expando<BoxStyle> _monos = Expando<BoxStyle>();

/// Ids stand in the type of the console.
BoxStyle monoOf(WorkColors c) => _monos[c] ??= BoxStyle(
  fonts: <String>[c.theme.typefaces.mono, 'ui-monospace', 'monospace'],
  fontSize: const Length.px(12),
);
