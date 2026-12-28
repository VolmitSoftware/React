/// The call tree as the rows of a table. Without a widget, so that a test can
/// ask it.
library;

import '../../model/call_tree.dart';
import '../../model/profiler.dart';

/// A row of the tree, or one of the frames that the row before it folds.
final class TreeRow {
  const TreeRow(this.id, this.call, {this.frame});

  /// Stays with the row across a refresh.
  final String id;
  final CallTreeRow call;

  /// The full name of the folded frame.
  final String? frame;

  bool get isFrame => frame != null;
  bool get folds => frame == null && call.node.isCollapsed;
  int get depth => isFrame ? call.depth + 1 : call.depth;

  /// Whether what lies under it shows, null for a row without any.
  bool? get open => !isFrame && call.expandable ? call.expanded : null;

  /// Whether the dock can say more about it.
  bool get isMethod =>
      !isFrame &&
      call.depth > 0 &&
      !call.node.isCollapsed &&
      !call.node.isOther;
}

/// Turns a tree into rows, and keeps what it made until something changes.
final class TreeRows {
  final Map<String, String> _ids = <String, String>{};
  List<ProfilerNode>? _roots;
  Set<String>? _open;
  Set<String>? _unfolded;
  String _query = '';
  List<TreeRow> _rows = const <TreeRow>[];

  /// The place of a frame in the tree is too long for the id of a row.
  String idOf(String key) => _ids[key] ??= 'n${_ids.length}';

  List<TreeRow> of(
    List<ProfilerNode> roots, {
    required int samples,
    required Set<String> open,
    required Set<String> unfolded,
    required String query,
  }) {
    if (identical(roots, _roots) &&
        identical(open, _open) &&
        identical(unfolded, _unfolded) &&
        query == _query) {
      return _rows;
    }
    _roots = roots;
    _open = open;
    _unfolded = unfolded;
    _query = query;
    return _rows = <TreeRow>[
      for (final CallTreeRow call in flattenCallTree(
        roots,
        samples: samples,
        expanded: open,
        query: query,
      )) ...<TreeRow>[
        TreeRow(idOf(call.key), call),
        if (call.node.isCollapsed && unfolded.contains(call.key))
          for (final (int index, String frame) in call.node.collapsed.indexed)
            TreeRow('${idOf(call.key)}-$index', call, frame: frame),
      ],
    ];
  }
}
