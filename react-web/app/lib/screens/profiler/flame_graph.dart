import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/call_tree.dart';
import '../../model/flame_layout.dart';
import '../../model/profiler.dart';
import '../../plot/palette.dart';
import '../../ui/ui.dart';
import 'flame_crumbs.dart';
import 'profile_parts.dart';
import 'profile_source.dart';
import 'profile_words.dart';

typedef _Now = (
  List<ProfilerNode>,
  List<String> zoom,
  String query,
  ProfilePick?,
);

/// The call tree as boxes, as wide as the time that is spent in them.
class FlameGraph extends StatefulWidget {
  const FlameGraph(this.source, {super.key});

  final ProfileSource source;

  @override
  State<FlameGraph> createState() => _FlameGraphState();
}

class _FlameGraphState extends State<FlameGraph> {
  static const String _box = 'profile-flame';
  static const int _maxRows = 40;
  static const double _minWidth = .004;

  List<FlameBox> _boxes = const <FlameBox>[];
  ProfilerNode _root = flameRoot(ProfilerTree.empty, '');

  /// The box that the keys are at, by the names of the frames down to it.
  List<String> _at = const <String>[];
  bool _focused = false;

  ProfileSource get _source => widget.source;

  _Now _now() =>
      (_source.roots, _source.zoom, _source.flameQuery, _source.pick);

  void _layOut(_Now now) {
    _root = flameRoot(
      ProfilerTree(_source.samples, now.$1),
      reactorText(CodeText.profilerThreadsAll),
    );
    _boxes = layoutFlame(
      _root,
      focus: flamePathOf(_root, now.$2),
      minWidth: _minWidth,
      maxRows: _maxRows,
    );
  }

  List<String> _namesOf(FlameBox box) => <String>[
    for (final ProfilerNode node in flameTrail(_root, box.path).skip(1))
      node.method,
  ];

  static bool _same(List<int> a, List<int> b) {
    if (a.length != b.length) return false;
    for (int index = 0; index < a.length; index++) {
      if (a[index] != b[index]) return false;
    }
    return true;
  }

  /// The place of the box that the keys are at. The one on top when a refresh
  /// or the zoom has taken it away.
  int get _index {
    final List<int> path = flamePathOf(_root, _at);
    final int found = _boxes.indexWhere(
      (FlameBox box) => _same(box.path, path),
    );
    return found < 0 ? 0 : found;
  }

  static bool _isMethod(FlameBox box) =>
      box.path.length > 1 && !box.node.isCollapsed && !box.node.isOther;

  /// Into a box, and from the one on top a frame out.
  void _press(FlameBox box) {
    _at = _namesOf(box);
    if (_isMethod(box)) {
      _source.pick = PickedMethod(
        box.node.method,
        owner: box.node.owner,
        plugin: box.node.ownerName,
      );
    }
    if (box.depth == 0) {
      _out();
    } else if (box.node.children.isNotEmpty) {
      _source.zoom = _at;
    } else {
      setState(() {});
    }
  }

  void _out() {
    final List<String> zoom = _source.zoom;
    if (zoom.isEmpty) return;
    _at = zoom;
    _source.zoom = zoom.sublist(0, zoom.length - 1);
  }

  void _moveTo(int index) {
    setState(() => _at = _namesOf(_boxes[index]));
    final PageWindow window = PageWindow.of(context);
    window.afterBuild(() => window.reveal('$_box-$_index', nearest: true));
  }

  bool _onKey(KeyPress press) {
    if (press.alt || press.control || press.meta || _boxes.isEmpty) {
      return false;
    }
    final int index = _index;
    final FlameBox here = _boxes[index];
    switch (press.key) {
      case BoxKey.enter || BoxKey.space:
        _press(here);
      case BoxKey.backspace:
        _out();
      case BoxKey.arrowUp || BoxKey.arrowDown:
        final int down = press.key == BoxKey.arrowDown ? 1 : -1;
        // The box over it, or the first one under it.
        final int next = _boxes.indexWhere(
          (FlameBox box) =>
              box.depth == here.depth + down &&
              (down > 0
                  ? box.x >= here.x - 1e-9 && box.x < here.x + here.width - 1e-9
                  : box.x <= here.x + 1e-9 &&
                        box.x + box.width > here.x + 1e-9),
        );
        if (next >= 0) _moveTo(next);
      case BoxKey.arrowLeft || BoxKey.arrowRight:
        final bool forward = press.key == BoxKey.arrowRight;
        final List<int> row = <int>[
          for (final (int place, FlameBox box) in _boxes.indexed)
            if (box.depth == here.depth) place,
        ]..sort((int a, int b) => _boxes[a].x.compareTo(_boxes[b].x));
        final int next = row.indexOf(index) + (forward ? 1 : -1);
        if (next >= 0 && next < row.length) _moveTo(row[next]);
      case BoxKey.home:
        _moveTo(0);
      default:
        return false;
    }
    return true;
  }

  @override
  Widget build(BuildContext context) => Follow<_Now>(
    of: <ProfileSource>[_source],
    pick: _now,
    builder: (BuildContext context, _Now now) {
      _layOut(now);
      final List<int> focus = flamePathOf(_root, now.$2);
      final String needle = now.$3.trim().toLowerCase();
      final int hits = needle.isEmpty
          ? 0
          : _boxes
                .where((FlameBox box) => callTreeMatches(box.node, needle))
                .length;
      return StyledBox(
        styles: const <BoxStyle>[profileColumn],
        children: <Widget>[
          ProfileBar(
            _source,
            filter: MethodFilter(
              id: 'profile-flame-filter',
              value: now.$3,
              matches: hits,
              onChanged: (String text) => _source.flameQuery = text,
            ),
            beside: <Widget>[
              FlameCrumbs(
                trail: flameTrail(_root, focus),
                onPick: (int depth) {
                  _at = now.$2.take(depth + 1).toList();
                  _source.zoom = now.$2.take(depth).toList();
                },
              ),
            ],
          ),
          WorkScroll(
            id: '$_box-scroll',
            padding: textInset,
            child: Measured<double>(
              id: '$_box-width',
              // Fifty pixels are one step, so that a drag of the dock does
              // not build every box for each pixel.
              pick: (double? width) => ((width ?? 0) / 50).floor() * 50,
              builder: (BuildContext context, double width) =>
                  _graph(context, width, needle, now.$4),
            ),
          ),
        ],
      );
    },
  );

  Widget _graph(
    BuildContext context,
    double width,
    String needle,
    ProfilePick? pick,
  ) {
    if (_boxes.isEmpty || _root.total == 0) {
      return WorkEmpty(title: reactorText(CodeText.profilerNoSamples));
    }
    final int at = _index;
    final int rows = flameRows(_boxes);
    return StyledBox(
      id: _box,
      tabIndex: 0,
      onKey: _onKey,
      onFocus: (bool within) => setState(() => _focused = within),
      reading: BoxReading.leftToRight,
      semantics: BoxSemantics(
        role: BoxRole.grid,
        label: reactorText(CodeText.profilerFlameGraph),
        activeChild: '$_box-$at',
      ),
      styles: const <BoxStyle>[BoxStyle(shrink: 0, outline: BoxLine.none)],
      children: <Widget>[
        for (int depth = 0; depth < rows; depth++)
          StyledBox(
            key: ValueKey<int>(depth),
            semantics: const BoxSemantics(role: BoxRole.row),
            styles: const <BoxStyle>[_Look.row],
            children: <Widget>[
              for (final (int index, FlameBox box) in _boxes.indexed)
                if (box.depth == depth)
                  _frame(
                    context,
                    index,
                    box,
                    width,
                    faded:
                        needle.isNotEmpty && !callTreeMatches(box.node, needle),
                    picked: switch (pick) {
                      PickedMethod(:final String method) =>
                        method == box.node.method,
                      _ => false,
                    },
                    here: index == at,
                  ),
            ],
          ),
      ],
    );
  }

  Widget _frame(
    BuildContext context,
    int index,
    FlameBox box,
    double width, {
    required bool faded,
    required bool picked,
    required bool here,
  }) {
    final WorkColors c = WorkColors.of(context);
    final SeriesPalette palette = SeriesPalette.of(context);
    final ProfilerNode node = box.node;
    final Color ground = node.owner.isEmpty || node.isOther
        ? palette.other
        : palette.at(_source.partOf(node.owner)?.color ?? -1);
    final double room = box.width * width;
    final String name = nodeName(node);
    final String label = flameLabel(
      node.isCollapsed || node.isOther || box.path.length < 2
          ? name
          : node.method,
      room,
    );
    final bool rings = here && _focused && PageWindow.of(context).showsFocus;
    return StyledBox(
      key: ValueKey<String>(box.path.join('.')),
      id: '$_box-$index',
      title: nodeText(node, _source.samples),
      onTap: () => _press(box),
      semantics: BoxSemantics(
        role: BoxRole.gridCell,
        label: nodeText(node, _source.samples).split('\n').first,
        selected: picked,
      ),
      styles: <BoxStyle>[
        _Look.box,
        if (faded) _Look.faded,
        if (rings || picked) _Look.over,
      ],
      moving: BoxStyle(
        left: Length.percent(box.x * 100),
        width: Length.percent(box.width * 100),
      ),
      children: <Widget>[
        StyledBox(
          tag: BoxTag.span,
          styles: <BoxStyle>[
            _Look.fill,
            BoxStyle(
              background: ground.withOpacity(picked ? .55 : .28),
              outline: rings
                  ? BoxLine(2, c.ring)
                  : picked
                  ? BoxLine(1, c.ink)
                  : null,
              on: <BoxOn>[
                BoxOn(
                  BoxWhen.hovered,
                  BoxStyle(background: ground.withOpacity(.45)),
                ),
              ],
            ),
          ],
          children: <Widget>[if (label.isNotEmpty) TextRun(label)],
        ),
      ],
    );
  }
}

abstract final class _Look {
  static const BoxStyle row = BoxStyle(
    position: BoxPosition.relative,
    height: Length.px(20),
  );

  /// A pixel of the ground stays between two boxes.
  static const BoxStyle box = BoxStyle(
    position: BoxPosition.absolute,
    height: Length.full,
    padding: Insets.only(right: Length.px(1), bottom: Length.px(1)),
    cursor: BoxCursor.pointer,
  );
  static const BoxStyle faded = BoxStyle(opacity: .3);

  /// The line around a box shows over its neighbours.
  static const BoxStyle over = BoxStyle(layer: 1);
  static const BoxStyle fill = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    height: Length.full,
    width: Length.full,
    overflowX: BoxOverflow.hidden,
    overflowY: BoxOverflow.hidden,
    whiteSpace: WhiteSpace.nowrap,
    corners: BoxCorners.all(Length.px(2)),
    padding: Insets.symmetric(horizontal: Length.px(4)),
    fontSize: Length.rem(.6875),
    outlineGap: -1,
  );
}
