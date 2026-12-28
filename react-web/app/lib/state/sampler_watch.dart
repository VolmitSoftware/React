import '../model/profiler.dart';
import '../service/client_interfaces.dart';
import 'connection_manager.dart';
import 'live_board.dart';
import 'notifier.dart';
import 'polled.dart';
import 'server_session.dart';

/// Whether the profiler of the server on screen runs. Only one is asked at a
/// time, and only while it answers.
class SamplerWatch extends Notifier {
  SamplerWatch(this._live, this._sight);

  static const Duration every = Duration(seconds: 15);

  final LiveBoard _live;
  final PageSight _sight;
  ServerSession? _server;
  Watchable? _board;
  Polled<ProfilerStatus>? _asked;
  ProfilerStatus? _told;
  bool _running = false;

  bool running(String serverId) => _running && _server?.serverId == serverId;

  /// The server that shows, null on a place of all servers.
  void show(ServerSession? server) {
    if (identical(server, _server) || disposed) return;
    _leave();
    _server = server;
    final IProfilerClient? client = server?.clientAs<IProfilerClient>();
    if (server != null && client != null) {
      _asked = Polled<ProfilerStatus>(
        client.profiler,
        every: every,
        sight: _sight,
      )..addListener(_look);
      _board = _live.watch(server.serverId)..addListener(_follow);
      _follow();
    }
    _look();
  }

  /// The Profiler knows it first when a person starts or stops it.
  void tell(String serverId, ProfilerStatus status) {
    if (_server?.serverId != serverId || identical(status, _told)) return;
    _told = status;
    _asked?.put(status);
  }

  void _follow() {
    final Polled<ProfilerStatus>? asked = _asked;
    final ServerSession? server = _server;
    if (asked == null || server == null) return;
    _live.server(server.serverId)?.state == ConnState.live
        ? asked.start()
        : asked.stop();
  }

  void _look() {
    final bool running = _asked?.value?.running ?? false;
    if (running == _running || disposed) return;
    _running = running;
    notifyListeners();
  }

  void _leave() {
    _board?.removeListener(_follow);
    _board = null;
    _asked?.dispose();
    _asked = null;
    _told = null;
  }

  @override
  void dispose() {
    if (disposed) return;
    _leave();
    super.dispose();
  }
}
