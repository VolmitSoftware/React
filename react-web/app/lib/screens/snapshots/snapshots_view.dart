import 'package:arcane_ui/arcane_ui.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/snapshot.dart';
import '../../routes/place.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import '../profiler/profiler_view.dart'
    show profileTabs, profileTabsRoom, snapshotsTab;
import 'snapshot_table.dart';
import 'snapshots_model.dart';

class SnapshotsView extends PlaceView<SnapshotsModel> {
  const SnapshotsView();

  @override
  SnapshotsModel create(ReactConsole console, ServerSession? server) =>
      SnapshotsModel(console, server!);

  @override
  HeaderView header(BuildContext context, SnapshotsModel model) {
    final int? count = model.rows?.length;
    final List<HeaderTab> tabs = profileTabs(
      mods: model.server.identity.modded,
      snapshots: true,
    );
    return HeaderView(
      title: reactorText(SharedText.pageProfilerTitle),
      lead: <Widget>[
        if (count != null && count > 0)
          LeadText(
            count == 1
                ? reactorText(CodeText.snapshotsOne)
                : reactorText(CodeText.snapshotsCount, <String, Object?>{
                    'count': count,
                  }),
          ),
      ],
      tabs: tabs,
      tabsBelow: profileTabsRoom(tabs),
      tab: snapshotsTab,
      onTab: (String id) {
        if (id == snapshotsTab) return;
        model.console.route.change(
          ProfilerPlace(
            model.server.serverId,
            view: ProfileViewKind.values.byName(id),
          ),
        );
      },
      readAt: model.list?.readAt,
      stale: switch (model.list) {
        final list? when list.stale => StaleMark(
          readAt: list.readAt!,
          error: list.error!,
          retry: () => list.now().ignore(),
        ),
        _ => null,
      },
      controls: <Widget>[
        if (model.offered)
          ArcaneSelect(
            id: 'snapshots-kind',
            ariaLabel: reactorText(CodeText.snapshotKind),
            value: model.kind?.wire ?? '',
            options: <ArcaneSelectOption>[
              ArcaneSelectOption(
                value: '',
                label: reactorText(CodeText.snapshotKindAll),
              ),
              ArcaneSelectOption(
                value: SnapshotKind.profile.wire,
                label: reactorText(CodeText.snapshotKindProfile),
              ),
              ArcaneSelectOption(
                value: SnapshotKind.heatmap.wire,
                label: reactorText(CodeText.snapshotKindHeatmap),
              ),
            ],
            onChanged: (String kind) =>
                model.chooseKind(SnapshotKind.parse(kind)),
          ),
      ],
      foldsBelow: 480,
    );
  }

  @override
  Widget body(BuildContext context, SnapshotsModel model) =>
      SnapshotTable(model);
}
