import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../localization/reactor_locale.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../state/notifier.dart';
import '../../state/preferences.dart';
import '../../ui/ui.dart';
import 'settings_model.dart';

/// How this browser shows the page.
class BrowserSettings extends StatelessWidget {
  const BrowserSettings(this.model, {super.key});

  final SettingsModel model;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = model.console;
    return Follow<Object>(
      of: <Watchable>[model, console.preferences, console.languages],
      pick: () => (
        model.browserOpen,
        console.preferences.theme,
        console.preferences.mode,
        console.languages.loading,
      ),
      builder: (BuildContext context, Object _) => WorkGroup(
        id: 'settings-browser',
        label: reactorText(ServersText.settingsBrowser),
        open: model.browserOpen,
        onToggle: (bool open) => model.browserOpen = open,
        builder: () => WorkProperties(
          children: <Widget>[
            _theme(console),
            _language(console),
            _mode(console),
          ],
        ),
      ),
    );
  }

  Widget _theme(ReactConsole console) => WorkProperty(
    label: reactorText(SharedText.settingsTheme),
    control: WorkChoice<ThemeChoice>(
      id: 'settings-theme',
      value: console.preferences.theme,
      onChanged: (ThemeChoice next) => console.preferences.theme = next,
      options: <WorkOption<ThemeChoice>>[
        WorkOption<ThemeChoice>(
          ThemeChoice.system,
          reactorText(SharedText.settingsMatchSystem),
        ),
        WorkOption<ThemeChoice>(
          ThemeChoice.light,
          reactorText(SharedText.settingsLightTheme),
        ),
        WorkOption<ThemeChoice>(
          ThemeChoice.dark,
          reactorText(SharedText.settingsDarkTheme),
        ),
      ],
    ),
  );

  /// The old language stays until the texts of the new one are there.
  Widget _language(ReactConsole console) {
    final String? loading = console.languages.loading;
    final String? coming = reactorLocales
        .where((ReactorLocaleDefinition each) => each.code == loading)
        .firstOrNull
        ?.nativeName;
    return WorkProperty(
      label: reactorText(SharedText.settingsLanguage),
      tools: <Widget>[
        if (coming != null) ArcaneSpinner(size: 14, label: coming),
      ],
      control: ArcaneCombobox<String>(
        triggerId: 'settings-language',
        value: loading ?? console.languages.current.code,
        disabled: loading != null,
        searchPlaceholder: reactorText(SharedText.frameSearch),
        emptyMessage: reactorText(ServersText.settingsNoLanguage),
        options: <ComboboxOption<String>>[
          for (final ReactorLocaleDefinition each in reactorLocales)
            ComboboxOption<String>(
              value: each.code,
              label: each.nativeName,
              keywords: <String>[each.languageTag],
            ),
        ],
        onChanged: (String? code) {
          if (code != null) console.languages.choose(code).ignore();
        },
      ),
    );
  }

  Widget _mode(ReactConsole console) => WorkProperty(
    label: reactorText(SharedText.settingsDetail),
    tools: <Widget>[RowTip(reactorText(ServersText.settingsDetailTip))],
    control: WorkChoice<ReactorMode>(
      id: 'settings-detail',
      value: console.preferences.mode,
      onChanged: console.showMode,
      options: <WorkOption<ReactorMode>>[
        WorkOption<ReactorMode>(
          ReactorMode.simple,
          reactorText(SharedText.modeSimple),
        ),
        WorkOption<ReactorMode>(
          ReactorMode.advanced,
          reactorText(SharedText.modeAdvanced),
        ),
      ],
    ),
  );
}
