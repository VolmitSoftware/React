import 'dart:async';

import '../../console.dart';
import '../../frame/go_to.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/snapshot.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';

/// Has the server save what a place shows, one request at a time.
final class SnapshotSaver extends Notifier {
  SnapshotSaver(this._console, this._server);

  final ReactConsole _console;
  final ServerSession _server;
  bool _busy = false;

  bool get busy => _busy;

  /// Whether this server keeps snapshots.
  bool get offered => _server.supports<ISnapshotClient>();

  Future<void> save(SnapshotRequest request) async {
    final ISnapshotClient? client = _server.clientAs<ISnapshotClient>();
    if (client == null || _busy) return;
    _set(true);
    try {
      final SnapshotMeta saved = await client.createSnapshot(request);
      _console.messages.done(
        'snapshot',
        reactorText(CodeText.snapshotTaken),
        action: MessageAction(
          reactorText(SharedText.startOpen),
          () => openPlace(_console, SnapshotPlace(_server.serverId, saved.id)),
        ),
      );
    } on Object catch (error) {
      _console.messages.failed(
        'snapshot',
        reactorText(CodeText.snapshotFailed),
        error: error,
      );
    } finally {
      _set(false);
    }
  }

  void _set(bool busy) {
    _busy = busy;
    if (!disposed) notifyListeners();
  }
}
