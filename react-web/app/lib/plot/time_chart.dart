import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/error_text.dart';
import '../localization/reactor_text.dart';
import '../localization/reading_side.dart';
import '../localization/text/shared_text.dart';
import '../model/ages.dart';
import '../model/range_history.dart';
import '../model/reading.dart';
import '../model/series_view.dart';
import '../service/react_exceptions.dart';
import '../ui/range_choice.dart';
import 'chart_view.dart';
import 'palette.dart';
import 'plot.dart';
import 'share_bar.dart';

/// Something that happened at a time, as a thin line in the chart.
final class ChartMark {
  const ChartMark({
    required this.id,
    required this.at,
    required this.label,
    this.tone = WorkTone.neutral,
  });

  final String id;
  final DateTime at;
  final String label;
  final WorkTone tone;

  @override
  bool operator ==(Object other) =>
      other is ChartMark &&
      other.id == id &&
      other.at == at &&
      other.label == label &&
      other.tone == tone;

  @override
  int get hashCode => Object.hash(id, at, label, tone);
}

/// Values over time. Its height never changes, whatever there is to show.
///
/// The line above it has the newest value of each line, or while a pointer or
/// the keys read the chart the values at that time.
class TimeChart extends StatefulWidget {
  const TimeChart({
    required this.id,
    required this.label,
    required this.series,
    required this.range,
    required this.names,
    this.unit = ChartUnit.none,
    this.height = 220,
    this.limit,
    this.dashed = const <String>{},
    this.marks = const <ChartMark>[],
    this.picked,
    this.onMark,
    this.lead,
    this.tools,
    this.retry,
    this.showsNewest = true,
    super.key,
  });

  final String id;

  /// What it shows, such as "Tick time".
  final String label;
  final SeriesView series;
  final ChartRange range;

  /// The name of each sampler that can have a line. The place in here gives
  /// a line its colour, so it stays when another one has no values.
  final Map<String, String> names;
  final ChartUnit unit;
  final double height;

  /// In stored units, like the values.
  final double? limit;

  /// The samplers whose lines are broken.
  final Set<String> dashed;
  final List<ChartMark> marks;

  /// The mark that is picked.
  final String? picked;
  final ValueChanged<String>? onMark;

  /// What stands before the values and at the end of the line above.
  final Widget? lead;
  final Widget? tools;

  /// Asks again after an error.
  final VoidCallback? retry;

  /// Whether a single line has its newest value above it. A place that shows
  /// it elsewhere leaves it out.
  final bool showsNewest;

  @override
  State<TimeChart> createState() => _TimeChartState();
}

class _TimeChartState extends State<TimeChart> {
  /// What shows, in muted ink while the values of another range are on their
  /// way.
  late ChartView _view;
  late bool _old;
  ChartInks? _inks;
  WorkColors? _colors;

  /// Where the reader is. A time and not a place, because the values move.
  DateTime? _reading;

  /// What a screen reader heard when it came here. It does not change with
  /// every new value.
  String? _said;

  List<PlotShape>? _shapes;
  double? _drawnFor;

  @override
  void initState() {
    _view = ChartView.of(widget.series, unit: widget.unit, limit: widget.limit);
    _old = false;
  }

  @override
  void didUpdateWidget(TimeChart oldWidget) {
    final bool other = oldWidget.label != widget.label;
    if (other || oldWidget.range != widget.range) _reading = null;
    final bool waits = widget.series.isEmpty && widget.series.loading;
    if (waits && !other && !_view.series.isEmpty) {
      _old = true;
    } else if (other ||
        _old ||
        !identical(oldWidget.series, widget.series) ||
        oldWidget.unit != widget.unit ||
        oldWidget.limit != widget.limit) {
      _old = false;
      _view = ChartView.of(
        widget.series,
        unit: widget.unit,
        limit: widget.limit,
        before: other || oldWidget.range != widget.range ? null : _view,
      );
    }
    _inks = null;
    _shapes = null;
  }

  List<SeriesLine> get _lines => <SeriesLine>[
    for (final SeriesLine line in _view.series.lines)
      if (line.bound == SeriesBound.average) line,
  ];

  int _colorOf(SeriesLine line) => widget.names.keys.toList().indexOf(line.id);

  ChartInks _inksOf(WorkColors c, SeriesPalette palette) => _inks ??= ChartInks(
    text: c.muted,
    grid: c.divider,
    ground: c.editor,
    limit: c.warning,
    read: c.muted,
    lines: <Color>[
      for (final SeriesLine line in _lines)
        _old ? c.border : palette.at(_colorOf(line)),
    ],
  );

  int? get _sample => switch (_reading) {
    final DateTime time => _view.sampleOf(time),
    null => null,
  };

  void _read(int? sample) {
    final DateTime? next = sample == null ? null : _view.series.times[sample];
    if (next == _reading) return;
    setState(() => _reading = next);
  }

  bool _onKey(KeyPress press) {
    final int last = _view.series.times.length - 1;
    if (last < 0 || press.alt || press.control || press.meta) return false;
    final int from = _sample ?? last;
    final int? to = switch (press.key) {
      BoxKey.arrowLeft => _sample == null ? last : from - 1,
      BoxKey.arrowRight => _sample == null ? last : from + 1,
      BoxKey.pageUp => from - 10,
      BoxKey.pageDown => from + 10,
      BoxKey.home => 0,
      BoxKey.end => last,
      _ => null,
    };
    if (to != null) {
      _read(to.clamp(0, last));
      return true;
    }
    if (press.key != BoxKey.escape || _reading == null) return false;
    _read(null);
    return true;
  }

  String _summary() {
    final List<SeriesLine> lines = _lines;
    if (lines.isEmpty) return reactorText(SharedText.chartNoValues);
    double lowest = double.infinity;
    double highest = double.negativeInfinity;
    for (final double value in lines.first.values) {
      if (value < lowest) lowest = value;
      if (value > highest) highest = value;
    }
    final String said = reactorText(SharedText.chartSpoken, <String, Object?>{
      'metric': widget.label,
      'range': rangeText(widget.range),
      'now': _view.write(lines.first.values.last),
      'lowest': _view.write(lowest),
      'highest': _view.write(highest),
    });
    return '$said ${reactorText(SharedText.chartKeys)}';
  }

  String _spoken(int sample) => <String>[
    stampText(_view.series.times[sample]),
    for (final SeriesLine line in _lines)
      if (_lines.length == 1)
        _view.write(line.values[sample])
      else
        '${widget.names[line.id] ?? line.id} '
            '${_view.write(line.values[sample])}',
  ].join(', ');

  List<PlotShape> _draw(double width) {
    if (_shapes == null || _drawnFor != width) {
      _drawnFor = width;
      final List<SeriesLine> lines = _lines;
      _shapes = _view.draw(
        width,
        widget.height,
        _inks!,
        dashed: <int>{
          for (final (int place, SeriesLine line) in lines.indexed)
            if (widget.dashed.contains(line.id)) place,
        },
        limitText: switch (_view.limit) {
          final double _ => inDrawing(
            reactorText(SharedText.chartLimit, <String, Object?>{
              'value': _limitText(),
            }),
          ),
          null => null,
        },
      );
    }
    final int? sample = _old ? null : _sample;
    if (sample == null) return _shapes!;
    return <PlotShape>[
      ..._shapes!,
      ..._view.drawReading(sample, width, widget.height, _inks!),
    ];
  }

  String _limitText() {
    final double shown = _view.limit!;
    return widget.unit.write(shown, shown == shown.roundToDouble() ? 0 : 1);
  }

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    if (!identical(c, _colors)) {
      _colors = c;
      _inks = null;
      _shapes = null;
    }
    final ChartInks inks = _inksOf(c, SeriesPalette.of(context));
    final int? sample = _old ? null : _sample;
    final Widget? note = _note();
    // What went wrong takes more room than a low chart has.
    final bool alone = note is WorkEmpty && note.failed && widget.height < 160;
    return StyledBox(
      styles: const <BoxStyle>[_Look.chart],
      children: <Widget>[
        _Readout(
          view: _view,
          lines: _lines,
          names: widget.names,
          colorOf: _colorOf,
          sample: sample,
          values:
              !_old &&
              (widget.showsNewest || sample != null || _lines.length > 1),
          lead: widget.lead,
          tools: widget.tools,
        ),
        StyledBox(
          styles: <BoxStyle>[
            _Look.area,
            if (alone)
              BoxStyle(minHeight: Length.px(widget.height))
            else
              BoxStyle(height: Length.px(widget.height)),
          ],
          children: <Widget>[
            if (!alone) _slider(context, inks, sample),
            if (widget.marks.isNotEmpty && !_old) _marks(c),
            if (note != null)
              StyledBox(
                styles: <BoxStyle>[if (!alone) _Look.note],
                children: <Widget>[note],
              ),
          ],
        ),
      ],
    );
  }

  Widget _slider(BuildContext context, ChartInks inks, int? sample) {
    final int last = _view.series.times.length - 1;
    return StyledBox(
      id: widget.id,
      tabIndex: 0,
      onKey: _onKey,
      onFocus: (bool inside) =>
          setState(() => _said = inside ? _summary() : null),
      semantics: BoxSemantics(
        role: BoxRole.slider,
        label: widget.label,
        range: BoxRange(
          (sample ?? last).clamp(0, last < 0 ? 0 : last).toDouble(),
          max: last < 0 ? 0 : last.toDouble(),
          text: sample == null ? _said ?? _summary() : _spoken(sample),
        ),
      ),
      styles: const <BoxStyle>[_Look.slider],
      children: <Widget>[
        PlotBox(
          Plot(
            id: '${widget.id}-plot',
            height: widget.height,
            version: (_view, inks, sample, _old, widget.dashed),
            draw: _draw,
            onPoint: _old
                ? null
                : (double x, double width) => _read(_view.sampleAt(x, width)),
            onLeave: () => _read(null),
          ),
        ),
      ],
    );
  }

  /// What is said in place of lines.
  Widget? _note() {
    final SeriesView series = widget.series;
    if (!series.isEmpty) return null;
    if (series.error case final Object error when !series.loading) {
      return WorkEmpty.failed(
        title: localizedReactorError(error),
        reason: serverWords(error),
        actions: <Widget>[
          if (widget.retry != null && _helps(error))
            Button.outline(
              label: reactorText(SharedText.frameTryAgain),
              onPressed: widget.retry,
            ),
        ],
      );
    }
    if (series.loading) {
      return WorkLoading(
        reactorText(SharedText.chartLoading, <String, Object?>{
          'range': rangeText(widget.range),
        }),
      );
    }
    return WorkEmpty(title: reactorText(SharedText.chartNoValues));
  }

  static bool _helps(Object error) => switch (reactErrorKind(error)) {
    ReactErrorKind.revoked || ReactErrorKind.authentication => false,
    _ => true,
  };

  Widget _marks(WorkColors c) => StyledBox(
    styles: const <BoxStyle>[_Look.marks],
    moving: BoxStyle(left: Length.px(_view.left)),
    children: <Widget>[
      for (final ChartMark mark in widget.marks)
        if (_view.placeOf(mark.at) case final double place)
          StyledBox(
            key: ValueKey<String>(mark.id),
            tag: BoxTag.button,
            groups: const <String>['mark'],
            // The list beside the chart has the same marks for the keyboard.
            tabIndex: -1,
            title: mark.label,
            onTap: widget.onMark == null ? null : () => widget.onMark!(mark.id),
            semantics: BoxSemantics(
              label: mark.label,
              pressed: widget.picked == mark.id,
            ),
            styles: const <BoxStyle>[_Look.mark],
            moving: BoxStyle(left: Length.percent(place * 100)),
            children: <Widget>[
              StyledBox(
                styles: <BoxStyle>[
                  widget.picked == mark.id ? _Look.markPicked : _Look.markLine,
                  BoxStyle(background: c.inkOf(mark.tone)),
                ],
              ),
            ],
          ),
    ],
  );
}

abstract final class _Look {
  static const String _container = 'time-chart';

  /// The values do not fit beside the title and the tools there.
  static BoxWhen _under({required bool several}) => BoxWhen.boxAtMost(
    several ? const Length.px(840) : const Length.px(460),
    container: _container,
  );

  static const BoxStyle chart = BoxStyle(
    container: _container,
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(4),
    minWidth: Length.zero,
  );
  static const BoxStyle area = BoxStyle(
    position: BoxPosition.relative,
    shrink: 0,
  );
  static const BoxStyle slider = BoxStyle(
    corners: BoxCorners.all(Length.px(4)),
    // The page scrolls under a finger that goes up or down.
    touchPanning: TouchPanning.vertical,
  );
  static const BoxStyle note = BoxStyle(
    position: BoxPosition.absolute,
    top: Length.zero,
    left: Length.zero,
    right: Length.zero,
    bottom: Length.px(ChartRoom.under),
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    justify: BoxAlign.center,
  );
  static const BoxStyle marks = BoxStyle(
    position: BoxPosition.absolute,
    top: Length.px(ChartRoom.top),
    right: Length.px(ChartRoom.end),
    bottom: Length.px(ChartRoom.under),
    catchesPointer: false,
  );
  static const BoxStyle mark = BoxStyle(
    position: BoxPosition.absolute,
    top: Length.zero,
    bottom: Length.zero,
    width: Length.px(16),
    margin: Insets.only(left: Length.px(-8)),
    display: BoxDisplay.flex,
    justify: BoxAlign.center,
    cursor: BoxCursor.pointer,
    catchesPointer: true,
  );
  static const BoxStyle markLine = BoxStyle(
    width: Length.px(1),
    opacity: .75,
    on: <BoxOn>[
      BoxOn(BoxWhen.around('mark', BoxState.hovered), BoxStyle(opacity: 1)),
    ],
  );
  static const BoxStyle markPicked = BoxStyle(width: Length.px(3));

  static const BoxStyle readout = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(12),
    minHeight: Length.px(28),
    minWidth: Length.zero,
  );
  static const BoxStyle values = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    grow: 1,
    shrink: 1,
    minWidth: Length.zero,
    columnGap: Length.px(14),
    overflowX: BoxOverflow.auto,
    scrollbars: false,
  );

  static const BoxStyle tools = BoxStyle(
    display: BoxDisplay.flex,
    justify: BoxAlign.end,
    minWidth: Length.zero,
  );

  static BoxStyle _wraps({required bool several}) => BoxStyle(
    on: <BoxOn>[
      BoxOn(
        _under(several: several),
        const BoxStyle(wrap: true, rowGap: Length.zero),
      ),
    ],
  );
  static BoxStyle _grows({required bool several}) => BoxStyle(
    on: <BoxOn>[
      BoxOn(
        _under(several: several),
        const BoxStyle(grow: 1, basis: Length.zero),
      ),
    ],
  );

  /// A line of their own under the title, in columns so that a longer figure
  /// never adds another line.
  static BoxStyle _below({required bool several}) => BoxStyle(
    on: <BoxOn>[
      BoxOn(
        _under(several: several),
        const BoxStyle(
          display: BoxDisplay.grid,
          columns: <Track>[FittingTrack(Length.px(150))],
          order: 1,
          basis: Length.full,
          shrink: 0,
          rowGap: Length.px(4),
          padding: Insets.symmetric(vertical: Length.px(4)),
        ),
      ),
    ],
  );

  /// Of the line, its values and its tools, with one line in the chart and
  /// with several.
  static final (BoxStyle, BoxStyle, BoxStyle) one = (
    _wraps(several: false),
    _below(several: false),
    _grows(several: false),
  );
  static final (BoxStyle, BoxStyle, BoxStyle) more = (
    _wraps(several: true),
    _below(several: true),
    _grows(several: true),
  );
  static const BoxStyle entry = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    columnGap: Length.px(6),
    shrink: 0,
    whiteSpace: WhiteSpace.nowrap,
  );
  static const BoxStyle value = BoxStyle(tabularFigures: true, weight: 600);
  static const BoxStyle time = BoxStyle(
    tabularFigures: true,
    shrink: 0,
    whiteSpace: WhiteSpace.nowrap,
  );
}

/// The line above the chart.
class _Readout extends StatelessWidget {
  const _Readout({
    required this.view,
    required this.lines,
    required this.names,
    required this.colorOf,
    required this.sample,
    required this.values,
    required this.lead,
    required this.tools,
  });

  final ChartView view;
  final List<SeriesLine> lines;
  final Map<String, String> names;
  final int Function(SeriesLine line) colorOf;
  final int? sample;
  final bool values;
  final Widget? lead;
  final Widget? tools;

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    // One value fits beside short tools.
    final (BoxStyle, BoxStyle, BoxStyle)? folds = lines.length > 1
        ? _Look.more
        : lead != null && tools != null
        ? _Look.one
        : null;
    return StyledBox(
      styles: <BoxStyle>[_Look.readout, ?folds?.$1],
      children: <Widget>[
        ?lead,
        StyledBox(
          styles: <BoxStyle>[_Look.values, ?folds?.$2],
          // The chart itself says its values.
          semantics: BoxSemantics.decoration,
          children: <Widget>[
            if (values)
              for (final SeriesLine line in lines) _entry(context, c, line),
          ],
        ),
        if (sample case final int sample)
          StyledBox.text(
            stampText(view.series.times[sample]),
            reading: BoxReading.ofText,
            semantics: BoxSemantics.decoration,
            styles: <BoxStyle>[
              _Look.time,
              BoxStyle(color: c.muted),
            ],
          ),
        if (tools case final Widget tools)
          StyledBox(
            styles: <BoxStyle>[_Look.tools, ?folds?.$3],
            children: <Widget>[tools],
          ),
      ],
    );
  }

  Widget _entry(BuildContext context, WorkColors c, SeriesLine line) =>
      StyledBox(
        key: ValueKey<String>(line.id),
        styles: const <BoxStyle>[_Look.entry],
        children: <Widget>[
          if (lines.length > 1) ...<Widget>[
            SeriesSwatch(colorOf(line)),
            StyledBox.text(
              names[line.id] ?? line.id,
              styles: <BoxStyle>[BoxStyle(color: c.muted)],
            ),
          ],
          StyledBox.text(
            view.write(line.values[sample ?? line.values.length - 1]),
            reading: BoxReading.ofText,
            styles: const <BoxStyle>[_Look.value],
          ),
        ],
      );
}
