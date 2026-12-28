/// Which features and tweaks of a server show, and in what order.
library;

import '../../model/control_item.dart';
import '../../model/preset.dart';

/// What the filter over the list lets through. The name stands in the
/// address.
enum FeatureKind {
  all,
  features,
  tweaks,
  governors,
  on,
  off,
  changed;

  static FeatureKind named(String? name) => values.firstWhere(
    (FeatureKind kind) => kind.name == name,
    orElse: () => all,
  );
}

/// One feature or tweak, as the person sees it.
final class FeatureRow {
  const FeatureRow(
    this.item, {
    required this.tweak,
    this.edits = 0,
    this.moved = false,
  });

  final ControlItem item;
  final bool tweak;

  /// How many of its settings are changed and not saved.
  final int edits;

  /// The server has another value by now under one of these edits.
  final bool moved;

  String get key => keyOf(item.id, tweak: tweak);

  /// A feature and a tweak may have the same id.
  static String keyOf(String id, {required bool tweak}) =>
      tweak ? 'tweak-$id' : 'feature-$id';
}

final class FeatureGroup {
  const FeatureGroup(this.category, this.rows);

  final String category;
  final List<FeatureRow> rows;

  int get on => rows.where((FeatureRow row) => row.item.enabled).length;
  bool get moved => rows.any((FeatureRow row) => row.moved);
}

/// The category that a server uses for what fits nowhere else.
const String otherCategory = 'Other';

/// The keys of the [rows] that [kind] and [query] let through. [touched] are
/// those that were changed in this visit.
Set<String> featuresShown(
  List<FeatureRow> rows, {
  FeatureKind kind = FeatureKind.all,
  String query = '',
  Set<String> touched = const <String>{},
}) {
  final Set<ControlItem> found = Set<ControlItem>.identity()
    ..addAll(
      filterControlItems(
        <ControlItem>[for (final FeatureRow row in rows) row.item],
        query: query,
        category: kind == FeatureKind.governors ? governorsFilter : null,
      ),
    );
  bool passes(FeatureRow row) => switch (kind) {
    FeatureKind.all => true,
    FeatureKind.features || FeatureKind.governors => !row.tweak,
    FeatureKind.tweaks => row.tweak,
    FeatureKind.on => row.item.enabled,
    FeatureKind.off => !row.item.enabled,
    FeatureKind.changed => row.edits > 0 || touched.contains(row.key),
  };
  return <String>{
    for (final FeatureRow row in rows)
      if (found.contains(row.item) && passes(row)) row.key,
  };
}

/// [rows] by the categories of the server, both in alphabetical order.
List<FeatureGroup> featureGroups(Iterable<FeatureRow> rows) {
  final Map<String, List<FeatureRow>> found = <String, List<FeatureRow>>{};
  for (final FeatureRow row in rows) {
    final String category = row.item.category.trim();
    found
        .putIfAbsent(
          category.isEmpty ? otherCategory : category,
          () => <FeatureRow>[],
        )
        .add(row);
  }
  final List<String> names = found.keys.toList()
    ..sort((String a, String b) {
      if (a == otherCategory || b == otherCategory) {
        return a == b
            ? 0
            : a == otherCategory
            ? 1
            : -1;
      }
      return a.toLowerCase().compareTo(b.toLowerCase());
    });
  return <FeatureGroup>[
    for (final String name in names)
      FeatureGroup(
        name,
        found[name]!..sort(
          (FeatureRow a, FeatureRow b) =>
              a.item.name.toLowerCase().compareTo(b.item.name.toLowerCase()),
        ),
      ),
  ];
}
