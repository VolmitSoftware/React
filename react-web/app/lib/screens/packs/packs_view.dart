import 'package:arcane_ui/arcane_ui.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../state/grants.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import '../plugins/plugin_tabs.dart';
import 'pack_table.dart';
import 'pack_words.dart';
import 'packs_model.dart';

class PacksView extends PlaceView<PacksModel> {
  const PacksView();

  @override
  PacksModel create(ReactConsole console, ServerSession? server) =>
      PacksModel(console, server!);

  @override
  HeaderView header(BuildContext context, PacksModel model) {
    final int count = model.rows.length;
    final int bad = packTrouble(model.server).$1;
    return HeaderView(
      title: reactorText(
        model.server.identity.modded
            ? SharedText.pageModsTitle
            : SharedText.pagePluginsTitle,
      ),
      lead: <Widget>[
        if (count > 0) ...<Widget>[
          LeadText(
            countedText(count, OperateText.packsOne, OperateText.packsCount),
          ),
          if (bad > 0)
            LeadText(
              reactorText(OperateText.packsBad, <String, Object?>{
                'count': bad,
              }),
              tone: packTrouble(model.server).$2,
              quiet: true,
            ),
        ],
      ],
      stale: model.stale,
      readAt: model.server.packs.readAt,
      tabs: PluginTabs.of(model.server),
      tab: PluginTabs.packs,
      onTab: (String tab) => PluginTabs.open(model.console, model.server, tab),
      tabsBelow: PluginTabs.room,
      primary: model.refused
          ? null
          : HeaderAction(
              reactorText(OperateText.pluginApiNew),
              onPressed: model.openNew,
            ),
      more: <ArcaneMenuItem>[
        if (!model.refused) ...<ArcaneMenuItem>[
          MenuItemAction(
            label: reactorText(OperateText.pluginApiRefresh),
            icon: ArcaneIcon.refreshCw(size: IconSize.sm),
            disabled:
                model.packs.loading ||
                grantFor(model.server, Need.administer) is Refused,
            onSelect: () => model.packs.load().ignore(),
          ),
          MenuItemAction(
            label: reactorText(OperateText.packCopyFolder),
            icon: ArcaneIcon.copy(size: IconSize.sm),
            disabled: !model.packs.hasValue,
            onSelect: model.copyFolder,
          ),
        ],
      ],
    );
  }

  @override
  Widget body(BuildContext context, PacksModel model) => PackTable(model);
}
