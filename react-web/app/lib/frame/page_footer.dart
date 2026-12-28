import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../mcp/program_access.dart';
import '../model/alert.dart';
import '../model/role_info.dart';
import '../routes/place.dart';
import '../screens/servers/server_details.dart';
import '../state/server_live.dart';
import '../state/grants.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';
import '../state/standing.dart';
import '../ui/follow.dart';
import '../ui/marks.dart';
import '../ui/nothing.dart';
import '../ui/reading.dart';
import 'frame_state.dart';
import 'go_to.dart';
import 'place_rows.dart';
import 'server_rows.dart';

/// The line of state under everything. Each part of it follows what it shows.
class PageFooter extends StatelessWidget {
  const PageFooter({super.key});

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(FrameFit, String?)>(
      of: <Watchable>[console.frame, console.stage],
      pick: () => (console.frame.fit, console.stage.server?.key),
      builder: (BuildContext context, (FrameFit, String?) now) {
        final bool phone = now.$1 == FrameFit.phone;
        final ServerSession? server = console.stage.server;
        return WorkBar.footer(
          start: <Widget>[
            if (server != null && phone)
              _Connection(server, key: ValueKey<String>(server.key))
            else if (server != null) ...<Widget>[
              _Name(server),
              _Role(server),
              _Unsaved(server),
            ],
          ],
          end: <Widget>[
            // It comes and goes, and moves nothing at this end.
            const _Alerts(),
            if (server != null && !phone)
              _Connection(server, key: ValueKey<String>(server.key)),
            if (!phone) ...<Widget>[
              Button.ghost(
                label: reactorText(SharedText.frameShortcuts),
                size: ButtonSize.sm,
                onPressed: () => console.frame.shortcutsOpen = true,
              ),
              if (console.host.samples)
                StyledBox.text(reactorText(SharedText.frameSampleData)),
            ],
            const ProgramAccess(),
          ],
        );
      },
    );
  }
}

/// "Survival", and "Paper 26.4.1" once the server has said it.
class _Name extends StatelessWidget {
  const _Name(this.server);

  final ServerSession server;

  @override
  Widget build(BuildContext context) => Follow<(String, String)>(
    of: <Watchable>[ReactConsole.of(context).fleet, server.identity],
    pick: () => (server.label, server.identity.software),
    builder: (BuildContext context, (String, String) now) => StyledBox(
      styles: const <BoxStyle>[_parts],
      children: <Widget>[
        StyledBox.text(
          now.$1,
          title: now.$1,
          styles: <BoxStyle>[
            oneLine,
            const BoxStyle(maxWidth: Length.px(200)),
            BoxStyle(color: WorkColors.of(context).ink),
          ],
        ),
        if (now.$2.isNotEmpty)
          StyledBox.text(
            now.$2,
            reading: sideFor(context, now.$2),
            styles: const <BoxStyle>[BoxStyle(whiteSpace: WhiteSpace.nowrap)],
          ),
      ],
    ),
  );
}

class _Role extends StatelessWidget {
  const _Role(this.server);

  final ServerSession server;

  @override
  Widget build(BuildContext context) => Follow<(String?, bool)>(
    of: <Watchable>[ReactConsole.of(context).roles],
    pick: () {
      final RoleInfo? role = roleOf(server);
      return (
        roleWord(role?.role),
        role != null && !roleAllows(role, Need.operate),
      );
    },
    builder: (BuildContext context, (String?, bool) now) {
      final (String? role, bool readsOnly) = now;
      if (role == null) return nothing;
      return StyledBox(
        styles: const <BoxStyle>[
          _parts,
          BoxStyle(columnGap: Length.px(5)),
        ],
        children: <Widget>[
          if (readsOnly) Icon.catalogue(ArcaneIcon.lock, size: IconSize.xs),
          StyledBox.text(
            readsOnly
                ? reactorText(SharedText.roleReadOnly, <String, Object?>{
                    'role': role,
                  })
                : role,
          ),
        ],
      );
    },
  );
}

/// Leads to the edits that were not saved. Tuning itself has a button for its
/// own.
class _Unsaved extends StatelessWidget {
  const _Unsaved(this.server);

  final ServerSession server;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(int, int)>(
      of: <Watchable>[console.pending, console.stage],
      pick: () => (
        console.stage.shown.place is TuningPlace ? 0 : server.edits.count,
        server.drafts.count,
      ),
      builder: (BuildContext context, (int edits, int drafts) now) =>
          now.$1 + now.$2 == 0
          ? nothing
          : Button.ghost(
              size: ButtonSize.sm,
              onPressed: () => openPlace(
                console,
                now.$1 > 0 ? server.edits.place : server.drafts.place,
              ),
              child: StyledBox.text(
                unsavedText(now.$1 + now.$2),
                tag: BoxTag.span,
                styles: <BoxStyle>[
                  BoxStyle(
                    color: WorkColors.of(context).inkOf(WorkTone.accent),
                  ),
                ],
              ),
            ),
    );
  }
}

/// How this browser reaches the server. A press shows the details of it.
class _Connection extends StatelessWidget {
  const _Connection(this.server, {super.key});

  final ServerSession server;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(String, WorkTone)>(
      of: <Watchable>[console.live.watch(server.serverId)],
      pick: () {
        final FleetServerLive? now = console.live.server(server.serverId);
        final Link link = now == null ? Link.checking : Link.of(now);
        return (
          link.text,
          switch (link) {
            Link.live => WorkTone.success,
            Link.checking => WorkTone.neutral,
            Link.ended => WorkTone.warning,
            Link.noAnswer || Link.otherServer => WorkTone.problem,
          },
        );
      },
      builder: (BuildContext context, (String, WorkTone) now) => WorkPopover(
        label: server.label,
        position: FloatingPosition.topEnd,
        width: 340,
        trigger: Button.ghost(
          size: ButtonSize.sm,
          onPressed: () {},
          child: StyledBox(
            tag: BoxTag.span,
            styles: const <BoxStyle>[
              _parts,
              BoxStyle(columnGap: Length.px(6)),
            ],
            children: <Widget>[
              Icon.catalogue(
                switch (now.$2) {
                  WorkTone.success => ArcaneIcon.circleCheck,
                  WorkTone.warning => ArcaneIcon.lock,
                  WorkTone.problem => ArcaneIcon.circleAlert,
                  _ => ArcaneIcon.clock,
                },
                size: IconSize.xs,
                tint: WorkColors.of(context).inkOf(now.$2),
              ),
              StyledBox.text(now.$1),
            ],
          ),
        ),
        closeLabel: reactorText(SharedText.frameClose),
        // A row has 3 px of its own above its field.
        builder: (VoidCallback _) => StyledBox(
          styles: const <BoxStyle>[
            BoxStyle(padding: Insets.only(top: Length.px(9))),
          ],
          children: <Widget>[ServerDetails(server.serverId)],
        ),
      ),
    );
  }
}

/// "2 alerts", over all servers and with the same count as the side column.
class _Alerts extends StatelessWidget {
  const _Alerts();

  /// The height of the button. The first alert would push the page up on a
  /// phone, where nothing else may stand in this line.
  static const BoxStyle _strut = BoxStyle(
    on: <BoxOn>[
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(int, AlertSeverity?)>(
      of: <Watchable>[console.alerts],
      pick: () => (console.alerts.open.length, console.alerts.worstOf()),
      builder: (BuildContext context, (int, AlertSeverity?) open) {
        if (open.$1 == 0) return const StyledBox(styles: <BoxStyle>[_strut]);
        final WorkTone tone = toneOfSeverity(open.$2!);
        return Button.ghost(
          size: ButtonSize.sm,
          href: console.route.href(const AlertsPlace()),
          onNavigate: (Uri _) => openPlace(console, const AlertsPlace()),
          child: StyledBox.text(
            alertsText(open.$1),
            tag: BoxTag.span,
            styles: <BoxStyle>[
              BoxStyle(color: WorkColors.of(context).inkOf(tone)),
            ],
          ),
        );
      },
    );
  }
}

const BoxStyle _parts = BoxStyle(
  display: BoxDisplay.inlineFlex,
  align: BoxAlign.center,
  columnGap: Length.px(12),
  minWidth: Length.zero,
  whiteSpace: WhiteSpace.nowrap,
);
