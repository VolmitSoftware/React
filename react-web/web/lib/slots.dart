import 'package:arcane_ui/arcane_ui.dart' show SlotRegistry;
import 'package:jaspr/jaspr.dart' show Component;
import 'package:react_web/plot/plot.dart';
import 'package:react_web/screens/map/map_surface.dart';

import 'map_surface.dart';
import 'plot_slot.dart';

/// What the browser paints itself, by the slot that the widgets name.
SlotRegistry<Component> reactSlots() => SlotRegistry<Component>()
  ..register<Plot>(plotSlot, (Plot plot) => PlotSlot(plot))
  ..register<MapSurface>(mapSlot, (MapSurface map) => MapSlot(map));
