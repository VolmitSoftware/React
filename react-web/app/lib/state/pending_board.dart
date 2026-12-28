import 'fleet_manager.dart';
import 'notifier.dart';
import 'server_session.dart';

/// The unsaved edits of every server. While there are some the browser asks
/// before the page closes.
final class PendingBoard extends Notifier {
  PendingBoard(this._fleet, this._warnBeforeClose) {
    _fleet.addListener(_follow);
    _follow();
  }

  final FleetManager _fleet;
  final void Function(bool warns) _warnBeforeClose;
  final Map<String, ServerSession> _followed = <String, ServerSession>{};
  bool _warns = false;

  /// The edits of Tuning and the texts of API packs together.
  int countOf(String serverId) {
    final ServerSession? session = _fleet.sessionFor(serverId);
    return session == null ? 0 : session.edits.count + session.drafts.count;
  }

  /// The servers with unsaved edits, in the order of the list.
  List<ServerSession> get servers => <ServerSession>[
    for (final ServerSession session in _fleet.sessions)
      if (countOf(session.serverId) > 0) session,
  ];

  void _follow() {
    final Map<String, ServerSession> now = <String, ServerSession>{
      for (final ServerSession session in _fleet.sessions) session.key: session,
    };
    _followed.removeWhere(
      (String key, ServerSession _) => !now.containsKey(key),
    );
    for (final MapEntry<String, ServerSession> entry in now.entries) {
      if (_followed.containsKey(entry.key)) continue;
      _followed[entry.key] = entry.value;
      entry.value.edits.addListener(_changed);
      entry.value.drafts.addListener(_changed);
    }
    _changed();
  }

  void _changed() {
    if (disposed) return;
    final bool warns = servers.isNotEmpty;
    if (warns != _warns) {
      _warns = warns;
      _warnBeforeClose(warns);
    }
    notifyListeners();
  }

  @override
  void dispose() {
    if (disposed) return;
    _fleet.removeListener(_follow);
    if (_warns) _warnBeforeClose(false);
    super.dispose();
  }
}
