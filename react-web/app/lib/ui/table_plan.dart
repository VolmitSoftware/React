/// What a table shows in the room that it has, and in which order. Without a
/// widget, so that a test can ask it.
library;

import 'package:arcane_ui/arcane_ui.dart' show Widget;

/// One column of rows of [R].
final class TableColumn<R> {
  const TableColumn(
    this.id,
    this.label, {
    required this.text,
    this.cell,
    this.look,
    this.order,
    this.priority = 0,
    this.width = 90,
    this.share = 0,
    this.end = false,
    this.marked = false,
    this.tip,
    this.spoken = true,
  });

  final String id;

  /// The head, and what a screen reader says before the value.
  final String label;

  /// What the cell says. It is also the full text of one that is cut.
  final String Function(R row) text;

  /// Draws the cell. Without it the text stands in one line.
  final Widget Function(R row)? cell;

  /// What the cell shows besides its text, such as a tone. A row that follows
  /// live values is built again when it changes.
  final Object? Function(R row)? look;

  /// What the column sorts by. Without it the head cannot be pressed, and a
  /// row without a value comes last in either direction.
  final Comparable<Object>? Function(R row)? order;

  /// The lowest number stays longest where the room gets narrow.
  final int priority;

  /// In pixels, for one with a [share] the least it needs.
  final double width;

  /// How much of the free room it takes. In a table with rows under rows or
  /// with groups that fold only the first column may have one.
  final double share;

  /// Numbers stand at the end of their column.
  final bool end;

  /// Begins with a mark, so the second line on a phone begins beside it.
  final bool marked;

  /// Shown beside the pointer on the head.
  final String? tip;

  /// Whether the name of the row holds the value for a screen reader.
  final bool spoken;
}

final class TableSort {
  const TableSort(this.column, {this.descending = false});

  final String column;
  final bool descending;

  @override
  bool operator ==(Object other) =>
      other is TableSort &&
      other.column == column &&
      other.descending == descending;

  @override
  int get hashCode => Object.hash(column, descending);
}

/// Pixels between two columns.
const double tableGap = 12;

/// The ids of the [columns] that fit into [room], which is null while nobody
/// knows it.
List<String> columnsThatFit<R>(List<TableColumn<R>> columns, double? room) {
  if (room == null) {
    return <String>[for (final TableColumn<R> each in columns) each.id];
  }
  final List<(int, TableColumn<R>)> ranked = columns.indexed.toList()
    ..sort(((int, TableColumn<R>) a, (int, TableColumn<R>) b) {
      final int by = a.$2.priority.compareTo(b.$2.priority);
      return by != 0 ? by : a.$1.compareTo(b.$1);
    });
  final Set<String> kept = <String>{};
  double used = 0;
  for (final (int, TableColumn<R>) each in ranked) {
    final double more = each.$2.width + (kept.isEmpty ? 0 : tableGap);
    // At least one, and none that jumps over one that matters more.
    if (kept.isNotEmpty && used + more > room) break;
    used += more;
    kept.add(each.$2.id);
  }
  return <String>[
    for (final TableColumn<R> each in columns)
      if (kept.contains(each.id)) each.id,
  ];
}

/// The two lines of a row on a phone: two columns, and up to three under
/// them, by priority and each line in the order of the columns.
({List<TableColumn<R>> first, List<TableColumn<R>> second}) phoneLines<R>(
  List<TableColumn<R>> columns,
) {
  final List<TableColumn<R>> ranked = columns.toList();
  int place(TableColumn<R> column) => columns.indexOf(column);
  ranked.sort((TableColumn<R> a, TableColumn<R> b) {
    final int by = a.priority.compareTo(b.priority);
    return by != 0 ? by : place(a).compareTo(place(b));
  });
  List<TableColumn<R>> ordered(Iterable<TableColumn<R>> some) => some.toList()
    ..sort(
      (TableColumn<R> a, TableColumn<R> b) => place(a).compareTo(place(b)),
    );
  return (
    first: ordered(ranked.take(2)),
    second: ordered(ranked.skip(2).take(3)),
  );
}

/// [rows] by [sort], stable, with the ones without a value at the end.
List<R> sortedRows<R>(
  List<R> rows,
  TableSort? sort,
  List<TableColumn<R>> columns,
) {
  if (sort == null) return rows;
  final Comparable<Object>? Function(R row)? order = columns
      .where((TableColumn<R> column) => column.id == sort.column)
      .firstOrNull
      ?.order;
  if (order == null) return rows;
  final List<(int, Comparable<Object>?, R)> keyed =
      <(int, Comparable<Object>?, R)>[
        for (final (int index, R row) in rows.indexed) (index, order(row), row),
      ];
  keyed.sort((
    (int, Comparable<Object>?, R) a,
    (int, Comparable<Object>?, R) b,
  ) {
    final Comparable<Object>? one = a.$2;
    final Comparable<Object>? other = b.$2;
    if (one == null || other == null) {
      if (one == null && other == null) return a.$1.compareTo(b.$1);
      return one == null ? 1 : -1;
    }
    final int by = one.compareTo(other);
    if (by == 0) return a.$1.compareTo(b.$1);
    return sort.descending ? -by : by;
  });
  return <R>[for (final (int, Comparable<Object>?, R) each in keyed) each.$3];
}

/// [next] in the order that is on screen: rows that were there keep their
/// place, new ones come after them.
List<String> heldOrder(List<String> shown, List<String> next) {
  final Set<String> there = next.toSet();
  final Set<String> known = shown.toSet();
  return <String>[
    for (final String key in shown)
      if (there.contains(key)) key,
    for (final String key in next)
      if (!known.contains(key)) key,
  ];
}
