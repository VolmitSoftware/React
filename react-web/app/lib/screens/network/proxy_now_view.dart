import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/network_info.dart';
import '../../state/polled.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import '../servers/server_facts.dart';
import 'proxy_now_model.dart';
import 'proxy_table.dart';

/// Now of a proxy: which servers behind it are in trouble.
class ProxyNowView extends PlaceView<ProxyNowModel> {
  const ProxyNowView();

  @override
  ProxyNowModel create(ReactConsole console, ServerSession? server) =>
      ProxyNowModel(console, server!);

  @override
  HeaderView header(BuildContext context, ProxyNowModel model) {
    final Polled<NetworkInfo>? answers = model.answers;
    return HeaderView(
      title: reactorText(SharedText.placeNow),
      lead: <Widget>[
        if (model.network case final NetworkInfo network) ...<Widget>[
          LeadText(
            reactorText(ServersText.serversOnline, <String, Object?>{
              'online': model.online,
              'total': network.servers.length,
            }),
            tone: model.online < network.servers.length
                ? WorkTone.warning
                : WorkTone.neutral,
          ),
          LeadText(playersText(network.proxy.players), quiet: true),
          LeadText(
            reactorText(ServersText.proxyWithReact, <String, Object?>{
              'count': network.proxy.react,
            }),
            quiet: true,
          ),
        ],
      ],
      readAt: answers?.readAt,
      stale: answers != null && answers.stale
          ? StaleMark(
              readAt: answers.readAt!,
              error: answers.error!,
              retry: () => answers.now().ignore(),
            )
          : null,
    );
  }

  @override
  Widget body(BuildContext context, ProxyNowModel model) => ProxyTable(model);
}
