import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/error_text.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../service/react_exceptions.dart';
import '../state/loads.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';
import 'follow.dart';
import 'silent_server.dart';

/// Something that is read from a server, in its four cases: nothing yet, on
/// its way, failed, there. Values that are there stay after a failure, and
/// the header of the place says how old they are.
class LoadArea extends StatelessWidget {
  const LoadArea({
    required this.source,
    required this.loading,
    required this.failed,
    required this.builder,
    this.isEmpty,
    this.empty,
    this.height,
    super.key,
  });

  final Loads source;

  /// "Loading worlds".
  final String loading;

  /// "Worlds could not be loaded".
  final String failed;

  /// Builds what shows once there is something. It follows [source] itself
  /// where that changes on.
  final Widget Function(BuildContext context) builder;
  final bool Function()? isEmpty;
  final Widget Function(BuildContext context)? empty;

  /// Held in every case, so that nothing jumps.
  final double? height;

  @override
  Widget build(BuildContext context) {
    final Widget area = Follow<(_Case, Object?)>(
      of: <Watchable>[source],
      pick: _look,
      builder: (BuildContext context, (_Case, Object?) now) => switch (now.$1) {
        _Case.there => builder(context),
        _Case.empty => empty!(context),
        _Case.loading => WorkLoading(loading),
        _Case.failed => FailedArea(
          title: failed,
          error: now.$2!,
          retry: source.now,
        ),
      },
    );
    final double? height = this.height;
    if (height == null) return area;
    return StyledBox(
      styles: <BoxStyle>[
        _held,
        BoxStyle(minHeight: Length.px(height)),
      ],
      children: <Widget>[area],
    );
  }

  (_Case, Object?) _look() {
    if (source.hasValue) {
      final bool nothing = empty != null && (isEmpty?.call() ?? false);
      return (nothing ? _Case.empty : _Case.there, null);
    }
    // A second try keeps the reason on screen until it has an answer.
    final Object? error = source.error;
    return error == null ? (_Case.loading, null) : (_Case.failed, error);
  }

  static const BoxStyle _held = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    shrink: 0,
  );
}

enum _Case { loading, failed, empty, there }

/// Says why something is not there, and tries again where that can help. On a
/// server that does not answer at all it is the same everywhere.
class FailedArea extends StatelessWidget {
  const FailedArea({
    required this.title,
    required this.error,
    this.retry,
    super.key,
  });

  final String title;
  final Object error;
  final Future<void> Function()? retry;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final ServerSession? server = console.stage.server;
    if (server == null || error is! ReactUnavailable) return _failed();
    return Follow<bool>(
      of: <Watchable>[console.live.watch(server.serverId)],
      pick: () => console.live.isSilent(server.serverId),
      builder: (BuildContext context, bool silent) =>
          silent ? SilentServer(server) : _failed(),
    );
  }

  Widget _failed() => WorkEmpty.failed(
    title: title,
    reason: fullReactorError(error),
    actions: <Widget>[
      if (retry != null && worthAnotherTry(error))
        Button.outline(
          label: reactorText(SharedText.frameTryAgain),
          onPressed: () => retry!().ignore(),
        ),
    ],
  );
}
