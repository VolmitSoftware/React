import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../routes/place.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';
import '../ui/follow.dart';
import 'frame_state.dart';
import 'go_to.dart';
import 'live_marks.dart';

/// The button that shows and hides the servers, on a phone the one with the
/// name. The drawer gives it the focus back.
const String sideToggle = 'side-toggle';

/// The line over everything.
class Toolbar extends StatelessWidget {
  const Toolbar({super.key});

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(FrameFit, bool, bool)>(
      of: <Watchable>[console.frame, console.layout, console.fleet],
      pick: () => (
        console.frame.fit,
        console.frame.sideShows,
        console.fleet.sessions.isNotEmpty,
      ),
      builder: (BuildContext context, (FrameFit, bool, bool) now) {
        final (FrameFit fit, bool side, bool servers) = now;
        final bool phone = fit == FrameFit.phone;
        return WorkBar(
          start: <Widget>[
            if (servers && !phone) ...<Widget>[
              _sideToggle(console, shows: side),
              const WorkDivider(),
            ],
            if (!servers || !phone) _home(console),
          ],
          middle: servers && (phone || !side)
              ? _ServerButton(id: phone ? sideToggle : null)
              : null,
          end: <Widget>[
            _search(context, console, phone: phone),
            _settings(),
          ],
        );
      },
    );
  }

  static Widget _sideToggle(ReactConsole console, {required bool shows}) {
    final String label = reactorText(
      shows ? SharedText.frameHideServers : SharedText.frameShowServers,
    );
    return WorkToolButton(
      WorkTool(
        label,
        id: sideToggle,
        icon: ArcaneIcon.panelLeft,
        shortcut: WorkShortcut('Mod+B', label),
        onPressed: console.frame.toggleSide,
      ),
    );
  }

  static Widget _home(ReactConsole console) => Button.ghost(
    href: console.route.href(const StartPlace()),
    onNavigate: (Uri _) => openPlace(console, const StartPlace()),
    child: StyledBox(
      tag: BoxTag.span,
      styles: const <BoxStyle>[_name],
      children: <Widget>[
        const StyledImage(
          'assets/brand/react-web.png',
          alt: '',
          width: 16,
          height: 16,
        ),
        StyledBox.text(reactorText(SharedText.appTitle)),
      ],
    ),
  );

  static Widget _search(
    BuildContext context,
    ReactConsole console, {
    required bool phone,
  }) {
    final String label = reactorText(SharedText.frameSearch);
    void open() => console.frame.searchOpen = true;
    // A finger has no use for the keys that the long button names.
    if (phone || !PageWindow.of(context).hovers) {
      return IconButton(
        icon: ArcaneIcon.search(size: IconSize.sm),
        tooltip: label,
        onPressed: open,
      );
    }
    return Button.outline(
      semanticLabel: label,
      onPressed: open,
      child: StyledBox(
        tag: BoxTag.span,
        styles: const <BoxStyle>[_searchLine],
        children: <Widget>[
          Icon.catalogue(ArcaneIcon.search, size: IconSize.sm),
          StyledBox.text(label, styles: const <BoxStyle>[_grows]),
          StyledBox(
            tag: BoxTag.span,
            semantics: BoxSemantics.decoration,
            styles: const <BoxStyle>[_keys],
            children: <Widget>[
              StyledBox.text(WorkShortcut('Mod+K', label).text(context)),
            ],
          ),
        ],
      ),
    );
  }

  static Widget _settings() => const _SettingsLink();

  static const BoxStyle _name = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    columnGap: Length.px(7),
    weight: 600,
    whiteSpace: WhiteSpace.nowrap,
  );
  static const BoxStyle _searchLine = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    columnGap: Length.px(7),
    minWidth: Length.px(172),
    whiteSpace: WhiteSpace.nowrap,
  );
  static const BoxStyle _grows = BoxStyle(grow: 1, textAlign: TextAlign.start);
  static const BoxStyle _keys = BoxStyle(
    fontSize: Length.rem(.75),
    opacity: .75,
  );
}

/// Marked while Settings is the place that shows.
class _SettingsLink extends StatelessWidget {
  const _SettingsLink();

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<bool>(
      of: <Watchable>[console.route],
      pick: () => console.route.place is SettingsPlace,
      builder: (BuildContext context, bool here) => IconButton(
        icon: ArcaneIcon.settings(size: IconSize.sm),
        tooltip: reactorText(SharedText.settingsTitle),
        variant: here ? ButtonVariant.secondary : ButtonVariant.ghost,
        href: console.route.href(const SettingsPlace()),
        onNavigate: (Uri _) => openPlace(console, const SettingsPlace()),
      ),
    );
  }
}

/// The server of the place, while the column that marks it is out of sight.
class _ServerButton extends StatelessWidget {
  const _ServerButton({this.id});

  final String? id;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(String?, String)>(
      of: <Watchable>[console.stage, console.fleet],
      pick: () =>
          (console.stage.server?.key, console.stage.server?.label ?? ''),
      builder: (BuildContext context, (String?, String) _) {
        final ServerSession? server = console.stage.server;
        final String name =
            server?.label ?? reactorText(SharedText.shellAllServers);
        return Button.ghost(
          id: id,
          truncate: true,
          onPressed: console.frame.toggleSide,
          semanticLabel: '$name, ${reactorText(SharedText.frameShowServers)}',
          child: StyledBox(
            tag: BoxTag.span,
            styles: const <BoxStyle>[_line],
            children: <Widget>[
              if (server != null) LiveMark(server),
              StyledBox.text(name, styles: const <BoxStyle>[_cut]),
              Icon.catalogue(ArcaneIcon.chevronDown, size: IconSize.sm),
            ],
          ),
        );
      },
    );
  }

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    columnGap: Length.px(6),
    minWidth: Length.zero,
    maxWidth: Length.full,
    weight: 600,
  );
  static const BoxStyle _cut = BoxStyle(
    display: BoxDisplay.block,
    minWidth: Length.zero,
    overflowX: BoxOverflow.hidden,
    ellipsis: true,
    whiteSpace: WhiteSpace.nowrap,
  );
}
