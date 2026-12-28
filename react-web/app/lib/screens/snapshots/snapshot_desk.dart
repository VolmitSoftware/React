import 'dart:async';
import 'dart:typed_data';

import '../../console.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/snapshot.dart';
import '../../service/client_interfaces.dart';
import '../../state/grants.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import 'snapshot_words.dart';

/// What a person can do with a snapshot of one server, in the list and with
/// an open one.
final class SnapshotDesk extends Notifier {
  SnapshotDesk(this._console, this._server);

  final ReactConsole _console;
  final ServerSession _server;
  Set<String> _exporting = const <String>{};

  ISnapshotClient? get _client => _server.clientAs<ISnapshotClient>();

  /// The snapshots that are on their way into a file.
  Set<String> get exporting => _exporting;

  /// Why this person cannot delete one, null when they can.
  String? get refusal => switch (grantFor(_server, Need.operate)) {
    Allowed() => null,
    Refused(:final String reason) => reason,
  };

  Future<void> export(SnapshotMeta meta) async {
    final ISnapshotClient? client = _client;
    if (client == null || _exporting.contains(meta.id)) return;
    _set(<String>{..._exporting, meta.id});
    try {
      final SnapshotExport file = await client.exportSnapshot(meta);
      final Uint8List bytes = Uint8List.fromList(file.bytes);
      await _console.saveFile(
        file.filename.isEmpty ? snapshotFileName(meta) : file.filename,
        'application/gzip',
        // A server from before the export route answers with plain text.
        file.gzipped ? bytes : await _console.host.deflate(bytes),
      );
    } on Object catch (error) {
      _console.messages.failed(
        'snapshot-export',
        reactorText(CodeText.snapshotExportFailed),
        error: error,
        retry: MessageAction(
          reactorText(SharedText.frameTryAgain),
          () => export(meta).ignore(),
        ),
      );
    } finally {
      _set(<String>{
        for (final String id in _exporting)
          if (id != meta.id) id,
      });
    }
  }

  /// Asks first, as the server keeps nothing of it. True once it is gone.
  Future<bool> delete(SnapshotMeta meta) async {
    final String name = nameOf(meta);
    final bool heatmap = meta.kind == SnapshotKind.heatmap;
    // One that only the server has named is told by its time.
    final bool named = name != kindWord(meta);
    final Map<String, Object?> which = named
        ? <String, Object?>{'name': shortName(name)}
        : <String, Object?>{'time': takenShort(meta.createdAt)};
    final bool agreed = await _console.messages.ask(
      Question(
        reactorText(
          named
              ? CodeText.snapshotDeleteNamed
              : heatmap
              ? CodeText.snapshotDeleteHeatmap
              : CodeText.snapshotDeleteProfile,
          which,
        ),
        action: reactorText(CodeText.snapshotDelete),
        danger: true,
      ),
    );
    final ISnapshotClient? client = _client;
    if (!agreed || client == null || refusal != null) return false;
    try {
      await client.deleteSnapshot(meta.id);
      _console.messages.done(
        'snapshot',
        reactorText(
          named
              ? CodeText.snapshotNamedDeleted
              : heatmap
              ? CodeText.snapshotHeatmapDeleted
              : CodeText.snapshotProfileDeleted,
          which,
        ),
      );
      return true;
    } on Object catch (error) {
      _console.messages.failed(
        'snapshot',
        reactorText(CodeText.snapshotDeleteFailed),
        error: error,
      );
      return false;
    }
  }

  void _set(Set<String> exporting) {
    _exporting = exporting;
    if (!disposed) notifyListeners();
  }
}
