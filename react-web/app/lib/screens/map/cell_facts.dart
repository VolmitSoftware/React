/// What the dock says about the picked cell and about the colours, for the
/// live map and for a saved one.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/heatmap.dart';
import '../../model/heatmap_text.dart';
import '../../model/units.dart';
import '../../plot/palette.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'map_plane.dart';

class CellFacts extends StatelessWidget {
  const CellFacts({
    required this.plane,
    required this.unit,
    required this.onCopy,
    super.key,
  });

  final MapPlane plane;
  final String? Function() unit;
  final VoidCallback onCopy;

  static const BoxStyle _none = BoxStyle(
    padding: Insets.symmetric(vertical: Length.px(8), horizontal: Length.px(8)),
  );
  static const BoxStyle _copy = BoxStyle(
    display: BoxDisplay.flex,
    padding: Insets.symmetric(vertical: Length.px(8), horizontal: Length.px(8)),
  );

  @override
  Widget build(BuildContext context) => Follow<(HeatmapTarget?, HeatmapCell?)>(
    of: <Watchable>[plane],
    pick: () => switch (plane.picked) {
      final HeatmapTarget cell => (cell, plane.cellOf(cell)),
      null => (null, null),
    },
    builder: (BuildContext context, (HeatmapTarget?, HeatmapCell?) now) {
      final HeatmapTarget? cell = now.$1;
      if (cell == null) {
        return StyledBox.text(
          reactorText(CodeText.mapPickCell),
          styles: <BoxStyle>[
            _none,
            BoxStyle(color: WorkColors.of(context).muted),
          ],
        );
      }
      String score(double Function(HeatmapCell cell) of) => switch (now.$2) {
        final HeatmapCell cell => withUnit(of(cell).toStringAsFixed(2), unit()),
        null => reactorText(CodeText.mapNoCellSamples),
      };
      return StyledBox(
        children: <Widget>[
          DockPart.plain(
            rows: <Widget>[
              FactRow(
                reactorText(CodeText.mapBlocks),
                heatmapBlockText(
                  cell.originChunkX,
                  cell.originChunkZ,
                  cell.sizeChunks,
                ),
              ),
              FactRow(
                reactorText(CodeText.mapRegion),
                heatmapRegionText(
                  cell.originChunkX,
                  cell.originChunkZ,
                  cell.sizeChunks,
                ),
              ),
              FactRow(
                reactorText(CodeText.mapPeak),
                score((HeatmapCell cell) => cell.score),
              ),
              FactRow(
                reactorText(CodeText.mapAverage),
                score((HeatmapCell cell) => cell.averageScore),
              ),
              FactRow(
                reactorText(CodeText.profilerSamples),
                groupThousands(now.$2?.samples ?? 0),
              ),
            ],
          ),
          StyledBox(
            styles: const <BoxStyle>[_copy],
            children: <Widget>[
              Button.outline(
                label: reactorText(CodeText.heatmapCopyPosition),
                icon: ArcaneIcon.copy(size: IconSize.sm),
                onPressed: onCopy,
              ),
            ],
          ),
        ],
      );
    },
  );
}

/// The colours from the lowest to the highest score.
class MapLegend extends StatelessWidget {
  const MapLegend({required this.plane, required this.unit, super.key});

  final MapPlane plane;
  final String? Function() unit;

  static const BoxStyle _box = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(6),
    padding: Insets.symmetric(vertical: Length.px(4), horizontal: Length.px(8)),
  );
  static const BoxStyle _ramp = BoxStyle(
    height: Length.px(12),
    corners: BoxCorners.all(Length.px(2)),
  );
  static const BoxStyle _ends = BoxStyle(
    display: BoxDisplay.flex,
    justify: BoxAlign.spaceBetween,
    columnGap: Length.px(8),
    tabularFigures: true,
  );
  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
  );
  static const BoxStyle _swatch = BoxStyle(
    width: Length.px(16),
    height: Length.px(16),
    shrink: 0,
    corners: BoxCorners.all(Length.px(2)),
  );

  @override
  Widget build(BuildContext context) {
    final MapPalette palette = WorkColors.of(context).dark
        ? MapPalette.dark
        : MapPalette.light;
    final int last = palette.ramp.length - 1;
    return StyledBox(
      children: <Widget>[
        WorkHeading(reactorText(CodeText.mapLegend), tag: BoxTag.h3),
        StyledBox(
          styles: const <BoxStyle>[_box],
          children: <Widget>[
            Follow<(String, String)?>(
              of: <Watchable>[plane],
              pick: () => switch (_scale) {
                final HeatmapScale scale => heatmapScaleText(scale, unit()),
                null => null,
              },
              builder: (BuildContext context, (String, String)? ends) =>
                  ends == null
                  ? nothing
                  : StyledBox(
                      reading: BoxReading.leftToRight,
                      children: <Widget>[
                        StyledBox(
                          semantics: BoxSemantics.decoration,
                          styles: <BoxStyle>[
                            _ramp,
                            BoxStyle(
                              keepsColors: true,
                              fills: <BoxFill>[
                                LinearFill(90, <ColorStop>[
                                  for (final (int step, Color color)
                                      in palette.ramp.indexed)
                                    ColorStop(
                                      color,
                                      Length.percent(step * 100 / last),
                                    ),
                                ]),
                              ],
                            ),
                          ],
                        ),
                        StyledBox(
                          styles: const <BoxStyle>[_ends],
                          children: <Widget>[
                            StyledBox.text(ends.$1),
                            StyledBox.text(ends.$2),
                          ],
                        ),
                      ],
                    ),
            ),
            Follow<HeatmapCell?>(
              of: <Watchable>[plane],
              pick: () => switch (_scale) {
                final HeatmapScale scale when !scale.flat => scale.hottest,
                _ => null,
              },
              builder: (BuildContext context, HeatmapCell? cell) =>
                  cell == null ? nothing : _hottest(palette, cell),
            ),
            StyledBox(
              styles: const <BoxStyle>[_line],
              children: <Widget>[
                StyledBox(
                  semantics: BoxSemantics.decoration,
                  styles: <BoxStyle>[
                    _swatch,
                    BoxStyle(
                      keepsColors: true,
                      background: palette.empty,
                      fills: <BoxFill>[_hatch(palette)],
                    ),
                  ],
                ),
                StyledBox.text(reactorText(CodeText.mapNoCellSamples)),
              ],
            ),
          ],
        ),
      ],
    );
  }

  HeatmapScale? get _scale => switch (plane.grid) {
    final HeatmapGrid grid => HeatmapScale.of(grid),
    null => null,
  };

  /// The ring that the hottest cell has on the map, and the way to it.
  Widget _hottest(MapPalette palette, HeatmapCell cell) => StyledBox(
    styles: const <BoxStyle>[_line],
    children: <Widget>[
      StyledBox(
        semantics: BoxSemantics.decoration,
        styles: <BoxStyle>[
          _swatch,
          BoxStyle(
            keepsColors: true,
            background: palette.ramp.last,
            padding: const Insets.all(Length.px(2)),
          ),
        ],
        children: <Widget>[
          StyledBox(
            styles: <BoxStyle>[
              BoxStyle(
                height: Length.full,
                border: BoxLines.all(BoxLine(1, palette.text)),
              ),
            ],
          ),
        ],
      ),
      Button.link(
        label: heatmapChunkText(cell.x, cell.z, cell.sizeChunks),
        onPressed: () => plane.pick((x: cell.x, z: cell.z)),
      ),
    ],
  );

  /// The same slanted lines as on the map.
  static LinearFill _hatch(MapPalette palette) {
    final Color line = palette.text.withOpacity(.3);
    final Color none = palette.text.withOpacity(0);
    return LinearFill(
      135,
      <ColorStop>[
        ColorStop(line, const Length.percent(12)),
        ColorStop(none, const Length.percent(12)),
        ColorStop(none, const Length.percent(50)),
        ColorStop(line, const Length.percent(50)),
        ColorStop(line, const Length.percent(62)),
        ColorStop(none, const Length.percent(62)),
      ],
      place: const FillPlace(
        width: Length.px(8),
        height: Length.px(8),
        repeat: true,
      ),
    );
  }
}
