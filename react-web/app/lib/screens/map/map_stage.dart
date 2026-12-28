import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/heatmap.dart';
import '../../state/notifier.dart';
import '../../state/world_overrides_controller.dart';
import '../../state/polled.dart';
import '../../ui/ui.dart';
import 'grid_feed.dart';
import 'map_model.dart';
import 'plane_view.dart';

/// The middle of the page: the live map, or why there is none.
class MapStage extends StatelessWidget {
  const MapStage(this.model, {super.key});

  final MapModel model;

  @override
  Widget build(BuildContext context) {
    final Polled<List<HeatmapSummary>>? maps = model.maps;
    if (maps == null) {
      return WorkEmpty(title: reactorText(CodeText.mapNeedsLive));
    }
    final WorldOverridesController worlds = model.server.worlds;
    return LoadArea(
      source: worlds,
      loading: reactorText(CodeText.heatmapsLoading),
      failed: reactorText(SharedText.worldsLoadFailed),
      isEmpty: () => model.worlds.isEmpty,
      empty: (BuildContext _) =>
          WorkEmpty(title: reactorText(CodeText.heatmapsNoWorlds)),
      builder: (BuildContext _) => LoadArea(
        source: maps,
        loading: reactorText(CodeText.heatmapsLoading),
        failed: reactorText(CodeText.mapListFailed),
        isEmpty: () => maps.value!.isEmpty,
        empty: (BuildContext _) =>
            WorkEmpty(title: reactorText(CodeText.mapNoHeatmaps)),
        builder: (BuildContext _) => Follow<(String, String)?>(
          of: <Watchable>[model, maps],
          pick: () => switch (model.map) {
            final HeatmapSummary map => (map.id, map.label),
            null => null,
          },
          builder: (BuildContext context, (String, String)? map) {
            if (map == null) return nothing;
            final String name = mapName(map.$1, map.$2);
            return PlaneView(
              plane: model.plane,
              name: name,
              unit: () => model.unit,
              dock: 'map',
              onCopy: model.copyPosition,
              over: _Over(model.feed!, name),
            );
          },
        ),
      ),
    );
  }
}

enum _Lack { nothing, cells, grid }

/// Why there are no cells on the ground.
class _Over extends StatelessWidget {
  const _Over(this.feed, this.name);

  final GridFeed feed;
  final String name;

  static const BoxStyle _middle = BoxStyle(
    position: BoxPosition.absolute,
    top: Length.zero,
    bottom: Length.zero,
    left: Length.zero,
    right: Length.zero,
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    align: BoxAlign.center,
    justify: BoxAlign.center,
    padding: Insets.all(Length.px(24)),
    catchesPointer: false,
  );
  static const BoxStyle _box = BoxStyle(catchesPointer: true);
  static const BoxStyle _words = BoxStyle(
    padding: Insets.symmetric(
      vertical: Length.px(6),
      horizontal: Length.px(10),
    ),
  );

  @override
  Widget build(BuildContext context) => Follow<(_Lack, Object?)>(
    of: <Watchable>[feed],
    pick: () => switch (feed.grid) {
      null => (_Lack.grid, feed.error),
      final HeatmapGrid grid when grid.cells.isEmpty => (_Lack.cells, null),
      _ => (_Lack.nothing, null),
    },
    builder: (BuildContext context, (_Lack, Object?) now) => switch (now) {
      (_Lack.nothing, _) => nothing,
      (_Lack.cells, _) => _over(
        StyledBox.text(
          reactorText(CodeText.mapNoSamplesHere),
          styles: const <BoxStyle>[_words],
        ),
      ),
      (_Lack.grid, final Object error) => _over(
        FailedArea(
          title: reactorText(CodeText.mapGridFailed, <String, Object?>{
            'map': name,
          }),
          error: error,
          retry: feed.now,
        ),
      ),
      (_Lack.grid, null) => StyledBox(
        styles: const <BoxStyle>[_middle],
        children: <Widget>[
          WorkLoading(
            reactorText(CodeText.mapLoading, <String, Object?>{'map': name}),
          ),
        ],
      ),
    },
  );

  static Widget _over(Widget child) => StyledBox(
    styles: const <BoxStyle>[_middle],
    children: <Widget>[
      StyledBox(
        styles: const <BoxStyle>[_box],
        children: <Widget>[
          WorkIsland(children: <Widget>[child]),
        ],
      ),
    ],
  );
}
