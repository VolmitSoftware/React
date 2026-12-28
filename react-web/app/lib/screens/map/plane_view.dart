/// A map with its tools and the line that says what is under the pointer.
/// The live map and a saved one are this same view.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/heatmap.dart';
import '../../model/heatmap_text.dart';
import '../../model/units.dart';
import '../../plot/palette.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'map_drawing.dart' show MapField;
import 'map_plane.dart';
import 'map_surface.dart';

const String mapBox = 'map';

class PlaneView extends StatefulWidget {
  const PlaneView({
    required this.plane,
    required this.name,
    required this.unit,
    required this.dock,
    required this.onCopy,
    this.over,
    super.key,
  });

  final MapPlane plane;

  /// What the map shows, such as "Entity pressure".
  final String name;

  /// The unit of the scores.
  final String? Function() unit;

  /// The dock that says more about the picked cell.
  final String dock;
  final VoidCallback onCopy;

  /// What stands in the middle, such as why there are no cells.
  final Widget? over;

  @override
  State<PlaneView> createState() => _PlaneViewState();
}

class _PlaneViewState extends State<PlaneView> {
  late final VoidCallback _stop;

  MapPlane get _plane => widget.plane;

  @override
  void initState() => _stop = PageWindow.of(context).onSize(mapBox, _measure);

  @override
  void dispose() => _stop();

  void _measure() {
    if (!mounted) return;
    final BoxArea? area = PageWindow.of(context).areaOf(mapBox);
    if (area != null) _plane.measure(area.width, area.height);
  }

  bool _onKey(KeyPress press) {
    if (press.alt || press.control || press.meta) return false;
    if (press.character == '+' || press.character == '=') {
      _plane.zoom(2);
      return true;
    }
    if (press.character == '-') {
      _plane.zoom(.5);
      return true;
    }
    final (int, int)? way = switch (press.key) {
      BoxKey.arrowUp => (0, -1),
      BoxKey.arrowDown => (0, 1),
      BoxKey.arrowLeft => (-1, 0),
      BoxKey.arrowRight => (1, 0),
      _ => null,
    };
    if (way case (final int columns, final int rows)) {
      press.shift ? _plane.pan(columns, rows) : _plane.step(columns, rows);
      return true;
    }
    switch (press.key) {
      case BoxKey.home:
        _plane.goToSpawn();
      case BoxKey.enter when _plane.picked != null:
        widget.onCopy();
      default:
        return false;
    }
    return true;
  }

  @override
  Widget build(BuildContext context) {
    final MapPalette palette = WorkColors.of(context).dark
        ? MapPalette.dark
        : MapPalette.light;
    final MapWords words = MapWords(
      spawn: reactorText(CodeText.mapSpawn),
      border: reactorText(CodeText.mapWorldBorder),
    );
    return StyledBox(
      styles: <BoxStyle>[
        _Look.place,
        BoxStyle(background: palette.ground),
      ],
      children: <Widget>[
        Follow<String>(
          of: <Watchable>[_plane],
          pick: () => switch (_plane.picked) {
            final HeatmapTarget cell => _spoken(cell),
            null => '',
          },
          builder: (BuildContext context, String cell) => StyledBox(
            id: mapBox,
            tabIndex: 0,
            onKey: _onKey,
            semantics: BoxSemantics(
              role: BoxRole.grid,
              label: reactorText(CodeText.mapNorthUp, <String, Object?>{
                'map': widget.name,
              }),
              activeChild: cell.isEmpty ? null : 'map-cell',
            ),
            styles: const <BoxStyle>[_Look.surface],
            children: <Widget>[
              WorkMemo(
                inputs: (_plane, palette, words.spawn, words.border),
                builder: () => _surface(palette, words),
              ),
              if (cell.isNotEmpty)
                StyledBox(
                  semantics: const BoxSemantics(role: BoxRole.row),
                  styles: const <BoxStyle>[BoxStyle.spokenOnly],
                  children: <Widget>[
                    StyledBox.text(
                      cell,
                      id: 'map-cell',
                      semantics: const BoxSemantics(
                        role: BoxRole.gridCell,
                        selected: true,
                        live: BoxLive.polite,
                      ),
                    ),
                  ],
                ),
            ],
          ),
        ),
        ?widget.over,
        Follow<bool>(
          of: <Watchable>[_plane, ReactConsole.of(context).frame],
          pick: () =>
              ReactConsole.of(context).frame.fit == FrameFit.phone &&
              _plane.picked != null,
          builder: (BuildContext context, bool lifted) =>
              _Tools(_plane, lifted: lifted),
        ),
        _Readout(widget),
      ],
    );
  }

  Widget _surface(MapPalette palette, MapWords words) =>
      Follow<(MapSight?, HeatmapGrid?, HeatmapTarget?, HeatmapTarget?)>(
        of: <Watchable>[_plane],
        pick: () => (_plane.sight, _plane.grid, _plane.picked, _plane.hovered),
        builder:
            (
              BuildContext context,
              (MapSight?, HeatmapGrid?, HeatmapTarget?, HeatmapTarget?) now,
            ) => switch (now.$1) {
              null => nothing,
              final MapSight sight => MapBox(
                MapSurface(
                  frame: MapFrame(
                    sight: sight,
                    grid: now.$2,
                    border: _plane.border,
                    spawn: _plane.spawn,
                    picked: now.$3,
                    lit: now.$4,
                    words: words,
                  ),
                  palette: palette,
                  onMove: _plane.moveTo,
                  onHover: _plane.hover,
                  onPick: _plane.pick,
                ),
              ),
            },
      );

  /// "Chunk 3, -2, 7.00 ms".
  String _spoken(HeatmapTarget cell) =>
      '${cellTitle(cell)}, ${scoreText(_plane.cellOf(cell), widget.unit())}';
}

/// How to look at the map without a wheel or two fingers.
class _Tools extends StatelessWidget {
  const _Tools(this.plane, {required this.lifted});

  final MapPlane plane;

  /// Leaves room for the line on the lower edge.
  final bool lifted;

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: <BoxStyle>[_Look.foot, if (lifted) _Look.lifted],
    children: <Widget>[
      StyledBox(
        styles: const <BoxStyle>[_Look.catches],
        children: <Widget>[
          Follow<(bool, bool, bool, bool)>(
            of: <Watchable>[plane],
            pick: () => (
              plane.view?.isClosest ?? true,
              plane.view?.isWidest ?? true,
              plane.spawn != null,
              plane.border != null,
            ),
            builder: (BuildContext context, (bool, bool, bool, bool) now) =>
                WorkIsland(
                  children: <Widget>[
                    _tool(
                      CodeText.heatmapsZoomIn,
                      ArcaneIcon.plus,
                      now.$1 ? null : () => plane.zoom(2),
                    ),
                    _tool(
                      CodeText.heatmapsZoomOut,
                      ArcaneIcon.minus,
                      now.$2 ? null : () => plane.zoom(.5),
                    ),
                    _tool(
                      CodeText.mapGoToSpawn,
                      ArcaneIcon.locateFixed,
                      now.$3 ? plane.goToSpawn : null,
                    ),
                    ActionButton(
                      HeaderAction(
                        reactorText(CodeText.mapShowBorder),
                        icon: ArcaneIcon.scan,
                        reason: now.$3 && !now.$4
                            ? reactorText(CodeText.mapNoBorder)
                            : null,
                        onPressed: now.$4 ? plane.showBorder : null,
                      ),
                      iconOnly: true,
                    ),
                  ],
                ),
          ),
        ],
      ),
    ],
  );

  static Widget _tool(CodeText name, IconData icon, VoidCallback? run) =>
      ActionButton(
        HeaderAction(reactorText(name), icon: icon, onPressed: run),
        iconOnly: true,
      );
}

/// The cell under the pointer, or the picked one while the dock is away.
class _Readout extends StatelessWidget {
  const _Readout(this.view);

  final PlaneView view;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final MapPlane plane = view.plane;
    return Follow<(bool, bool, HeatmapTarget?, String)>(
      of: <Watchable>[plane, console.frame, console.layout],
      pick: () {
        final FrameFit fit = console.frame.fit;
        final bool docked =
            fit == FrameFit.wide &&
            console.layout.dockOpen(view.dock, otherwise: true);
        final HeatmapTarget? hovered = fit == FrameFit.phone
            ? null
            : plane.hovered;
        final HeatmapTarget? cell = hovered ?? (docked ? null : plane.picked);
        return (
          fit == FrameFit.phone,
          hovered == null,
          cell,
          cell == null ? '' : scoreText(plane.cellOf(cell), view.unit()),
        );
      },
      builder:
          (BuildContext context, (bool, bool, HeatmapTarget?, String) now) {
            final HeatmapTarget? cell = now.$3;
            if (cell == null) return nothing;
            final Widget line = StyledBox(
              // The picked cell is spoken by the map itself.
              semantics: now.$2
                  ? const BoxSemantics()
                  : BoxSemantics.decoration,
              styles: const <BoxStyle>[_Look.line],
              children: <Widget>[
                StyledBox.text(
                  cellTitle(cell),
                  styles: const <BoxStyle>[oneLine],
                ),
                StyledBox.text(
                  now.$4,
                  reading: sideFor(context, now.$4),
                  styles: const <BoxStyle>[_Look.score],
                ),
                // On a phone it is the tab above the map.
                if (now.$2 && !now.$1)
                  Button.ghost(
                    label: reactorText(CodeText.details),
                    onPressed: () => console.frame.showDock(view.dock),
                  ),
              ],
            );
            if (now.$1) {
              return StyledBox(
                styles: <BoxStyle>[
                  _Look.edge,
                  BoxStyle(background: WorkColors.of(context).panel),
                ],
                children: <Widget>[line],
              );
            }
            return StyledBox(
              styles: const <BoxStyle>[_Look.foot, _Look.atEnd],
              children: <Widget>[
                // What follows the pointer must not stand in its way.
                StyledBox(
                  styles: <BoxStyle>[if (now.$2) _Look.catches],
                  children: <Widget>[
                    WorkIsland(children: <Widget>[line]),
                  ],
                ),
              ],
            );
          },
    );
  }
}

String cellTitle(HeatmapTarget cell) =>
    heatmapChunkText(cell.originChunkX, cell.originChunkZ, cell.sizeChunks);

/// The highest score of [cell] with its unit.
String scoreText(HeatmapCell? cell, String? unit) => cell == null
    ? reactorText(CodeText.mapNoCellSamples)
    : withUnit(cell.score.toStringAsFixed(2), unit);

abstract final class _Look {
  static const BoxStyle place = BoxStyle(
    position: BoxPosition.relative,
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    minWidth: Length.zero,
    minHeight: Length.zero,
    overflowX: BoxOverflow.hidden,
    overflowY: BoxOverflow.hidden,
  );
  static const BoxStyle surface = BoxStyle(
    position: BoxPosition.absolute,
    top: Length.zero,
    bottom: Length.zero,
    left: Length.zero,
    right: Length.zero,
  );

  /// Over the lower edge of the map, beside the chunk numbers.
  static const BoxStyle foot = BoxStyle(
    position: BoxPosition.absolute,
    left: Length.px(MapField.left + 10),
    right: Length.px(12),
    bottom: Length.px(12),
    display: BoxDisplay.flex,
    catchesPointer: false,
  );
  static const BoxStyle atEnd = BoxStyle(justify: BoxAlign.end);
  static const BoxStyle catches = BoxStyle(catchesPointer: true);
  static const BoxStyle line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(10),
    minWidth: Length.zero,
    minHeight: Length.px(28),
    padding: Insets.symmetric(horizontal: Length.px(6)),
  );
  static const BoxStyle edge = BoxStyle(
    position: BoxPosition.absolute,
    left: Length.zero,
    right: Length.zero,
    bottom: Length.zero,
    minHeight: Length.px(44),
    padding: Insets.symmetric(horizontal: Length.px(12)),
  );
  static const BoxStyle lifted = BoxStyle(bottom: Length.px(56));

  static const BoxStyle score = BoxStyle(
    weight: 600,
    tabularFigures: true,
    whiteSpace: WhiteSpace.nowrap,
  );
}
