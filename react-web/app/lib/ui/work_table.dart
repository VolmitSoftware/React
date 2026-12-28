import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../frame/place_view.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../state/notifier.dart';
import 'action_button.dart';
import 'follow.dart';
import 'measured.dart';
import 'reading.dart';
import 'table_cells.dart';
import 'table_plan.dart';

export 'table_cells.dart' show FoldedRows;
export 'table_plan.dart' show TableColumn, TableSort;

/// Rows under one name, such as the metrics of a group. With [onToggle] the
/// name folds them.
final class TableGroup<R> {
  const TableGroup({
    required this.id,
    required this.rows,
    this.label,
    this.count,
    this.tone = WorkTone.neutral,
    this.open = true,
    this.onToggle,
    this.tools = const <Widget>[],
  });

  final String id;

  /// Null for rows without a name over them.
  final String? label;
  final List<R> rows;

  /// Beside the name.
  final int? count;
  final WorkTone tone;
  final bool open;
  final ValueChanged<bool>? onToggle;
  final List<Widget> tools;
}

/// A row tool. The first ones show on the row, [more] ones in its menu.
final class RowTool {
  const RowTool(
    this.label, {
    this.icon,
    this.onPressed,
    this.reason,
    this.keys,
    this.danger = false,
    this.more = false,
    this.busy = false,
  });

  final String label;

  /// Without one the tool shows its word.
  final IconData? icon;
  final VoidCallback? onPressed;

  /// Why it cannot be used now.
  final String? reason;

  /// The key that does the same on the row, for its hint. The table takes it
  /// through [WorkTable.onKey].
  final String? keys;
  final bool danger;
  final bool more;

  /// Works on what it was pressed for.
  final bool busy;
}

/// Rows with columns: the head sorts, the arrow keys go through the rows, and
/// columns give way by priority. Below 760 pixels of the window a row has two
/// lines. While the pointer or the focus is in it no row changes its place.
///
/// It is as high as its rows. The place puts it into a `WorkScroll`.
class WorkTable<R> extends StatefulWidget {
  WorkTable({
    required this.id,
    required this.label,
    required this.columns,
    required List<R> rows,
    required this.keyOf,
    this.active,
    this.onOpen,
    this.hrefOf,
    this.tools,
    this.toolsOf,
    this.waits = false,
    this.foldsBelow = 0,
    this.sort,
    this.onSort,
    this.arrangedBy,
    this.follows,
    this.depthOf,
    this.expanded,
    this.onExpand,
    this.under,
    this.noteOf,
    this.disabled,
    this.lit,
    this.onKey,
    this.onPoint,
    this.place,
    this.empty,
    super.key,
  }) : groups = <TableGroup<R>>[TableGroup<R>(id: '', rows: rows)];

  const WorkTable.grouped({
    required this.id,
    required this.label,
    required this.columns,
    required this.groups,
    required this.keyOf,
    this.active,
    this.onOpen,
    this.hrefOf,
    this.tools,
    this.toolsOf,
    this.waits = false,
    this.foldsBelow = 0,
    this.sort,
    this.onSort,
    this.arrangedBy,
    this.follows,
    this.depthOf,
    this.expanded,
    this.onExpand,
    this.under,
    this.noteOf,
    this.disabled,
    this.lit,
    this.onKey,
    this.onPoint,
    this.place,
    this.empty,
    super.key,
  });

  /// Over this many rows only the ones in sight are built.
  static const int longFrom = 60;

  final String id;

  /// What the rows are.
  final String label;
  final List<TableColumn<R>> columns;
  final List<TableGroup<R>> groups;

  /// Stays with the row, and is unique in the table.
  final String Function(R row) keyOf;

  /// The key of the row whose details show.
  final String? active;

  /// Runs for a press on a row, also on the active one.
  final ValueChanged<R>? onOpen;

  /// Makes the row a link, so that it opens in a tab as well.
  final String? Function(R row)? hrefOf;
  final List<RowTool> Function(R row)? tools;

  /// What the arrow and the [tools] of a row call it, for a screen reader. The
  /// first column where null.
  final String Function(R row)? toolsOf;

  /// Whether its rows are on their way, so that only the heads stand.
  final bool waits;

  /// In less room than this a row has two lines, as on a phone. For a table
  /// that would show less in one line than a phone does in two.
  final double foldsBelow;

  /// Null keeps the order of the rows.
  final TableSort? sort;
  final ValueChanged<TableSort>? onSort;

  /// The filter and the search of a person. A change of it orders the rows at
  /// once, also under the pointer.
  final Object? arrangedBy;

  /// What a row shows by itself. The row alone is built again when a text or
  /// a `look` of its columns changes, and the order follows.
  final List<Watchable> Function(R row)? follows;
  final int Function(R row)? depthOf;

  /// Whether the rows under a row show, null for one without any.
  final bool? Function(R row)? expanded;
  final void Function(R row, bool open)? onExpand;

  /// Stands under a row. All rows of such a table are built, for those of a
  /// long one are of one height.
  final Widget? Function(R row)? under;

  /// A second line in the row.
  final String? Function(R row)? noteOf;
  final bool Function(R row)? disabled;

  /// Lights the row once for each new value.
  final Object? Function(R row)? lit;
  final bool Function(KeyPress press, R row)? onKey;

  /// Follows the pointer over the rows, with null once it leaves one.
  final ValueChanged<R?>? onPoint;

  /// Shows a row of a table that is long.
  final WorkListPlace? place;

  /// In place of the rows when there are none.
  final Widget? empty;

  @override
  State<WorkTable<R>> createState() => _WorkTableState<R>();
}

class _WorkTableState<R> extends State<WorkTable<R>> {
  static const String _phone = 'phone';

  bool _hovered = false;
  bool _focused = false;

  List<Watchable> _heard = const <Watchable>[];

  /// The keys of each group as they stand on screen.
  Map<String, List<String>> _shown = const <String, List<String>>{};

  bool get _held => _hovered || _focused;

  @override
  void initState() {
    _shown = _wanted();
    _listen();
  }

  @override
  void didUpdateWidget(WorkTable<R> oldWidget) {
    final Map<String, List<String>> next = _wanted();
    final bool free =
        !_held ||
        widget.sort != oldWidget.sort ||
        widget.arrangedBy != oldWidget.arrangedBy;
    _shown = free ? next : _heldOf(next);
    _listen();
  }

  @override
  void dispose() {
    for (final Watchable each in _heard) {
      each.removeListener(_look);
    }
  }

  void _listen() {
    final List<Watchable> Function(R row)? follows = widget.follows;
    final Set<Watchable> next = <Watchable>{
      if (follows != null && widget.sort != null)
        for (final TableGroup<R> group in widget.groups)
          for (final R row in group.rows) ...follows(row),
    };
    for (final Watchable each in next) {
      each.addListener(_look);
    }
    for (final Watchable each in _heard) {
      each.removeListener(_look);
    }
    _heard = next.toList();
  }

  Map<String, List<String>> _wanted() => <String, List<String>>{
    for (final TableGroup<R> group in widget.groups)
      group.id: <String>[
        for (final R row in sortedRows(group.rows, widget.sort, widget.columns))
          widget.keyOf(row),
      ],
  };

  Map<String, List<String>> _heldOf(
    Map<String, List<String>> next,
  ) => <String, List<String>>{
    for (final MapEntry<String, List<String>> group in next.entries)
      group.key: heldOrder(_shown[group.key] ?? const <String>[], group.value),
  };

  void _look() {
    if (!mounted || _held) return;
    final Map<String, List<String>> next = _wanted();
    if (_isShown(next)) return;
    setState(() => _shown = next);
  }

  bool _isShown(Map<String, List<String>> next) {
    if (next.length != _shown.length) return false;
    for (final MapEntry<String, List<String>> group in next.entries) {
      final List<String>? there = _shown[group.key];
      if (there == null || there.length != group.value.length) return false;
      for (int index = 0; index < there.length; index++) {
        if (there[index] != group.value[index]) return false;
      }
    }
    return true;
  }

  void _hover(bool over) {
    _hovered = over;
    _look();
  }

  void _focus(bool within) {
    _focused = within;
    _look();
  }

  static const BoxStyle _box = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    minWidth: Length.zero,
    shrink: 0,
  );

  /// The row around the columns has 8 pixels at each end.
  String _plan(double? width) {
    final PageWindow window = PageWindow.of(context);
    if (window.width > 0 && window.width <= WorkSize.narrow ||
        width != null && width < widget.foldsBelow) {
      return _phone;
    }
    return columnsThatFit<R>(
      widget.columns,
      width == null
          ? null
          : width - 16 - (window.hovers ? 0 : toolRoom(_toolPlaces)),
    ).join('\n');
  }

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_box],
    onHover: _hover,
    onFocus: _focus,
    children: <Widget>[
      Measured<String>(
        id: widget.id,
        styles: const <BoxStyle>[_box],
        pick: _plan,
        builder: _draw,
      ),
    ],
  );

  Widget _draw(BuildContext context, String plan) {
    final bool phone = plan == _phone;
    final Set<String> ids = plan.split('\n').toSet();
    final List<TableColumn<R>> columns = phone
        ? widget.columns
        : <TableColumn<R>>[
            for (final TableColumn<R> column in widget.columns)
              if (ids.contains(column.id)) column,
          ];
    final RowPlan<R> rows = RowPlan<R>(
      widget.id,
      columns,
      phone: phone,
      nested:
          widget.depthOf != null ||
          widget.groups.any((TableGroup<R> group) => group.onToggle != null),
    );
    final int count = <int>[
      for (final TableGroup<R> group in widget.groups) group.rows.length,
    ].fold(0, (int all, int some) => all + some);
    final ValueChanged<TableSort>? onSort = widget.onSort;
    final Widget table = StyledBox(
      styles: const <BoxStyle>[_box],
      children: <Widget>[
        if (!phone && (count > 0 || widget.waits))
          TableHead<R>(
            plan: rows,
            sort: widget.sort,
            onSort: onSort,
            tools: _toolPlaces,
          )
        else if (onSort != null && count > 1)
          TableSortMenu<R>(plan: rows, sort: widget.sort, onSort: onSort),
        if (count == 0 && widget.empty != null && !widget.waits)
          widget.empty!
        else if (count > WorkTable.longFrom && widget.under == null)
          _long(rows)
        else
          _short(rows),
      ],
    );
    return FoldedRows(folded: phone, child: table);
  }

  /// How many tools stand beside the columns for a finger. The first row may
  /// be the one without any.
  int get _toolPlaces {
    final List<RowTool> Function(R row)? tools = widget.tools;
    if (tools == null) return 0;
    int most = 0;
    for (final R row
        in widget.groups
            .expand((TableGroup<R> group) => group.rows)
            .take(_toolsIn)) {
      final List<RowTool> all = tools(row);
      final int here =
          all.where((RowTool tool) => !tool.more).length +
          (all.any((RowTool tool) => tool.more) ? 1 : 0);
      if (here > most) most = here;
    }
    return most;
  }

  static const int _toolsIn = 12;

  String _id(String key) => '${widget.id}-${key.replaceAll(' ', '_')}';
  String _headId(TableGroup<R> group) => '${widget.id}-head-${group.id}';

  Map<String, R> _byKey(TableGroup<R> group) => <String, R>{
    for (final R row in group.rows) widget.keyOf(row): row,
  };

  Widget _short(RowPlan<R> plan) {
    final Map<String, R> byId = <String, R>{};
    final List<Widget> children = <Widget>[];
    for (final TableGroup<R> group in widget.groups) {
      if (group.label != null) children.add(_heading(group));
      if (!group.open) continue;
      final Map<String, R> byKey = _byKey(group);
      for (final String key in _shown[group.id] ?? const <String>[]) {
        if (byKey[key] case final R row) {
          byId[_id(key)] = row;
          children.add(_followed(plan, key, row));
          if (widget.under?.call(row) case final Widget under) {
            children.add(
              StyledBox(
                key: ValueKey<String>('u$key'),
                styles: const <BoxStyle>[_box],
                children: <Widget>[under],
              ),
            );
          }
        }
      }
    }
    return WorkList(
      label: widget.label,
      onKey: _keyOn(byId),
      children: children,
    );
  }

  bool Function(KeyPress press, String id)? _keyOn(Map<String, R> byId) {
    final bool Function(KeyPress press, R row)? onKey = widget.onKey;
    if (onKey == null) return null;
    return (KeyPress press, String id) => switch (byId[id]) {
      final R row => onKey(press, row),
      _ => false,
    };
  }

  Widget _long(RowPlan<R> plan) {
    final List<String> ids = <String>[];
    final Map<String, R> byId = <String, R>{};
    final Map<String, TableGroup<R>> heads = <String, TableGroup<R>>{};
    for (final TableGroup<R> group in widget.groups) {
      if (group.label != null) {
        final String id = _headId(group);
        ids.add(id);
        heads[id] = group;
      }
      if (!group.open) continue;
      final Map<String, R> byKey = _byKey(group);
      for (final String key in _shown[group.id] ?? const <String>[]) {
        if (byKey[key] case final R row) {
          ids.add(_id(key));
          byId[_id(key)] = row;
        }
      }
    }
    Widget list() => WorkLongList(
      label: widget.label,
      ids: ids,
      rowHeight: plan.phone ? 48 : WorkSize.row,
      place: widget.place,
      onKey: _keyOn(byId),
      row: (int index) => switch (heads[ids[index]]) {
        final TableGroup<R> group => _headRow(group),
        null => _row(
          plan,
          widget.keyOf(byId[ids[index]] as R),
          byId[ids[index]] as R,
        ),
      },
    );
    final List<Watchable> Function(R row)? follows = widget.follows;
    if (follows == null) return list();
    return Follow<int>(
      of: <Watchable>{for (final R row in byId.values) ...follows(row)}
          .toList(),
      pick: () => Object.hashAll(<String>[
        for (final R row in byId.values) plan.stateOf(row),
      ]),
      builder: (BuildContext context, int _) => list(),
    );
  }

  static const BoxStyle _bold = BoxStyle(weight: 600);

  Widget _heading(TableGroup<R> group) => group.onToggle == null
      ? WorkHeading(
          group.label!,
          actions: <Widget>[
            ...group.tools,
            if (group.count case final int count)
              WorkCount(count, tone: group.tone),
          ],
        )
      : _headRow(group);

  WorkRow _headRow(TableGroup<R> group) => WorkRow(
    id: _headId(group),
    name: group.label!,
    content: StyledBox.text(
      group.label!,
      styles: const <BoxStyle>[oneLine, _bold],
    ),
    disabled: group.onToggle == null,
    expanded: group.onToggle == null ? null : group.open,
    onExpand: group.onToggle,
    tools: group.tools,
    marks: <Widget>[
      if (group.count case final int count) WorkCount(count, tone: group.tone),
    ],
  );

  Widget _followed(RowPlan<R> plan, String key, R row) {
    final List<Watchable> Function(R row)? follows = widget.follows;
    final ValueKey<String> own = ValueKey<String>(key);
    if (follows == null) {
      return _row(plan, key, row, widgetKey: own);
    }
    return Follow<String>(
      key: own,
      of: follows(row),
      pick: () => plan.stateOf(row),
      builder: (BuildContext context, String _) => _row(plan, key, row),
    );
  }

  void _open(String key, R row) {
    ReactConsole.of(context).frame.openedRow = _id(key);
    widget.onOpen!(row);
  }

  static const BoxStyle _pointed = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    minWidth: Length.zero,
  );

  Widget _content(RowPlan<R> plan, R row) {
    final String? note = widget.noteOf?.call(row);
    final Widget cells = plan.phone
        ? PhoneCells<R>(plan: plan, row: row, note: note)
        : TableCells<R>(plan: plan, row: row, note: note);
    final ValueChanged<R?>? onPoint = widget.onPoint;
    if (onPoint == null) return cells;
    return StyledBox(
      tag: BoxTag.span,
      styles: const <BoxStyle>[_pointed],
      onHover: (bool over) => onPoint(over ? row : null),
      children: <Widget>[cells],
    );
  }

  /// A row under a row looks so by its indent alone.
  static String _levelWord(int depth) =>
      reactorText(SharedText.tableLevel, <String, Object?>{'level': depth + 1});

  WorkRow _row(RowPlan<R> plan, String key, R row, {Key? widgetKey}) {
    final List<RowTool> all = widget.tools?.call(row) ?? const <RowTool>[];
    final List<RowTool> more = <RowTool>[
      for (final RowTool tool in all)
        if (tool.more) tool,
    ];
    final bool? open = widget.expanded?.call(row);
    final String about = (widget.toolsOf ?? widget.columns.first.text)(row);
    return WorkRow(
      key: widgetKey,
      id: _id(key),
      name: switch (widget.depthOf?.call(row)) {
        final int depth => '${plan.nameOf(row)}, ${_levelWord(depth)}',
        null => plan.nameOf(row),
      },
      content: _content(plan, row),
      depth: widget.depthOf?.call(row) ?? 0,
      expanded: open,
      onExpand: widget.onExpand == null || open == null
          ? null
          : (bool open) => widget.onExpand!(row, open),
      foldLabel: (String _) =>
          '${reactorText(SharedText.tableContents)}, $about',
      active: key == widget.active,
      disabled: widget.disabled?.call(row) ?? false,
      href: widget.hrefOf?.call(row),
      onTap: widget.onOpen == null ? null : () => _open(key, row),
      lit: widget.lit?.call(row),
      tools: <Widget>[
        for (final RowTool tool in all)
          if (!tool.more)
            ActionButton(
              HeaderAction(
                tool.label,
                icon: tool.icon,
                onPressed: tool.onPressed,
                reason: tool.reason,
                danger: tool.danger,
                keys: tool.keys,
                busy: tool.busy,
              ),
              iconOnly: tool.icon != null,
              inRow: true,
              about: about,
            ),
      ],
      menuLabel: (String _) =>
          '${reactorText(SharedText.commonMoreActions)}, $about',
      menu: <ArcaneMenuItem>[
        for (final RowTool tool in more)
          MenuItemAction(
            label: tool.label,
            icon: tool.icon?.call(size: IconSize.sm),
            description: tool.reason,
            shortcut: tool.keys,
            disabled: tool.reason != null || tool.onPressed == null,
            destructive: tool.danger,
            onSelect: tool.onPressed,
          ),
      ],
    );
  }
}
