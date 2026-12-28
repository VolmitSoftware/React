import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../state/server_session.dart';
import '../../ui/place_scroll.dart';
import 'browser_settings.dart';
import 'limit_settings.dart';
import 'settings_model.dart';

class SettingsView extends PlaceView<SettingsModel> {
  const SettingsView();

  @override
  SettingsModel create(ReactConsole console, ServerSession? server) =>
      SettingsModel(console);

  @override
  HeaderView header(BuildContext context, SettingsModel model) => HeaderView(
    title: reactorText(SharedText.settingsTitle),
    more: <ArcaneMenuItem>[
      if (model.headerState)
        MenuItemAction(
          label: reactorText(ServersText.settingsResetLimits),
          icon: ArcaneIcon.rotateCcw(size: IconSize.sm),
          onSelect: () => resetLimits(model.console),
        ),
    ],
  );

  @override
  Widget body(BuildContext context, SettingsModel model) => PlaceScroll(
    flush: true,
    child: WorkColumns(
      gap: 12,
      children: <Widget>[BrowserSettings(model), LimitSettings(model)],
    ),
  );
}
