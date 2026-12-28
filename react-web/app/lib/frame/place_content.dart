import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../service/react_exceptions.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';
import '../ui/action_button.dart';
import '../ui/follow.dart';
import '../ui/place_scroll.dart';
import 'dock_panel.dart';
import 'frame_state.dart';
import 'page_keys.dart';
import 'place_header.dart';
import 'place_states.dart';
import 'place_view.dart';
import 'stage.dart';

/// The middle of the page: the place that shows, or why there is none.
class PlaceContent extends StatelessWidget {
  const PlaceContent({super.key});

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<Object>(
      of: <Watchable>[console.stage],
      pick: () => switch (console.stage.shown) {
        final ShownPlace shown => shown.model,
        final ShownProblem shown => (shown.place, shown.server, shown.problem),
      },
      builder: (BuildContext context, Object key) =>
          switch (console.stage.shown) {
            final ShownPlace shown => _Place(shown),
            final ShownProblem shown => WorkFade(
              show: key,
              fills: true,
              child: PlaceProblemView(shown),
            ),
          },
    );
  }
}

class _Place extends StatelessWidget {
  const _Place(this.shown);

  final ShownPlace shown;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final PlaceModel model = shown.model;
    // One object for as long as the place shows, so that a change in the
    // header or the frame leaves it alone.
    final Widget body = WorkFade(
      show: model,
      fills: true,
      child: Builder(
        builder: (BuildContext context) => shown.view.body(context, model),
      ),
    );
    final ServerSession? server = shown.server;
    final Widget page = Follow<(FrameFit, bool, Object?, Object?, bool)>(
      of: <Watchable>[
        console.frame,
        console.layout,
        model,
        ...model.watches,
        if (server != null) console.live.watch(server.serverId),
      ],
      pick: () {
        final DockView? dock = dockOf(context, console);
        return (
          console.frame.fit,
          dock != null && console.frame.dockShows(dock),
          model.headerState,
          model.dockState,
          server != null && console.live.isSilent(server.serverId),
        );
      },
      builder:
          (BuildContext context, (FrameFit, bool, Object?, Object?, bool) now) {
            final bool phone = now.$1 == FrameFit.phone;
            final HeaderView header = shown.view.header(context, model);
            final DockView? dock = shown.view.dock(context, model);
            final DockView? docked = phone ? dock : null;
            final bool docks = docked != null && now.$2;
            final bool tabbed = docked != null || header.tabs.isNotEmpty;
            return StyledBox(
              styles: const <BoxStyle>[_column],
              children: <Widget>[
                PlaceHeader(
                  key: ValueKey<PlaceModel>(model),
                  header,
                  server: server,
                  phone: phone,
                  stale: now.$5 ? _silent(header, server!) : header.stale,
                  dock: docked?.title,
                  showsDock: docks,
                  onDock: (bool shows) => console.frame.dockTab = shows,
                  details: phone || dock == null || dock.byRow
                      ? null
                      : _details(console.frame, dock, shows: now.$2),
                ),
                StyledBox(
                  id: tabbed ? WorkTabs.panelOf(placeTabs) : null,
                  semantics: tabbed
                      ? BoxSemantics(
                          role: BoxRole.tabPanel,
                          label: docks ? docked.title : _nameOf(header),
                        )
                      : const BoxSemantics(),
                  styles: const <BoxStyle>[_column],
                  children: <Widget>[
                    StyledBox(
                      styles: <BoxStyle>[_column, if (docks) _hidden],
                      children: <Widget>[body],
                    ),
                    if (docks) PlaceScroll(child: PlaceDock(shown)),
                  ],
                ),
                if (phone && header.saves)
                  if (header.primary case final HeaderAction save)
                    _SaveBar(save),
              ],
            );
          },
    );
    return server == null ? page : _Dimmed(server, child: page);
  }

  static StaleMark? _silent(HeaderView header, ServerSession server) =>
      switch (header.stale?.readAt ?? header.readAt) {
        final DateTime at => StaleMark(
          readAt: at,
          error: const ReactUnavailable(),
          retry: server.connection.retryNow,
        ),
        null => null,
      };

  static HeaderAction _details(
    FrameState frame,
    DockView dock, {
    required bool shows,
  }) => HeaderAction(
    reactorText(SharedText.frameKeyDetails),
    icon: ArcaneIcon.panelRight,
    pressed: shows,
    keys: 'Mod+J',
    onPressed: () => shows ? frame.hideDock(dock) : frame.showDock(dock.id),
  );

  static String _nameOf(HeaderView header) {
    for (final HeaderTab tab in header.tabs) {
      if (tab.id == header.tab) return tab.label;
    }
    return header.title;
  }

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    basis: Length.zero,
    minWidth: Length.zero,
    minHeight: Length.zero,
  );
  static const BoxStyle _hidden = BoxStyle(display: BoxDisplay.none);
}

/// Values that nobody confirms any more are in muted ink.
class _Dimmed extends StatelessWidget {
  const _Dimmed(this.server, {required this.child});

  final ServerSession server;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<bool>(
      of: <Watchable>[console.live.watch(server.serverId)],
      pick: () => console.live.isSilent(server.serverId),
      builder: (BuildContext context, bool silent) => StyledBox(
        styles: <BoxStyle>[
          _Place._column,
          if (silent) BoxStyle(color: WorkColors.of(context).muted),
        ],
        children: <Widget>[child],
      ),
    );
  }
}

/// The bar under the content of a phone, with the button that saves.
const String saveBar = 'save-bar';

/// On a phone the button that saves stands where the thumb is.
class _SaveBar extends StatelessWidget {
  const _SaveBar(this.save);

  final HeaderAction save;

  static const BoxStyle _bar = BoxStyle(
    display: BoxDisplay.flex,
    justify: BoxAlign.end,
    shrink: 0,
    padding: Insets.all(Length.px(8)),
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      id: saveBar,
      styles: <BoxStyle>[
        _bar,
        BoxStyle(
          background: c.panel,
          border: BoxLines.only(top: BoxLine(1, c.divider)),
        ),
      ],
      children: <Widget>[ActionButton(save, main: true, inBar: true)],
    );
  }
}
