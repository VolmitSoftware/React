import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'plugin_costs.dart';
import 'plugin_details.dart';
import 'plugin_table.dart';
import 'plugin_tabs.dart';
import 'plugins_model.dart';

class PluginsView extends PlaceView<PluginsModel> {
  const PluginsView();

  @override
  PluginsModel create(ReactConsole console, ServerSession? server) =>
      PluginsModel(console, server!);

  @override
  HeaderView header(BuildContext context, PluginsModel model) => HeaderView(
    title: reactorText(
      model.modded ? SharedText.pageModsTitle : SharedText.pagePluginsTitle,
    ),
    lead: <Widget>[if (model.all.isNotEmpty) LeadText(_lead(model))],
    stale: model.stale,
    readAt: model.server.owners.readAt,
    tabs: PluginTabs.of(model.server),
    tab: PluginTabs.installed,
    onTab: (String tab) => PluginTabs.open(model.console, model.server, tab),
    tabsBelow: PluginTabs.room,
    controls: <Widget>[
      // On a phone the tab of one plugin takes the place of the list.
      if (!model.console.frame.dockTab)
        StyledBox(
          styles: const <BoxStyle>[headerSearch],
          children: <Widget>[
            WorkSearch(
              id: 'plugin-search',
              label: reactorText(SharedText.frameSearch),
              clearLabel: reactorText(SharedText.frameClear),
              value: model.query,
              matches: model.rows.length,
              onChanged: model.search,
            ),
          ],
        ),
    ],
  );

  static String _lead(PluginsModel model) {
    final PluginCosts costs = model.costs;
    final int count = model.all.length;
    final String many = model.modded
        ? countedText(count, OperateText.modsOne, OperateText.modsCount)
        : countedText(count, OperateText.pluginsOne, OperateText.pluginsCount);
    final String? cost = costs.known
        ? '${costs.total.toStringAsFixed(1)} ms/s'
        : costs.measuring
        ? reactorText(OperateText.pluginsMeasuring)
        : null;
    return inOneLine(<String>[many, ?cost]);
  }

  @override
  Widget body(BuildContext context, PluginsModel model) => PluginTable(model);

  @override
  DockView? dock(BuildContext context, PluginsModel model) =>
      switch (model.picked) {
        null => null,
        final String id => DockView(
          id: PluginsModel.dockId,
          title: model.ownerOf(id)?.name ?? id,
          byRow: true,
          onClose: model.putAway,
          child: PluginDetails(model, id, key: ValueKey<String>(id)),
        ),
      };
}
