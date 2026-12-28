/// What a role or a lost connection takes away.
library;

import 'package:arcane_ui/arcane_ui.dart';

import '../console.dart';
import '../state/grants.dart';
import '../state/notifier.dart';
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
