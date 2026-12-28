import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import 'reading.dart';
import 'table_plan.dart';

/// The columns that show, with the one style that lines them up.
final class RowPlan<R> {
  RowPlan(
    this.tableId,
    this.columns, {
    required this.phone,
    required this.nested,
  });

  final String tableId;
  final List<TableColumn<R>> columns;
  final bool phone;

  /// Whether there is a space before some rows, under another one or beside
  /// the arrow of a group. It is taken from the name, so that the figures stay
  /// under each other and under their heads.
  final bool nested;

  static const double _shortName = 90;

  late final BoxStyle grid = BoxStyle(
    display: BoxDisplay.grid,
    columns: <Track>[
      for (final TableColumn<R> column in columns)
        column.share > 0
            ? Track.share(
                column.share,
                min: Length.px(nested ? _shortName : column.width),
              )
            : Track.sized(Length.px(column.width)),
    ],
    columnGap: const Length.px(tableGap),
    align: BoxAlign.center,
    minWidth: Length.zero,
  );

  late final ({List<TableColumn<R>> first, List<TableColumn<R>> second}) lines =
      phoneLines(columns);

  /// "Survival, Low TPS, TPS 8.4".
  String nameOf(R row) => <String>[
    for (final (int index, TableColumn<R> column) in columns.indexed)
      if (column.spoken)
        if (column.text(row) case final String text when text.isNotEmpty)
          index == 0 ? text : '${column.label} $text',
  ].join(', ');

  /// Changes with everything that the row shows.
  String stateOf(R row) => <Object?>[
    for (final TableColumn<R> column in columns) ...<Object?>[
      column.text(row),
      column.look?.call(row),
    ],
  ].join('\u0000');
}

/// Tells the cells of a table whether their row has two lines, and no head over
/// its values.
class FoldedRows extends InheritedWidget {
  const FoldedRows({required this.folded, required super.child, super.key});

  final bool folded;

  static bool of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<FoldedRows>()?.folded ??
      PageWindow.of(context).width <= WorkSize.narrow;

  @override
  bool updateShouldNotify(FoldedRows oldWidget) => folded != oldWidget.folded;
}

abstract final class _CellLook {
  static const BoxStyle cell = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(6),
    minWidth: Length.zero,
    overflowX: BoxOverflow.hidden,
    whiteSpace: WhiteSpace.nowrap,
  );
  static const BoxStyle atEnd = BoxStyle(
    justify: BoxAlign.end,
    textAlign: TextAlign.end,
    tabularFigures: true,
  );
  static const BoxStyle grows = BoxStyle(grow: 1, basis: Length.zero);
  static const BoxStyle line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(tableGap),
    minWidth: Length.zero,
  );
  static const BoxStyle phone = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(3),
    padding: Insets.symmetric(vertical: Length.px(5)),
    minWidth: Length.zero,
  );
  static const BoxStyle small = BoxStyle(fontSize: Length.rem(.75));
  static const BoxStyle besideMark = BoxStyle(
    padding: Insets.only(start: Length.px(24)),
  );
}

Widget _cellOf<R>(
  BuildContext context,
  TableColumn<R> column,
  R row, {
  List<BoxStyle> styles = const <BoxStyle>[],
}) {
  final String text = column.text(row);
  return StyledBox(
    tag: BoxTag.span,
    title: text.isEmpty ? null : text,
    styles: <BoxStyle>[
      _CellLook.cell,
      if (column.end) _CellLook.atEnd,
      ...styles,
    ],
    children: <Widget>[
      column.cell?.call(row) ??
          StyledBox.text(
            text,
            reading: sideFor(context, text),
            styles: const <BoxStyle>[oneLine],
          ),
    ],
  );
}

/// How a second line of a row looks, which begins under its name.
List<BoxStyle> _secondLine<R>(BuildContext context, RowPlan<R> plan) =>
    <BoxStyle>[
      _CellLook.small,
      if (plan.lines.first.first.marked) _CellLook.besideMark,
      BoxStyle(color: WorkColors.of(context).muted),
    ];

class TableCells<R> extends StatelessWidget {
  const TableCells({
    required this.plan,
    required this.row,
    this.note,
    super.key,
  });

  final RowPlan<R> plan;
  final R row;

  /// A line of its own under the columns.
  final String? note;

  @override
  Widget build(BuildContext context) {
    final Widget cells = StyledBox(
      tag: BoxTag.span,
      styles: <BoxStyle>[plan.grid],
      children: <Widget>[
        for (final TableColumn<R> column in plan.columns)
          _cellOf<R>(context, column, row),
      ],
    );
    final String? note = this.note;
    if (note == null) return cells;
    return StyledBox(
      tag: BoxTag.span,
      styles: const <BoxStyle>[_CellLook.phone, _CellLook.grows],
      children: <Widget>[
        cells,
        StyledBox.text(
          note,
          styles: <BoxStyle>[oneLine, ..._secondLine<R>(context, plan)],
        ),
      ],
    );
  }
}

class PhoneCells<R> extends StatelessWidget {
  const PhoneCells({
    required this.plan,
    required this.row,
    this.note,
    super.key,
  });

  final RowPlan<R> plan;
  final R row;

  /// A line of its own under the columns.
  final String? note;

  @override
  Widget build(BuildContext context) {
    final List<TableColumn<R>> second = <TableColumn<R>>[
      for (final TableColumn<R> column in plan.lines.second)
        if (column.text(row).isNotEmpty) column,
    ];
    final List<BoxStyle> under = _secondLine<R>(context, plan);
    return StyledBox(
      tag: BoxTag.span,
      styles: const <BoxStyle>[_CellLook.phone],
      children: <Widget>[
        _line(context, plan.lines.first),
        if (second.isNotEmpty) _line(context, second, under),
        if (note case final String note)
          StyledBox.text(note, styles: <BoxStyle>[oneLine, ...under]),
      ],
    );
  }

  Widget _line(
    BuildContext context,
    List<TableColumn<R>> columns, [
    List<BoxStyle> styles = const <BoxStyle>[],
  ]) => StyledBox(
    tag: BoxTag.span,
    styles: <BoxStyle>[_CellLook.line, ...styles],
    children: <Widget>[
      for (final (int index, TableColumn<R> column) in columns.indexed)
        _cellOf<R>(
          context,
          column,
          row,
          styles: index == 0
              ? const <BoxStyle>[_CellLook.grows]
              : const <BoxStyle>[BoxStyle(shrink: 0)],
        ),
    ],
  );
}

/// The names of the columns. They stay in sight, and sort.
class TableHead<R> extends StatelessWidget {
  const TableHead({
    required this.plan,
    required this.sort,
    required this.onSort,
    required this.tools,
    super.key,
  });

  final RowPlan<R> plan;
  final TableSort? sort;
  final ValueChanged<TableSort>? onSort;

  /// How many places for tools the rows have at their end for a finger.
  final int tools;

  static const BoxStyle _box = BoxStyle(
    position: BoxPosition.sticky,
    top: Length.zero,
    layer: 3,
    padding: Insets.symmetric(horizontal: Length.px(8)),
    minHeight: Length.px(WorkSize.row),
    fontSize: Length.rem(.75),
    shrink: 0,
  );
  static const BoxStyle _name = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(3),
    minWidth: Length.zero,
    minHeight: Length.px(WorkSize.row),
    corners: BoxCorners.all(Length.px(4)),
    textAlign: TextAlign.start,
  );
  static const BoxStyle _sorts = BoxStyle(
    cursor: BoxCursor.pointer,
    on: <BoxOn>[
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );
  static const BoxStyle _end = BoxStyle(justify: BoxAlign.end);

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      styles: <BoxStyle>[
        _box,
        plan.grid,
        BoxStyle(
          background: c.editor,
          color: c.muted,
          border: BoxLines.only(bottom: BoxLine(1, c.divider)),
          on: <BoxOn>[
            if (tools > 0)
              BoxOn(
                BoxWhen.coarsePointer,
                BoxStyle(
                  padding: Insets.only(
                    start: const Length.px(8),
                    end: Length.px(8 + toolRoom(tools)),
                  ),
                ),
              ),
          ],
        ),
      ],
      children: <Widget>[
        for (final TableColumn<R> column in plan.columns) _head(c, column),
      ],
    );
  }

  Widget _head(WorkColors c, TableColumn<R> column) {
    final Widget head = _words(c, column);
    return switch (column.tip) {
      final String tip => ArcaneTooltip(text: tip, child: head),
      null => head,
    };
  }

  Widget _words(WorkColors c, TableColumn<R> column) {
    final ValueChanged<TableSort>? onSort = this.onSort;
    final TableSort? sort = this.sort;
    final bool sorts = onSort != null && column.order != null;
    final bool here = sorts && sort?.column == column.id;
    final Widget text = StyledBox.text(
      column.label,
      styles: const <BoxStyle>[oneLine],
    );
    if (!sorts) {
      final bool tells = column.tip != null;
      return StyledBox(
        tag: BoxTag.span,
        title: tells ? null : column.label,
        tabIndex: tells ? 0 : null,
        // Each row says the name of the column before the value.
        semantics: tells
            ? BoxSemantics(role: BoxRole.note, label: column.label)
            : BoxSemantics.decoration,
        styles: <BoxStyle>[_name, if (column.end) _end],
        children: <Widget>[text],
      );
    }
    return StyledBox(
      tag: BoxTag.button,
      id: '${plan.tableId}-by-${column.id}',
      title: column.tip == null ? column.label : null,
      onTap: () => onSort(
        here
            ? TableSort(column.id, descending: !sort!.descending)
            : firstSort(column),
      ),
      semantics: BoxSemantics(
        label: here ? sortWords(column, sort!) : column.label,
        pressed: here,
      ),
      styles: <BoxStyle>[
        _name,
        _sorts,
        if (column.end) _end,
        BoxStyle(
          color: here ? c.ink : null,
          on: <BoxOn>[BoxOn(BoxWhen.hovered, BoxStyle(color: c.ink))],
        ),
      ],
      children: <Widget>[
        text,
        if (here)
          Icon.catalogue(
            sort!.descending ? ArcaneIcon.arrowDown : ArcaneIcon.arrowUp,
            size: IconSize.xs,
            tint: c.ink,
          ),
      ],
    );
  }
}

/// Pixels that [tools] take at the end of a row for a finger.
double toolRoom(int tools) => tools == 0 ? 0 : 4 + tools * 44;

/// The largest figure first, and names from A on.
TableSort firstSort<R>(TableColumn<R> column) =>
    TableSort(column.id, descending: column.end);

/// "TPS, descending".
String sortWords<R>(TableColumn<R> column, TableSort sort) => reactorText(
  sort.descending ? SharedText.tableDescending : SharedText.tableAscending,
  <String, Object?>{'column': column.label},
);

/// Sorts rows of two lines, over which no names of columns stand.
class TableSortMenu<R> extends StatelessWidget {
  const TableSortMenu({
    required this.plan,
    required this.sort,
    required this.onSort,
    super.key,
  });

  final RowPlan<R> plan;
  final TableSort? sort;
  final ValueChanged<TableSort> onSort;

  static const BoxStyle _line = BoxStyle(display: BoxDisplay.flex, shrink: 0);
  static const BoxStyle _words = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    columnGap: Length.px(4),
    whiteSpace: WhiteSpace.nowrap,
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final TableSort? sort = this.sort;
    final TableColumn<R>? by = plan.columns
        .where((TableColumn<R> column) => column.id == sort?.column)
        .firstOrNull;
    final String label = reactorText(SharedText.tableSortBy);
    return StyledBox(
      styles: const <BoxStyle>[_line],
      children: <Widget>[
        ArcaneDropdownMenu(
          menuLabel: label,
          trigger: Button.ghost(
            id: '${plan.tableId}-sort',
            semanticLabel: by == null
                ? label
                : '$label, ${sortWords(by, sort!)}',
            child: StyledBox(
              tag: BoxTag.span,
              styles: const <BoxStyle>[_words],
              children: <Widget>[
                StyledBox.text(
                  label,
                  styles: <BoxStyle>[BoxStyle(color: c.muted)],
                ),
                if (by != null) StyledBox.text(by.label),
                Icon.catalogue(
                  sort?.descending ?? true
                      ? ArcaneIcon.arrowDown
                      : ArcaneIcon.arrowUp,
                  size: IconSize.xs,
                ),
              ],
            ),
          ),
          items: <ArcaneMenuItem>[
            for (final TableColumn<R> column in plan.columns)
              if (column.order != null)
                MenuItemRadio(
                  group: 'column',
                  value: column.id,
                  label: column.label,
                  description: column.tip,
                  selected: column == by,
                  onChanged: (String _) => onSort(firstSort(column)),
                ),
            if (by != null) ...<ArcaneMenuItem>[
              const MenuItemSeparator(),
              for (final bool descending in const <bool>[false, true])
                MenuItemRadio(
                  group: 'direction',
                  value: '$descending',
                  label: reactorText(
                    descending ? SharedText.tableDown : SharedText.tableUp,
                  ),
                  selected: sort!.descending == descending,
                  onChanged: (String _) =>
                      onSort(TableSort(by.id, descending: descending)),
                ),
            ],
          ],
        ),
      ],
    );
  }
}
