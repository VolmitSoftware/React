/// The picture of the map. The browser paints it; what is in it is worked out
/// in `map_drawing.dart`, so that a test can read it.
library;

import 'package:arcane_ui/arcane_ui.dart';

import '../../model/heatmap.dart';
import '../../plot/palette.dart';
import 'map_viewport.dart';

export 'map_viewport.dart' show MapSight, MapSpot;

const Slot<MapSurface> mapSlot = Slot<MapSurface>('react.map');

/// Everything that one picture shows.
final class MapFrame {
  const MapFrame({
    required this.sight,
    this.grid,
    this.border,
    this.picked,
    this.lit,
    this.spawn,
    this.words = const MapWords(),
  });

  final MapSight sight;
  final HeatmapGrid? grid;
  final HeatmapWorldBorder? border;
  final HeatmapTarget? picked;

  /// The cell under the pointer.
  final HeatmapTarget? lit;
  final MapSpot? spawn;
  final MapWords words;
}

/// The names in the picture, in the language of the page.
final class MapWords {
  const MapWords({this.spawn = '', this.border = ''});

  final String spawn;
  final String border;
}

final class MapSurface {
  const MapSurface({
    required this.frame,
    required this.palette,
    required this.onMove,
    required this.onHover,
    required this.onPick,
  });

  final MapFrame frame;
  final MapPalette palette;

  /// Where a hand has moved the map to.
  final ValueChanged<MapSight> onMove;
  final ValueChanged<MapSpot?> onHover;
  final ValueChanged<MapSpot> onPick;
}

/// Fills its place with [surface], or with nothing where no browser paints.
class MapBox extends StatelessWidget {
  const MapBox(this.surface, {super.key});

  final MapSurface surface;

  static const Widget _empty = StyledBox(
    semantics: BoxSemantics.decoration,
    styles: <BoxStyle>[BoxStyle(width: Length.full, height: Length.full)],
  );

  @override
  Widget build(BuildContext context) =>
      PlatformSlot<MapSurface>(mapSlot, surface, fallback: _empty);
}
