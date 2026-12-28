import 'package:arcane_ui/arcane_ui.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/heatmap.dart';
import '../../model/world_settings.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'chunk_details.dart';
import 'go_to_place_dialog.dart';
import 'grid_feed.dart';
import 'map_model.dart';
import 'map_stage.dart';

class MapView extends PlaceView<MapModel> {
  const MapView();

  @override
  MapModel create(ReactConsole console, ServerSession? server) =>
      MapModel(console, server!);

  @override
  HeaderView header(BuildContext context, MapModel model) {
    final GridFeed? feed = model.feed;
    final bool stale = feed != null && feed.stale;
    final String? takenAt = model.takenAt;
    final List<WorldSettings> worlds = model.worlds;
    final List<HeatmapSummary> maps =
        model.maps?.value ?? const <HeatmapSummary>[];
    final bool there = worlds.isNotEmpty && maps.isNotEmpty;
    return HeaderView(
      title: reactorText(SharedText.pageMapTitle),
      lead: <Widget>[
        if (takenAt != null && !stale)
          LeadText(
            reactorText(CodeText.mapDataFrom, <String, Object?>{
              'time': takenAt,
            }),
            quiet: true,
          ),
      ],
      readAt: feed?.readAt,
      stale: stale
          ? StaleMark(
              readAt: feed.readAt!,
              error: feed.error!,
              retry: () => feed.now().ignore(),
            )
          : null,
      controls: <Widget>[
        if (there) ...<Widget>[
          _select(
            'map-world',
            CodeText.heatmapsWorld,
            model.world!.key,
            <ArcaneSelectOption>[
              for (final WorldSettings world in worlds)
                ArcaneSelectOption(label: world.name, value: world.key),
            ],
            model.chooseWorld,
          ),
          _select(
            'map-kind',
            CodeText.snapshotKindHeatmap,
            model.map!.id,
            <ArcaneSelectOption>[
              for (final HeatmapSummary map in maps)
                ArcaneSelectOption(
                  label: mapName(map.id, map.label),
                  value: map.id,
                ),
            ],
            model.chooseMap,
          ),
        ],
      ],
      tools: <HeaderAction>[
        if (there && model.saver.offered)
          HeaderAction(
            reactorText(CodeText.snapshotSave),
            icon: ArcaneIcon.camera,
            reason: model.saveGrant,
            busy: model.saver.busy,
            onPressed: () => model.saveSnapshot().ignore(),
          ),
      ],
      more: <ArcaneMenuItem>[
        if (there)
          MenuItemAction(
            label: reactorText(CodeText.mapGoToPlace),
            icon: ArcaneIcon.mapPin(size: IconSize.sm),
            onSelect: () => model.console.messages.layer.open(
              (void Function() close) => GoToPlaceDialog(model, onClose: close),
            ),
          ),
      ],
    );
  }

  static Widget _select(
    String id,
    CodeText name,
    String value,
    List<ArcaneSelectOption> options,
    ValueChanged<String> onChanged,
  ) => ArcaneSelect(
    id: id,
    ariaLabel: reactorText(name),
    value: value,
    options: options,
    onChanged: onChanged,
  );

  @override
  Widget body(BuildContext context, MapModel model) => MapStage(model);

  @override
  DockView? dock(BuildContext context, MapModel model) => model.docks
      ? DockView(id: 'map', title: model.dockTitle, child: ChunkDetails(model))
      : null;
}
