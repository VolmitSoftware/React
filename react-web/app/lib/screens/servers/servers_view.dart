import 'package:arcane_ui/arcane_ui.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/place_view.dart';
import '../../frame/server_rows.dart' show serversText;
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/compare.dart';
import '../../routes/place.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'fleet_tabs.dart';
import 'server_actions.dart';
import 'server_details.dart';
import 'server_facts.dart';
import 'servers_model.dart';
import 'servers_table.dart';

/// Every saved server: how it stands, and what this browser knows of it.
class ServersView extends PlaceView<ServersModel> {
  const ServersView();

  /// The room for every count beside the tabs and the select.
  static const double _least = 940;

  @override
  ServersModel create(ReactConsole console, ServerSession? server) =>
      ServersModel(console);

  @override
  HeaderView header(BuildContext context, ServersModel model) {
    final ReactConsole console = model.console;
    final bool phone = console.frame.fit == FrameFit.phone;
    final List<Widget> counts = <Widget>[
      for (final (ServerCount count, int servers) in model.shownCounts)
        LeadCount(
          _countText(count, servers),
          tone: count.standing.tone,
          icon: phone ? standingIcon(count.standing) : null,
          short: phone ? '$servers' : null,
          pressed: model.only == count,
          onPressed: () => model.toggle(count),
        ),
    ];
    final int saved = console.fleet.sessions.length;
    final bool tagged = model.tags.isNotEmpty || model.tag != null;
    return HeaderView(
      title: reactorText(SharedText.pageFleetServers),
      lead: <Widget>[
        // A phone has room for one number, and shows the servers below.
        if (!phone || model.counts.players == null)
          LeadText(serversText(model.counts.servers), quiet: phone),
        if (model.counts.players case final int players)
          LeadText(playersText(players), quiet: true),
      ],
      counts: counts,
      foldsBelow: tagged ? _least + 110 : _least,
      tabs: fleetTabs,
      tab: serversTab,
      onTab: (String tab) => openFleetTab(console, tab),
      controls: <Widget>[_compare(model), if (tagged) _tag(model)],
      primary: HeaderAction(
        reactorText(SharedText.pairTitle),
        icon: ArcaneIcon.plus,
        onPressed: () => console.route.go(const PairPlace()),
      ),
      more: <ArcaneMenuItem>[
        MenuItemAction(
          label: reactorText(ServersText.serversImport),
          icon: ArcaneIcon.upload(size: IconSize.sm),
          onSelect: () => importConnections(console).ignore(),
        ),
        MenuItemAction(
          label: reactorText(ServersText.serversExport),
          icon: ArcaneIcon.download(size: IconSize.sm),
          onSelect: () => exportConnections(console).ignore(),
        ),
        MenuItemAction(
          label: saved == 1
              ? reactorText(ServersText.serversForgetOne, <String, Object?>{
                  'server': console.fleet.sessions.single.label,
                })
              : reactorText(ServersText.serversForgetAll, <String, Object?>{
                  'count': saved,
                }),
          icon: ArcaneIcon.trash2(size: IconSize.sm),
          destructive: true,
          onSelect: () => forgetAllServers(console),
        ),
      ],
    );
  }

  static String _countText(ServerCount count, int servers) => switch (count) {
    ServerCount.critical => reactorText(
      ServersText.serversCritical,
      <String, Object?>{'count': servers},
    ),
    ServerCount.warning =>
      servers == 1
          ? reactorText(ServersText.serversOneWarning)
          : reactorText(ServersText.serversWarnings, <String, Object?>{
              'count': servers,
            }),
    ServerCount.noAnswer => reactorText(
      ServersText.serversNotReachable,
      <String, Object?>{'count': servers},
    ),
    ServerCount.ended =>
      servers == 1
          ? reactorText(ServersText.serversOneEnded)
          : reactorText(ServersText.serversEnded, <String, Object?>{
              'count': servers,
            }),
  };

  static Widget _compare(ServersModel model) => ArcaneSelect(
    id: 'compare',
    ariaLabel: reactorText(SharedText.pageFleetCompare),
    value: model.compare ?? '',
    options: <ArcaneSelectOption>[
      ArcaneSelectOption(
        label: reactorText(SharedText.pageFleetCompare),
        value: '',
      ),
      for (final ComparableMetric metric in comparableMetrics)
        ArcaneSelectOption(label: reactorText(metric.label), value: metric.id),
    ],
    onChanged: (String next) => model.setCompare(next.isEmpty ? null : next),
  );

  static Widget _tag(ServersModel model) => ArcaneSelect(
    id: 'tag',
    ariaLabel: reactorText(ServersText.serversTag),
    value: model.tag ?? '',
    options: <ArcaneSelectOption>[
      ArcaneSelectOption(
        label: reactorText(ServersText.serversAllTags),
        value: '',
      ),
      for (final String tag in <String>{...model.tags, ?model.tag})
        ArcaneSelectOption(label: tag, value: tag),
    ],
    onChanged: (String next) => model.setTag(next.isEmpty ? null : next),
  );

  @override
  Widget body(BuildContext context, ServersModel model) => ServersTable(model);

  @override
  DockView? dock(BuildContext context, ServersModel model) =>
      switch (model.edited) {
        final ServerSession server => DockView(
          id: ServersModel.dock,
          title: reactorText(ServersText.detailsTitle),
          byRow: true,
          onClose: () => model.edit(null),
          child: StyledBox(
            styles: const <BoxStyle>[toTheEdge],
            children: <Widget>[ServerDetails(server.serverId)],
          ),
        ),
        null => null,
      };
}
