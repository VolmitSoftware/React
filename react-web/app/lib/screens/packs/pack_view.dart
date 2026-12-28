import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../routes/place.dart';
import '../../state/grants.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'pack_editor.dart';
import 'pack_model.dart';

class PackView extends PlaceView<PackModel> {
  const PackView();

  @override
  PackModel create(ReactConsole console, ServerSession? server) =>
      PackModel(console, server!);

  @override
  HeaderView header(BuildContext context, PackModel model) {
    final bool there = !(model.refused || model.unknown || model.waits);
    final String? reason = switch (model.grant) {
      Refused(:final String reason) => reason,
      Allowed() => null,
    };
    final String? id = model.idInText;
    return HeaderView(
      title: reactorText(SharedText.pagePluginsApiPacks),
      back: PacksPlace(model.server.serverId),
      lead: <Widget>[
        LeadText(model.title),
        if (model.changed)
          LeadText(reactorText(OperateText.packUnsaved), quiet: true),
      ],
      saves: true,
      secondary: there
          ? HeaderAction(
              reactorText(OperateText.packCheck),
              busy: model.checking,
              reason: reason,
              onPressed: () => model.check().ignore(),
            )
          : null,
      primary: there
          ? HeaderAction(
              switch (model.goal) {
                PackGoal.install => reactorText(OperateText.pluginApiInstall),
                PackGoal.save => reactorText(SharedText.settingsSave),
                PackGoal.second => reactorText(OperateText.packSecond),
                PackGoal.replace => reactorText(
                  OperateText.packReplace,
                  <String, Object?>{'pack': id},
                ),
              },
              keys: model.goal == PackGoal.replace ? null : 'Mod+S',
              busy: model.saving,
              reason: reason,
              onPressed: model.changed ? () => model.save().ignore() : null,
            )
          : null,
      more: <ArcaneMenuItem>[
        if (model.changed)
          MenuItemAction(
            label: reactorText(OperateText.editsDiscard),
            icon: ArcaneIcon.rotateCcw(size: IconSize.sm),
            disabled: model.saving,
            onSelect: model.discard,
          ),
        if (there) ...<ArcaneMenuItem>[
          MenuItemAction(
            label: reactorText(OperateText.packOpenFile),
            icon: ArcaneIcon.folderOpen(size: IconSize.sm),
            onSelect: () => model.openFile().ignore(),
          ),
          MenuItemAction(
            label: reactorText(OperateText.packSaveCopy),
            icon: ArcaneIcon.download(size: IconSize.sm),
            onSelect: model.saveCopy,
          ),
        ],
        if (model.pack != null)
          MenuItemAction(
            label: reactorText(OperateText.pluginApiDelete),
            icon: ArcaneIcon.trash2(size: IconSize.sm),
            description: reason,
            disabled: reason != null,
            destructive: true,
            onSelect: () => model.delete().ignore(),
          ),
      ],
    );
  }

  @override
  Widget body(BuildContext context, PackModel model) => PackEditor(model);

  @override
  List<WorkShortcut> shortcuts(PackModel model) => <WorkShortcut>[
    WorkShortcut(
      'Mod+S',
      reactorText(SharedText.settingsSave),
      action: model.changed ? () => model.save().ignore() : null,
    ),
  ];
}
