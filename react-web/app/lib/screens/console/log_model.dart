import 'dart:convert';
import 'dart:typed_data';

import 'package:clock/clock.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/text/operate_text.dart';
import '../../state/connection_manager.dart';
import '../../state/grants.dart';
import '../../state/log_controller.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../state/undo.dart';
import '../../ui/gate.dart';
import 'log_lines.dart';

/// The log of one server as a person has set it up: what they search in it,
/// and which hit they stand on.
final class LogModel extends Notifier {
  LogModel(this.console, this.server);

  final ReactConsole console;
  final ServerSession server;
  final LogLines lines = LogLines();

  String _query = '';
  LogShown _levels = LogShown.all;
  int? _hit;
  int _jump = 0;
  int _toEnd = 0;
  bool _shown = false;
  bool _hears = false;
  bool _started = false;
  bool _troubled = false;
  bool _cleared = false;
  DateTime? _workedAt;
  List<Watchable> _sources = const <Watchable>[];

  LogController get _log => server.logs;

  String get query => _query;
  LogShown get levels => _levels;

  /// The number of the line that the search stands on.
  int? get hit => _hit;

  /// Another number each time the log has to show [hit].
  int get jump => _jump;

  /// Another number each time the log has to go to its end.
  int get toEnd => _toEnd;

  bool get paused => _log.paused;
  int get held => _log.heldCount;
  int get dropped => _log.droppedCount;
  bool get loading => _log.loading;
  Object? get error => _log.error;
  bool get reconnecting => _log.reconnecting;

  /// Whether the server has let this page read its log.
  bool get answered => lines.count > 0 || _started && !loading && error == null;

  Grant get grant => grantFor(server, Need.readLog);

  /// Whether the person has emptied the view, and not the server.
  bool get cleared => _cleared;

  /// Null unless lines show that could not be read on.
  StaleMark? get stale => switch ((error, _workedAt)) {
    (final Object error, final DateTime at)
        when lines.count > 0 && server.connection.state == ConnState.live =>
      StaleMark(readAt: at, error: error, retry: retry),
    _ => null,
  };

  void open() {
    if (_shown) return;
    _shown = true;
    _sources = grantSources(console, server);
    for (final Watchable each in _sources) {
      each.addListener(_lookAtGrant);
    }
    _lookAtGrant();
  }

  void close() {
    if (!_shown) return;
    _shown = false;
    for (final Watchable each in _sources) {
      each.removeListener(_lookAtGrant);
    }
    _hear(false);
  }

  void _lookAtGrant() => _hear(_shown && grant is Allowed);

  void _hear(bool hears) {
    if (hears == _hears) return;
    _hears = hears;
    if (hears) {
      _log.addListener(_onLog);
      _onLog();
    } else {
      _log.removeListener(_onLog);
      if (!disposed) notifyListeners();
    }
  }

  void _onLog() {
    if (loading) _started = true;
    final bool troubled = error != null || reconnecting;
    if (troubled && !_troubled) _workedAt = clock.now();
    _troubled = troubled;
    lines.follow(_log.lines, _log.firstLine);
    if (lines.count > 0) _cleared = false;
    _keepHit();
    notifyListeners();
  }

  void retry() => _log.load().ignore();

  void search(String text) {
    if (text == _query) return;
    _query = text;
    _narrow();
  }

  void showLevels(LogShown levels) {
    if (levels == _levels) return;
    _levels = levels;
    _narrow();
  }

  void showAll() {
    _query = '';
    _levels = LogShown.all;
    _narrow();
  }

  void _narrow() {
    lines.show(_query, _levels);
    _hit = null;
    notifyListeners();
  }

  /// Goes to the next line with what is searched, or back with -1. The first
  /// step leads to the newest one, where the log stands.
  void step(int by) {
    final List<LogEntry> shown = lines.shown;
    if (_query.trim().isEmpty || shown.isEmpty) return;
    final int at = _hit == null
        ? -1
        : shown.indexWhere((LogEntry entry) => entry.number == _hit);
    final int next = at < 0 ? shown.length - 1 : (at + by) % shown.length;
    _hit = shown[next].number;
    _jump++;
    notifyListeners();
  }

  void _keepHit() {
    if (_hit case final int hit
        when lines.count == 0 || hit < lines.end - lines.count) {
      _hit = null;
    }
  }

  void goToEnd() {
    _hit = null;
    _toEnd++;
    notifyListeners();
  }

  void pause() => _log.setPaused(!paused);

  /// What a file name cannot hold everywhere.
  static final RegExp _noName = RegExp(r'[\\/:*?"<>|\s]+');

  void clear() {
    final int count = lines.count;
    if (count == 0) return;
    final Undo undo = _log.clear();
    _cleared = true;
    console.messages.done(
      'log ${server.serverId}',
      countedText(count, OperateText.logOneCleared, OperateText.logCleared),
      undo: undo,
    );
  }

  String get _text =>
      lines.shown.map((LogEntry entry) => entry.text).join('\n');

  void copy() => console
      .copy(
        _text,
        name: countedText(
          lines.shown.length,
          OperateText.logOneLine,
          OperateText.logLineCount,
        ),
      )
      .ignore();

  void save() => console
      .saveFile(
        '${server.label.replaceAll(_noName, '-')}.log',
        'text/plain;charset=utf-8',
        Uint8List.fromList(utf8.encode('$_text\n')),
      )
      .ignore();

  @override
  void dispose() {
    close();
    super.dispose();
  }
}
