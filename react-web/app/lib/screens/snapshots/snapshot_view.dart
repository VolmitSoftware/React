import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/heatmap.dart';
import '../../model/snapshot.dart';
import '../../model/units.dart';
import '../../plot/palette.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import '../map/cell_facts.dart';
import '../map/map_model.dart' show mapName;
import '../map/plane_view.dart';
import '../profiler/profile_details.dart';
import '../profiler/profile_source.dart';
import '../profiler/profile_views.dart';
import '../profiler/profiler_model.dart';
import '../profiler/profiler_view.dart' show profileTabs, profileTabsRoom;
import '../profiler/sampler_panel.dart' show threadsName;
import 'snapshot_model.dart';
import 'snapshot_words.dart';

class SnapshotView extends PlaceView<SnapshotModel> {
  const SnapshotView();

  @override
  SnapshotModel create(ReactConsole console, ServerSession? server) =>
      SnapshotModel(console, server!);

  @override
  HeaderView header(BuildContext context, SnapshotModel model) {
    final SnapshotMeta? meta = model.meta;
    final SavedProfile? profile = model.profile;
    final bool wide = model.console.frame.fit == FrameFit.wide;
    final MapPalette palette = WorkColors.of(context).dark
        ? MapPalette.dark
        : MapPalette.light;
    final List<HeaderTab> tabs = profile == null
        ? const <HeaderTab>[]
        : profileTabs(mods: profile.mods);
    return HeaderView(
      title: reactorText(SharedText.pageProfilerTitle),
      back: SnapshotsPlace(model.server.serverId),
      lead: <Widget>[
        if (meta != null)
          LeadPair(
            nameOf(meta),
            inOneLine(<String>[
              takenText(meta.createdAt),
              snapshotSizeText(meta.bytes),
            ]),
          ),
        if (model.grid != null && wide)
          LeadText(reactorText(CodeText.snapshotSavedGrid), quiet: true),
      ],
      tabs: tabs,
      // The name of a snapshot is longer than what the others say.
      tabsBelow: profileTabsRoom(tabs) + 120,
      tab: profile?.view.name,
      content: reactorText(CodeText.snapshotKindHeatmap),
      onTab: (String id) => model.showView(ProfileViewKind.values.byName(id)),
      secondary: meta == null
          ? null
          : HeaderAction(
              reactorText(CodeText.snapshotExport),
              icon: ArcaneIcon.download,
              busy: model.desk.exporting.contains(meta.id),
              onPressed: () => model.desk.export(meta).ignore(),
            ),
      more: <ArcaneMenuItem>[
        if (model.grid != null)
          MenuItemAction(
            label: reactorText(CodeText.snapshotSavePng),
            icon: ArcaneIcon.image(size: IconSize.sm),
            disabled: model.drawing,
            onSelect: () => model.savePicture(palette).ignore(),
          ),
        if (meta != null)
          MenuItemAction(
            label: reactorText(CodeText.snapshotDelete),
            icon: ArcaneIcon.trash2(size: IconSize.sm),
            description: model.desk.refusal,
            disabled: model.desk.refusal != null,
            destructive: true,
            onSelect: () => model.delete().ignore(),
          ),
      ],
    );
  }

  @override
  Widget body(BuildContext context, SnapshotModel model) =>
      Follow<(SavedProfile?, HeatmapGrid?, Object?, bool, String?)>(
        of: <Watchable>[model],
        pick: () => (
          model.profile,
          model.grid,
          model.error,
          model.detail != null,
          model.meta?.id,
        ),
        builder:
            (
              BuildContext context,
              (SavedProfile?, HeatmapGrid?, Object?, bool, String?) now,
            ) => switch (now) {
              (final SavedProfile profile, _, _, _, _) => ProfileViews(
                profile,
                empty: () =>
                    WorkEmpty(title: reactorText(CodeText.profilerNoSamples)),
              ),
              (_, final HeatmapGrid grid, _, _, _) => PlaneView(
                plane: model.plane,
                name: mapName(grid.id, grid.label),
                unit: () => model.unit,
                dock: SnapshotModel.mapDock,
                onCopy: model.copyPosition,
              ),
              (_, _, _, true, _) => WorkEmpty(
                title: reactorText(CodeText.snapshotEmpty),
              ),
              (_, _, final Object error, _, _) => _failed(model, error),
              _ when !model.offered => WorkEmpty(
                title: reactorText(CodeText.snapshotsUnsupported),
              ),
              _ => WorkLoading(reactorText(CodeText.snapshotLoading)),
            },
      );

  static Widget _failed(SnapshotModel model, Object error) {
    if (model.gone) {
      final SnapshotsPlace list = SnapshotsPlace(model.server.serverId);
      return WorkEmpty(
        title: reactorText(CodeText.snapshotGone),
        actions: <Widget>[
          Button.outline(
            label: reactorText(CodeText.profilerSnapshots),
            href: model.console.route.href(list),
            onNavigate: (Uri _) => model.console.route.back(list),
          ),
        ],
      );
    }
    if (model.tooLarge) {
      return WorkEmpty(
        title: reactorText(CodeText.snapshotTooLarge),
        actions: <Widget>[
          if (model.meta case final SnapshotMeta meta)
            Button.outline(
              label: reactorText(CodeText.snapshotExport),
              onPressed: () => model.desk.export(meta).ignore(),
            ),
        ],
      );
    }
    return FailedArea(
      title: reactorText(CodeText.snapshotLoadFailed),
      error: error,
      retry: model.load,
    );
  }

  @override
  DockView? dock(BuildContext context, SnapshotModel model) {
    if (model.profile case final SavedProfile profile) {
      return DockView(
        id: ProfilerModel.dock,
        title: model.dockTitle,
        child: ProfileDetails(
          profile,
          empty: _facts(model.meta, <FactRow>[
            FactRow(
              reactorText(CodeText.profilerSamples),
              groupThousands(profile.profile.status.samples),
            ),
            FactRow(
              reactorText(CodeText.profilerInterval),
              withUnit('${profile.profile.status.intervalMs}', 'ms'),
            ),
            FactRow(
              reactorText(CodeText.profilerThreads),
              threadsName(profile.profile.status.threads),
            ),
          ]),
        ),
      );
    }
    if (model.grid == null) return null;
    return DockView(
      id: SnapshotModel.mapDock,
      title: model.dockTitle,
      child: StyledBox(
        styles: const <BoxStyle>[_dockColumn],
        children: <Widget>[
          if (model.grid case final HeatmapGrid grid)
            _facts(model.meta, <FactRow>[
              FactRow(
                reactorText(CodeText.snapshotKindHeatmap),
                mapName(grid.id, grid.label),
              ),
              FactRow(reactorText(CodeText.heatmapsWorld), grid.world),
              FactRow(reactorText(CodeText.mapRadius), '${grid.radius}'),
            ]),
          CellFacts(
            plane: model.plane,
            unit: () => model.unit,
            onCopy: model.copyPosition,
          ),
          MapLegend(plane: model.plane, unit: () => model.unit),
        ],
      ),
    );
  }

  /// What the snapshot is, with [more] about its kind.
  static Widget _facts(SnapshotMeta? meta, List<FactRow> more) =>
      DockPart.plain(
        rows: <Widget>[
          if (meta != null) ...<FactRow>[
            if (nameOf(meta) != kindWord(meta))
              FactRow(reactorText(CodeText.snapshotLabel), nameOf(meta)),
            FactRow(
              reactorText(CodeText.snapshotTakenAt),
              takenText(meta.createdAt),
            ),
          ],
          ...more,
        ],
      );

  static const BoxStyle _dockColumn = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(8),
  );
}
