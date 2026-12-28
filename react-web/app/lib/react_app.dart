import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import 'console.dart';
import 'frame/console_scope.dart';
import 'frame/frame_state.dart';
import 'frame/page_frame.dart';
import 'frame/page_keys.dart';
import 'frame/place_view.dart';
import 'frame/search_dialog.dart';
import 'frame/stage.dart';
import 'localization/reactor_locale.dart';
import 'localization/reactor_text.dart';
import 'localization/text/shared_text.dart';
import 'state/messages.dart';
import 'state/notifier.dart';
import 'ui/follow.dart';
import 'ui/nothing.dart';
import 'ui/part_theme.dart';

/// The page of React Web around a [ReactConsole] that has started.
class ReactApp extends StatelessWidget {
  const ReactApp(this.console, {this.child = const PageFrame(), super.key});

  final ReactConsole console;

  /// What stands under the dialogs and toasts.
  final Widget child;

  static final ArcaneTheme _theme = workbenchTheme('React', WorkAccent.sky);

  // Two objects for good: everything that is made for a theme is kept by it.
  static final ArcaneTheme _light = _theme.preferences();
  static final ArcaneTheme _dark = _theme.preferences(dark: true);

  @override
  Widget build(BuildContext context) => ConsoleScope(
    console: console,
    child: Follow<(ReactorLocaleDefinition, bool)>(
      of: <Watchable>[console.languages, console.look],
      pick: () => (console.languages.current, console.look.dark),
      builder: (BuildContext context, (ReactorLocaleDefinition, bool) now) {
        final (ReactorLocaleDefinition language, bool dark) = now;
        return WorkKeyNames(
          names: keyNames(language.languageTag),
          // Every text is read where it is drawn, so another language draws
          // the page anew.
          key: ValueKey<String>(language.code),
          child: _Page(
            theme: dark ? _dark : _light,
            rightToLeft: language.rtl,
            child: child,
          ),
        );
      },
    ),
  );
}

class _Page extends StatelessWidget {
  const _Page({
    required this.theme,
    required this.rightToLeft,
    required this.child,
  });

  final ArcaneTheme theme;
  final bool rightToLeft;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return WorkPage(
      theme: theme,
      rightToLeft: rightToLeft,
      overlays: <Widget>[
        _Toasts(rightToLeft: rightToLeft),
        const _Layer(),
        const SearchDialog(),
        const _Shortcuts(),
        PartTheme(
          PartLook.danger,
          child: WorkQuestionDialog(console.messages.questions),
        ),
      ],
      child: child,
    );
  }
}

class _Toasts extends StatelessWidget {
  const _Toasts({required this.rightToLeft});

  final bool rightToLeft;

  /// Above the footer, and on a phone above the bar that a place may have
  /// over it.
  static double _edge(BuildContext context, ReactConsole console) =>
      switch (console.frame.fit) {
        FrameFit.phone => hasSaveBar(context, console) ? 114 : 56,
        FrameFit.narrow || FrameFit.wide => 38,
      };

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<PlaceModel?>(
      of: <Watchable>[console.stage],
      pick: () => switch (console.stage.shown) {
        final ShownPlace shown => shown.model,
        ShownProblem() => null,
      },
      builder: (BuildContext context, PlaceModel? model) => Follow<double>(
        of: <Watchable>[console.frame, ?model, ...?model?.watches],
        pick: () => _edge(context, console),
        builder: (BuildContext context, double edge) => PartTheme(
          PartLook.message,
          child: ArcaneSonner(
            manager: console.messages.toasts,
            // Two of them would cover half a phone.
            maxVisible: console.frame.fit == FrameFit.phone ? 1 : 3,
            keepsOlder: false,
            position: rightToLeft
                ? ToastPosition.bottomLeft
                : ToastPosition.bottomRight,
            offset: 12,
            edgeOffset: edge,
            dismissLabel: (String? title) => <String>[
              reactorText(SharedText.noticeDismiss),
              ?title,
            ].join(', '),
          ),
        ),
      ),
    );
  }
}

/// The dialog that a place has opened.
class _Layer extends StatelessWidget {
  const _Layer();

  @override
  Widget build(BuildContext context) {
    final Messages messages = ReactConsole.of(context).messages;
    return Follow<LayerBuilder?>(
      of: <Watchable>[messages.layer],
      pick: () => messages.layer.builder,
      builder: (BuildContext context, LayerBuilder? builder) =>
          builder == null ? nothing : builder(messages.layer.close),
    );
  }
}

class _Shortcuts extends StatelessWidget {
  const _Shortcuts();

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<bool>(
      of: <Watchable>[console.frame],
      pick: () => console.frame.shortcutsOpen,
      builder: (BuildContext context, bool open) => WorkShortcutsDialog(
        WorkShortcuts(
          open ? pageShortcuts(context, console) : const <WorkShortcut>[],
        ),
        open: open,
        onClose: () => console.frame.shortcutsOpen = false,
        title: reactorText(SharedText.frameShortcuts),
        closeLabel: reactorText(SharedText.frameClose),
      ),
    );
  }
}
