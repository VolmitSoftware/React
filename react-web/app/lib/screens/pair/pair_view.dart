import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../state/server_session.dart';
import '../servers/server_actions.dart';
import '../../ui/place_scroll.dart';
import 'pair_form.dart';
import 'pair_model.dart';

class PairView extends PlaceView<PairModel> {
  const PairView();

  @override
  PairModel create(ReactConsole console, ServerSession? server) =>
      PairModel(console);

  @override
  HeaderView header(BuildContext context, PairModel model) {
    final ReactConsole console = model.console;
    return HeaderView(
      title: model.title,
      more: <ArcaneMenuItem>[
        // The list that has this otherwise shows only with a server in it.
        if (model.importsHere)
          MenuItemAction(
            label: reactorText(ServersText.serversImport),
            icon: ArcaneIcon.upload(size: IconSize.sm),
            onSelect: () => importConnections(console).ignore(),
          ),
      ],
    );
  }

  @override
  Widget body(BuildContext context, PairModel model) => PlaceScroll(
    flush: true,
    width: settingsWidth,
    centred: model.console.fleet.servers.isEmpty,
    child: PairForm(model),
  );

  @override
  List<WorkShortcut> shortcuts(PairModel model) => <WorkShortcut>[
    WorkShortcut(
      'Escape',
      reactorText(SharedText.commonCancel),
      action: model.link == null ? null : model.cancel,
      restsWhileTyping: false,
    ),
  ];
}
