/// What a role, a lost connection or the choice of Simple takes away.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../state/grants.dart';
import '../state/notifier.dart';
import '../state/preferences.dart';
import '../state/server_session.dart';
import 'follow.dart';

/// A control that says why it cannot be used. A disabled one takes no focus,
/// so the box around it does.
class Gated extends StatelessWidget {
  const Gated({
    required this.grant,
    required this.label,
    required this.builder,
    super.key,
  });

  final Grant grant;

  /// The name of the control.
  final String label;
  final Widget Function(bool enabled) builder;

  static const BoxStyle _box = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    shrink: 0,
    corners: BoxCorners.all(Length.px(4)),
    cursor: BoxCursor.notAllowed,
  );
  static const BoxStyle _through = BoxStyle(
    display: BoxDisplay.inlineFlex,
    catchesPointer: false,
  );

  @override
  Widget build(BuildContext context) => switch (grant) {
    Allowed() => builder(true),
    Refused(:final String reason) => ArcaneTooltip(
      text: reason,
      child: StyledBox(
        tabIndex: 0,
        semantics: BoxSemantics(
          role: BoxRole.button,
          label: '$label, $reason',
          disabled: true,
        ),
        styles: const <BoxStyle>[_box],
        children: <Widget>[
          StyledBox(
            inert: true,
            semantics: BoxSemantics.decoration,
            styles: const <BoxStyle>[_through],
            children: <Widget>[builder(false)],
          ),
        ],
      ),
    ),
  };
}

/// Asks what may be done on [server] now, and again when its connection or
/// its role changes.
class GrantBuilder extends StatelessWidget {
  const GrantBuilder({
    required this.server,
    required this.need,
    required this.builder,
    super.key,
  });

  final ServerSession server;
  final Need need;
  final Widget Function(BuildContext context, Grant grant) builder;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<String?>(
      of: grantSources(console, server),
      pick: () => switch (grantFor(server, need)) {
        Allowed() => null,
        Refused(:final String reason) => reason,
      },
      builder: (BuildContext context, String? reason) =>
          builder(context, reason == null ? const Allowed() : Refused(reason)),
    );
  }
}

/// What tells when a right may have changed, for a `Follow` or a model.
List<Watchable> grantSources(ReactConsole console, ServerSession server) =>
    <Watchable>[console.live.watch(server.serverId), console.roles];

/// "14 more in Advanced", at the end of what Simple shortens. A press
/// switches.
class HiddenRows extends StatelessWidget {
  const HiddenRows(this.count, {super.key});

  final int count;

  @override
  Widget build(BuildContext context) => AdvancedLine(
    reactorText(SharedText.gateMoreInAdvanced, <String, Object?>{
      'count': count,
    }),
    onTap: () => ReactConsole.of(context).showMode(ReactorMode.advanced),
  );
}

/// What Advanced has more, as the last line of a list and at the edge of its
/// text.
class AdvancedLine extends StatelessWidget {
  const AdvancedLine(this.text, {required this.onTap, super.key});

  final String text;
  final VoidCallback onTap;

  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    minHeight: Length.px(WorkSize.row),
    padding: Insets.symmetric(horizontal: Length.px(8)),
    corners: BoxCorners.all(Length.px(4)),
    cursor: BoxCursor.pointer,
    textAlign: TextAlign.start,
    on: <BoxOn>[
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      tag: BoxTag.button,
      onTap: onTap,
      styles: <BoxStyle>[
        _row,
        BoxStyle(
          color: c.muted,
          on: <BoxOn>[
            BoxOn(BoxWhen.hovered, BoxStyle(background: c.hover, color: c.ink)),
          ],
        ),
      ],
      children: <Widget>[TextRun(text)],
    );
  }
}
