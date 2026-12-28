import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/metric_catalog.dart';
import '../../model/reading.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'host_facts.dart';
import 'metric_chart.dart';
import 'metric_rows.dart';
import 'metric_table.dart';
import 'metrics_model.dart';
import 'range_tool.dart';

/// Every value of a server, and the history of one.
class MetricsView extends PlaceView<MetricsModel> {
  const MetricsView();

  @override
  MetricsModel create(ReactConsole console, ServerSession? server) =>
      MetricsModel(console, server!);

  @override
  HeaderView header(BuildContext context, MetricsModel model) {
    final bool wide = model.console.frame.fit == FrameFit.wide;
    final bool modded = model.server.identity.modded;
    return HeaderView(
      title: reactorText(SharedText.metricsTitle),
      lead: <Widget>[
        if (model.picked case final MetricLine line) ..._lead(model, line),
      ],
      tabs: <HeaderTab>[
        if (wide)
          for (final MetricGroup group in model.groups)
            HeaderTab(group.name, group.title(modded: modded)),
      ],
      tab: model.group.name,
      onTab: (String id) => model.select(MetricGroup.values.byName(id)),
      controls: <Widget>[
        if (!wide)
          ArcaneSelect(
            id: 'metric-group',
            ariaLabel: reactorText(WatchText.metricsGroup),
            value: model.group.name,
            options: <ArcaneSelectOption>[
              for (final MetricGroup group in model.groups)
                ArcaneSelectOption(
                  value: group.name,
                  label: group.title(modded: modded),
                ),
            ],
            onChanged: (String id) =>
                model.select(MetricGroup.values.byName(id)),
          ),
        if (wide)
          RangeTool(model.server, offers: model.offers)
        else
          StyledBox(
            styles: const <BoxStyle>[_rest],
            children: <Widget>[RangeTool(model.server, offers: model.offers)],
          ),
      ],
      readAt: model.console.live.server(model.server.serverId)?.lastSeen,
      foldsBelow: _foldsBelow,
    );
  }

  /// Where the name, eight tabs and the ranges are too much for one bar.
  static const double _foldsBelow = 1000;

  /// What the bar has left. The ranges become a select in it rather than a
  /// second line.
  static const BoxStyle _rest = BoxStyle(
    display: BoxDisplay.flex,
    grow: 1,
    basis: Length.zero,
    minWidth: Length.px(96),
  );

  List<Widget> _lead(MetricsModel model, MetricLine line) => <Widget>[
    LeadText(line.name),
    Follow<(String, WorkTone, bool)>(
      key: ValueKey<String>(line.id),
      of: <Watchable>[model.live, model.console.alerts, ?model.host],
      pick: () =>
          (valueTextOf(model, line), toneOfLine(model, line), model.answers),
      builder: (BuildContext context, (String, WorkTone, bool) now) {
        final WorkColors c = WorkColors.of(context);
        return StyledBox.text(
          now.$1,
          reading: sideFor(context, now.$1),
          title: reasonOf(line),
          semantics: BoxSemantics(
            label: now.$1 == Reading.none.value
                ? reactorText(SharedText.valueNone)
                : null,
          ),
          styles: <BoxStyle>[
            _value,
            BoxStyle(
              color: !now.$3 || now.$1 == Reading.none.value
                  ? c.muted
                  : now.$2 == WorkTone.neutral
                  ? c.ink
                  : c.inkOf(now.$2),
            ),
          ],
        );
      },
    ),
    if (model.advanced && !line.id.contains(':'))
      Builder(
        builder: (BuildContext context) {
          final WorkColors c = WorkColors.of(context);
          return StyledBox.text(
            line.id,
            reading: BoxReading.ofText,
            title: line.id,
            styles: <BoxStyle>[
              oneLine,
              monoOf(c),
              _id,
              BoxStyle(color: c.muted),
            ],
          );
        },
      ),
  ];

  /// The table has it as well, and the name needs the room more.
  static const BoxStyle _id = BoxStyle(
    on: <BoxOn>[
      BoxOn(BoxWhen.atMost(1500), BoxStyle(display: BoxDisplay.none)),
    ],
  );
  static const BoxStyle _value = BoxStyle(
    weight: 600,
    fontSize: Length.rem(.9375),
    tabularFigures: true,
    whiteSpace: WhiteSpace.nowrap,
    shrink: 0,
  );

  @override
  Widget body(BuildContext context, MetricsModel model) => _Body(model);
}

/// The chart over the table, with a line between them that a person moves.
class _Body extends StatefulWidget {
  const _Body(this.model);

  final MetricsModel model;

  @override
  State<_Body> createState() => _BodyState();
}

enum _Room {
  /// A chart that a person can resize, with the table under it.
  split,

  /// A chart of a fixed height over the table.
  fixed,

  /// Not enough height for two parts, so that all of it scrolls.
  low,
}

class _BodyState extends State<_Body> {
  static const String _split = 'metrics';
  static const double _chart = 280;
  static const double _least = 160;
  static const double _phoneChart = 200;

  /// Lower than this, the table has room for three rows at most.
  static const double _lowBelow = 760;

  VoidCallback? _stop;
  PageWindow? _window;
  _Room _room = _Room.split;

  @override
  void dispose() => _stop?.call();

  _Room _roomNow() {
    final PageWindow window = _window!;
    if (window.height > 0 && window.height < _lowBelow) return _Room.low;
    return window.width > 0 && window.width <= FrameFit.phoneBelow
        ? _Room.fixed
        : _Room.split;
  }

  void _measure() {
    if (!mounted) return;
    final _Room next = _roomNow();
    if (next != _room) setState(() => _room = next);
  }

  @override
  Widget build(BuildContext context) {
    final MetricsModel model = widget.model;
    if (_window == null) {
      _window = PageWindow.of(context);
      _room = _roomNow();
      _stop = _window!.onResize(_measure);
    }
    return Follow<(bool, bool)>(
      of: <Watchable>[model, model.live, model.server.catalog],
      pick: () => (
        model.snapshot == null,
        model.picked == null && model.headings.isEmpty && !model.searching,
      ),
      builder: (BuildContext context, (bool, bool) now) {
        if (now.$1) {
          return WorkLoading(reactorText(SharedText.stateFirstValues));
        }
        if (now.$2) {
          return WorkEmpty(title: reactorText(WatchText.metricsNonePublished));
        }
        return switch (_room) {
          _Room.split => _resized(model),
          _Room.fixed => StyledBox(
            styles: const <BoxStyle>[_column],
            children: <Widget>[
              MetricChart(model, height: _phoneChart),
              const WorkDivider(rows: true),
              _Rows(model),
            ],
          ),
          _Room.low => _Rows(
            model,
            over: MetricChart(model, height: _phoneChart),
          ),
        };
      },
    );
  }

  Widget _resized(MetricsModel model) {
    const double least = _least + MetricChart.around;
    final double most = _window!.height * .6;
    return WorkSplit(
      rows: true,
      label: reactorText(WatchText.metricsChart),
      size: (model.console.layout.split(_split) ?? _chart + MetricChart.around)
          .clamp(least, most < least ? least : most),
      min: least,
      max: most < least ? least : most,
      onSettled: (double size) => model.console.layout.setSplit(_split, size),
      first: MetricChart(model),
      second: _Rows(model),
    );
  }

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    basis: Length.zero,
    minWidth: Length.zero,
    minHeight: Length.zero,
  );
}

/// The search over the table. The table scrolls under it.
class _Rows extends StatefulWidget {
  const _Rows(this.model, {this.over});

  final MetricsModel model;

  /// Scrolls with the table.
  final Widget? over;

  static const String scrollId = 'metrics-scroll';

  @override
  State<_Rows> createState() => _RowsState();
}

class _RowsState extends State<_Rows> {
  late MetricGroup _group;
  PageWindow? _window;
  VoidCallback? _stop;

  @override
  void initState() {
    _group = widget.model.group;
    widget.model.addListener(_turn);
  }

  @override
  void dispose() {
    widget.model.removeListener(_turn);
    _stop?.call();
  }

  /// Another group begins at its top. A hit of the search stays where it is.
  void _turn() {
    final MetricGroup now = widget.model.group;
    if (now == _group) return;
    _group = now;
    if (widget.model.searching) return;
    _window?.afterBuild(() {
      if (mounted) _window!.scrollOf(_Rows.scrollId)?.moveTo(y: 0);
    });
  }

  /// Goes back to where the table was scrolled.
  void _follow() {
    if (!mounted) return;
    final PageScroll? scroll = _window!.scrollOf(_Rows.scrollId);
    if (scroll == null) return;
    if (widget.model.scrolled > 0) scroll.moveTo(y: widget.model.scrolled);
    _stop = scroll.follow(() => widget.model.scrolled = scroll.y);
  }

  static const BoxStyle _search = BoxStyle(
    display: BoxDisplay.flex,
    shrink: 0,
    padding: Insets.symmetric(
      vertical: Length.px(8),
      horizontal: Length.px(textInset),
    ),
  );
  static const BoxStyle _content = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    padding: Insets.only(
      left: Length.px(rowInset),
      right: Length.px(rowInset),
      bottom: Length.px(rowInset),
    ),
  );
  static const BoxStyle _field = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    maxWidth: Length.px(360),
    minWidth: Length.zero,
    on: <BoxOn>[
      BoxOn(BoxWhen.atMost(WorkSize.narrow), BoxStyle(maxWidth: Length.none)),
    ],
  );

  @override
  Widget build(BuildContext context) {
    final MetricsModel model = widget.model;
    if (_window == null) {
      _window = PageWindow.of(context);
      _window!.afterBuild(_follow);
    }
    final Widget search = StyledBox(
      styles: const <BoxStyle>[_search],
      children: <Widget>[
        StyledBox(
          styles: const <BoxStyle>[_field],
          children: <Widget>[
            Follow<(String, int)>(
              of: <Watchable>[model],
              pick: () => (model.query, model.matches),
              builder: (BuildContext context, (String, int) now) => WorkSearch(
                id: 'metric-search',
                label: reactorText(WatchText.metricsSearch),
                clearLabel: reactorText(SharedText.frameClear),
                value: now.$1,
                onChanged: model.search,
                matches: model.searching ? now.$2 : null,
              ),
            ),
          ],
        ),
      ],
    );
    return StyledBox(
      styles: const <BoxStyle>[_BodyState._column],
      children: <Widget>[
        if (widget.over == null) search,
        WorkScroll(
          id: _Rows.scrollId,
          child: StyledBox(
            styles: const <BoxStyle>[
              BoxStyle(
                display: BoxDisplay.flex,
                direction: FlexDirection.column,
                grow: 1,
              ),
            ],
            children: <Widget>[
              if (widget.over case final Widget over) ...<Widget>[
                over,
                const WorkDivider(rows: true),
                search,
              ],
              _rows(model),
            ],
          ),
        ),
      ],
    );
  }

  Widget _rows(MetricsModel model) => Follow<bool>(
    of: <Watchable>[model],
    pick: () => model.ready,
    builder: (BuildContext context, bool ready) => ready
        ? _table(model)
        : StyledBox(
            styles: const <BoxStyle>[_content],
            children: <Widget>[MetricTable(model, waits: true)],
          ),
  );

  Widget _table(MetricsModel model) => Follow<(bool, String, int, bool)>(
    of: <Watchable>[model],
    pick: () => (
      model.headings.isEmpty,
      model.query.trim(),
      model.hidden,
      model.advanced && model.group == MetricGroup.host && !model.searching,
    ),
    builder: (BuildContext context, (bool, String, int, bool) now) => StyledBox(
      styles: const <BoxStyle>[_content],
      children: <Widget>[
        if (!now.$1)
          MetricTable(model)
        else if (now.$2.isEmpty)
          WorkEmpty(title: reactorText(WatchText.metricsNonePublished))
        else
          NoneFound(
            now.$2,
            title: reactorText(WatchText.metricsNothing, <String, Object?>{
              'text': now.$2,
            }),
            searchId: 'metric-search',
            clear: () => model.search(''),
          ),
        if (now.$3 > 0) HiddenRows(now.$3),
        if (now.$4) HostFacts(model),
      ],
    ),
  );
}
