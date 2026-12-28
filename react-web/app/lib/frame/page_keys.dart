/// The keys that work on every place. One table answers a key, fills the
/// dialog that lists them and writes the hints.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../routes/place.dart';
import '../state/server_session.dart';
import 'frame_state.dart';
import 'go_to.dart';
import 'place_header.dart';
import 'place_view.dart';
import 'stage.dart';

/// The dock of the place that shows.
DockView? dockOf(BuildContext context, ReactConsole console) =>
    switch (console.stage.shown) {
      final ShownPlace shown => shown.view.dock(context, shown.model),
      ShownProblem() => null,
    };

/// Whether the button that saves stands in a bar of its own under the place.
bool hasSaveBar(BuildContext context, ReactConsole console) {
  final Shown shown = console.stage.shown;
  if (console.frame.fit != FrameFit.phone || shown is! ShownPlace) return false;
  final HeaderView header = shown.view.header(context, shown.model);
  return header.saves && header.primary != null;
}

/// Made anew for each key: what a key does depends on what shows.
List<WorkShortcut> pageShortcuts(BuildContext context, ReactConsole console) {
  final PageWindow window = PageWindow.of(context);
  final FrameState frame = console.frame;
  final ServerSession? server = console.stage.server;
  final DockView? dock = dockOf(context, console);
  final bool docked = dock != null && frame.dockShows(dock);

  VoidCallback? to(Place? place, {bool reads = false}) => place == null
      ? null
      : () {
          console.route.go(place);
          // A person who changes the place without looking wants to hear where
          // they are.
          if (reads) window.afterBuild(() => window.focus(placeTitle));
        };

  WorkShortcut everywhere(
    String keys,
    SharedText label,
    VoidCallback? action, {
    bool? restsWhileTyping,
  }) => WorkShortcut(
    keys,
    reactorText(label),
    group: reactorText(SharedText.frameEverywhere),
    action: action,
    restsWhileTyping: restsWhileTyping,
  );

  final List<WorkShortcut> places = switch (console.stage.shown) {
    final ShownPlace shown => shown.view.shortcuts(shown.model),
    ShownProblem() => const <WorkShortcut>[],
  };
  return <WorkShortcut>[
    everywhere('Mod+K', SharedText.frameSearch, () => frame.searchOpen = true),
    everywhere('Mod+B', SharedText.frameKeyServers, frame.toggleSide),
    everywhere(
      'Mod+J',
      SharedText.frameKeyDetails,
      dock == null
          ? null
          : () => docked ? frame.hideDock(dock) : frame.showDock(dock.id),
    ),
    // A place that saves something itself has the key.
    if (!places.any((WorkShortcut each) => each.keys == 'Mod+S'))
      everywhere(
        'Mod+S',
        SharedText.frameKeySave,
        server != null && server.edits.count > 0
            ? () => console.save(server.serverId).ignore()
            : null,
      ),
    everywhere(
      'Alt+Up',
      SharedText.frameKeyServerAbove,
      to(serverStep(console, -1)),
    ),
    everywhere(
      'Alt+Down',
      SharedText.frameKeyServerBelow,
      to(serverStep(console, 1)),
    ),
    everywhere(
      'Alt+Shift+Up',
      SharedText.frameKeyPlaceBefore,
      to(placeStep(console, -1), reads: true),
    ),
    everywhere(
      'Alt+Shift+Down',
      SharedText.frameKeyPlaceAfter,
      to(placeStep(console, 1), reads: true),
    ),
    everywhere(
      'F1',
      SharedText.frameShortcuts,
      () => frame.shortcutsOpen = true,
    ),
    everywhere(
      'Escape',
      SharedText.frameKeyClose,
      docked && dock.byRow && frame.fit != FrameFit.narrow
          ? () => frame.hideDock(dock)
          : null,
      restsWhileTyping: true,
    ),
    for (final WorkShortcut each in places)
      WorkShortcut(
        each.keys,
        each.label,
        group: reactorText(SharedText.frameOnThisPlace),
        also: each.also,
        icon: each.icon,
        action: each.action,
        restsWhileTyping: each.restsWhileTyping,
      ),
  ];
}

/// What the keys are called on keyboards sold with a language. The arrows
/// read the same everywhere.
Map<String, String> keyNames(String language) => <String, String>{
  'Up': '\u2191',
  'Down': '\u2193',
  'Left': '\u2190',
  'Right': '\u2192',
  ...?_keyNames[language.split(RegExp('[-_]')).first],
};

const Map<String, Map<String, String>> _keyNames =
    <String, Map<String, String>>{
      'de': <String, String>{
        'Ctrl': 'Strg',
        'Shift': 'Umschalt',
        'Delete': 'Entf',
        'Home': 'Pos1',
        'End': 'Ende',
        'Page Up': 'Bild auf',
        'Page Down': 'Bild ab',
      },
      'es': <String, String>{'Shift': 'May\u00fas', 'Delete': 'Supr'},
      'fr': <String, String>{
        'Shift': 'Maj',
        'Delete': 'Suppr',
        'Esc': '\u00c9chap',
      },
      'it': <String, String>{'Shift': 'Maiusc', 'Delete': 'Canc'},
    };
