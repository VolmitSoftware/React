import 'package:arcane_ui/workbench.dart' show WorkTone;

import '../../console.dart';
import '../../frame/place_rows.dart' show unsavedText;
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../routes/place.dart';
import '../../state/server_session.dart';
import '../packs/pack_words.dart';

/// The tabs over the list of plugins and the list of API packs.
abstract final class PluginTabs {
  static const String installed = 'installed';
  static const String packs = 'packs';

  /// Where the tabs, the lead and the button of the packs are too much for
  /// one bar. The same on both tabs, so that these keep their place.
  static const double room = 640;

  static List<HeaderTab> of(ServerSession server) {
    final (int bad, WorkTone tone) = packTrouble(server);
    final int unsaved = server.drafts.count;
    return <HeaderTab>[
      HeaderTab(installed, reactorText(OperateText.ownersInstalled)),
      bad == 0 && unsaved > 0
          ? HeaderTab(
              packs,
              reactorText(SharedText.pagePluginsApiPacks),
              count: unsaved,
              countLabel: unsavedText(unsaved),
              tone: WorkTone.accent,
            )
          : HeaderTab(
              packs,
              reactorText(SharedText.pagePluginsApiPacks),
              count: bad,
              countLabel: bad == 1
                  ? reactorText(SharedText.countOnePackFailed)
                  : reactorText(SharedText.countPacksFailed, <String, Object?>{
                      'count': bad,
                    }),
              tone: tone,
            ),
    ];
  }

  static void open(ReactConsole console, ServerSession server, String tab) =>
      console.route.change(
        tab == packs
            ? PacksPlace(server.serverId)
            : PluginsPlace(server.serverId),
      );
}
