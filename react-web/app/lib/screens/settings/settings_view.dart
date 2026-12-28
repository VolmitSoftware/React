import 'package:arcane_ui/arcane_ui.dart';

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
  Widget body(BuildContext context, SettingsModel model) =>
      PlaceScroll(flush: true, width: settingsWidth, child: _Groups(model));
}

class _Groups extends StatelessWidget {
  const _Groups(this.model);

  final SettingsModel model;

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(12),
    padding: Insets.only(bottom: Length.px(24)),
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_column],
    children: <Widget>[BrowserSettings(model), LimitSettings(model)],
  );
}
