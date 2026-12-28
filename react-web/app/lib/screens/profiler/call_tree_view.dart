import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/place_view.dart' show HeaderAction;
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/profiler.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'profile_parts.dart';
import 'profile_source.dart';
import 'profile_words.dart';
import 'tree_rows.dart';

/// What calls what, the busiest first.
class CallTreeView extends StatefulWidget {
  const CallTreeView(this.source, {super.key});

  final ProfileSource source;

  @override
  State<CallTreeView> createState() => _CallTreeViewState();
}

typedef _Now = (
  List<ProfilerNode>,
  Set<String> open,
  Set<String> unfolded,
  String query,
  ProfilePick?,
  (String, String)? only,
  bool finds,
  bool phone,
);

class _CallTreeViewState extends State<CallTreeView> {
  static const String _table = 'profile-tree';
  static const String _filter = 'profile-tree-filter';

  final TreeRows _rows = TreeRows();
  final WorkListPlace _place = WorkListPlace();

  /// The row that is the pick. A method can stand in many.
  String? _at;

  /// The row that somebody was led to, with a new number for each time.
  (String, int)? _lit;

  ProfileSource get _source => widget.source;

  void _press(TreeRow row, {bool toggles = false}) {
    if (row.isFrame) return;
    if (row.folds) {
      _source.setUnfolded(
        row.call.key,
        !_source.unfolded.contains(row.call.key),
      );
      return;
    }
    final bool here = row.id == _at || !row.isMethod;
    final bool? open = row.open;
    if (row.isMethod) {
      _at = row.id;
      _source.pick = PickedMethod(
        row.call.node.method,
        owner: row.call.node.owner,
        plugin: row.call.node.ownerName,
      );
    }
    // The first press on an open row only picks it.
    if (open != null && (!open || here || toggles)) {
      _source.setOpen(row.call.key, !open);
    }
  }

  bool _onKey(KeyPress press, TreeRow row) {
    if (press.key != BoxKey.enter && press.key != BoxKey.space) return false;
    _press(row, toggles: true);
    return true;
  }

  /// Brings the row on screen that the dock has led to.
  void _find(BuildContext context, List<TreeRow> rows) {
    final String? key = _source.takeFound();
    if (key == null) return;
    final String id = _rows.idOf(key);
    _at = id;
    _lit = (id, (_lit?.$2 ?? 0) + 1);
    final PageWindow window = PageWindow.of(context);
    if (rows.length > WorkTable.longFrom) {
      _place.show('$_table-$id');
    } else {
      window.afterBuild(() => window.reveal('$_table-$id', nearest: true));
    }
  }

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[profileColumn],
    children: <Widget>[
      Follow<(String, bool)>(
        of: <ProfileSource>[_source],
        pick: () => (_source.treeQuery, _source.open.isEmpty),
        builder: (BuildContext context, (String, bool) now) => ProfileBar(
          _source,
          filter: MethodFilter(
            id: _filter,
            value: now.$1,
            onChanged: (String text) => _source.treeQuery = text,
          ),
          tools: <Widget>[
            ActionButton(
              HeaderAction(
                reactorText(CodeText.profilerCloseAll),
                icon: ArcaneIcon.chevronsDownUp,
                onPressed: now.$2 ? null : _source.closeAll,
              ),
              iconOnly: ReactConsole.of(context).frame.fit == FrameFit.phone,
            ),
          ],
        ),
      ),
      PlaceScroll(
        id: '$_table-scroll',
        child: Follow<_Now>(
          of: <Watchable>[_source, ReactConsole.of(context).frame],
          pick: () => (
            _source.roots,
            _source.open,
            _source.unfolded,
            _source.treeQuery,
            _source.pick,
            _source.only,
            _source.finds,
            ReactConsole.of(context).frame.fit == FrameFit.phone,
          ),
          builder: _tree,
        ),
      ),
    ],
  );

  Widget _tree(BuildContext context, _Now now) {
    final List<TreeRow> rows = _rows.of(
      now.$1,
      samples: _source.samples,
      open: now.$2,
      unfolded: now.$3,
      query: now.$4,
    );
    if (now.$7) _find(context, rows);
    final bool stillPicked = switch (now.$5) {
      PickedMethod(:final String method) => rows.any(
        (TreeRow row) => row.id == _at && row.call.node.method == method,
      ),
      _ => false,
    };
    return WorkTable<TreeRow>(
      id: _table,
      label: reactorText(CodeText.profilerCallTree),
      columns: _columns(context, now.$6?.$1, phone: now.$8),
      rows: rows,
      keyOf: (TreeRow row) => row.id,
      active: stillPicked ? _at : null,
      // The rows are in the order of the tree, which holds under the pointer.
      arrangedBy: rows,
      depthOf: (TreeRow row) => row.depth,
      expanded: (TreeRow row) => row.open,
      onExpand: (TreeRow row, bool open) => _source.setOpen(row.call.key, open),
      onOpen: _press,
      onKey: _onKey,
      place: _place,
      lit: (TreeRow row) => row.id == _lit?.$1 ? _lit : null,
      empty: noMethod(
        now.$4,
        _filter,
        (String text) => _source.treeQuery = text,
      ),
    );
  }

  List<TableColumn<TreeRow>> _columns(
    BuildContext context,
    String? only, {
    required bool phone,
  }) => <TableColumn<TreeRow>>[
    TableColumn<TreeRow>(
      'method',
      reactorText(CodeText.profilerMethod),
      text: (TreeRow row) =>
          row.frame ??
          (row.isMethod ? row.call.node.method : nodeName(row.call.node)),
      cell: (TreeRow row) => _name(context, row, only),
      width: 300,
      share: 1,
    ),
    TableColumn<TreeRow>(
      'plugin',
      ownerWord(_source),
      text: (TreeRow row) => row.isMethod ? row.call.node.ownerName : '',
      cell: (TreeRow row) => row.isMethod
          ? OwnerName(
              row.call.node.ownerName,
              _source.partOf(row.call.node.owner),
            )
          : nothing,
      priority: 3,
      width: 120,
    ),
    TableColumn<TreeRow>(
      'self',
      reactorText(CodeText.profilerSelf),
      text: (TreeRow row) =>
          row.isFrame ? '' : profilerPercentText(row.call.selfShare * 100),
      priority: 2,
      width: 60,
      end: true,
    ),
    TableColumn<TreeRow>(
      'total',
      reactorText(CodeText.profilerTotal),
      text: (TreeRow row) =>
          row.isFrame ? '' : profilerPercentText(row.call.totalShare * 100),
      cell: phone
          ? null
          : (TreeRow row) =>
                row.isFrame ? nothing : ShareCell(row.call.totalShare * 100),
      priority: 1,
      width: phone ? 60 : ShareCell.width,
      end: phone,
    ),
  ];

  static Widget _name(BuildContext context, TreeRow row, String? only) {
    final WorkColors c = WorkColors.of(context);
    if (row.frame case final String frame) {
      return StyledBox.text(
        frame,
        styles: <BoxStyle>[
          oneLine,
          BoxStyle(color: c.muted),
        ],
      );
    }
    final ProfilerNode node = row.call.node;
    final List<BoxStyle> styles = <BoxStyle>[
      if (row.call.match)
        BoxStyle(color: c.warning, weight: 600)
      else if (only != null && node.owner == only)
        const BoxStyle(weight: 600)
      else if (!row.isMethod && row.call.depth > 0)
        BoxStyle(color: c.muted),
    ];
    return row.isMethod
        ? MethodName(node.method, styles: styles)
        : StyledBox.text(
            nodeName(node),
            styles: <BoxStyle>[oneLine, ...styles],
          );
  }
}
