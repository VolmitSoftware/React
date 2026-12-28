import 'dart:async';

import 'package:clock/clock.dart';

import '../model/server_revisions.dart';
import '../service/react_exceptions.dart';
import 'loads.dart';
import 'notifier.dart';
import 'revision_feed.dart';

/// Shared behaviour of the per-server data controllers: bound to one server
/// for life, refetch once (debounced) when the server bumps the controller's
/// revision kind, load again what failed once the server is back, and notify
/// listeners on every change. Screens listen with
/// [addListener] (a `Follow`), read [error] for the last load
/// and the futures returned by writes for their outcome.
abstract class LiveController extends Notifier implements Loads {
  /// The server every read and write of this controller goes to. Never
  /// changes; a different server has a different controller.
  final String serverId;
  final RevisionKind kind;
  final Duration refetchDelay;

  final RevisionFeed _revisions;
  StreamSubscription<RevisionKind>? _revisionSub;
  StreamSubscription<void>? _returnSub;
  Timer? _refetchTimer;
  Future<void>? _inFlight;
  bool _refetchAgain = false;
  bool _returned = false;
  bool _loading = false;
  bool _loadedOnce = false;
  Object? _error;
  int? _loadedAt;
  DateTime? _readAt;
  int _stamp = 0;

  LiveController({
    required this.kind,
    String? serverId,
    RevisionFeed? revisions,
    this.refetchDelay = const Duration(milliseconds: 250),
  }) : serverId = serverId ?? '',
       _revisions = revisions ?? RevisionFeed.none() {
    _revisionSub = _revisions.changes.listen((RevisionKind changed) {
      if (changed == kind) _onRevision();
    });
    _returnSub = _revisions.returns.listen((void _) => _onReturn());
  }

  @override
  bool get loading => _loading;
  @override
  Object? get error => _error;
  @override
  bool get hasValue => _loadedOnce;
  @override
  DateTime? get readAt => _readAt;
  @override
  int get stamp => _stamp;
  @override
  Future<void> now() => load();

  /// Fetches from the server. Subclasses merge the result with local edits.
  Future<void> fetch();

  /// Loads if nothing was loaded yet, also after a load that failed.
  void ensureLoaded() {
    if (disposed || _loadedOnce || _inFlight != null) return;
    scheduleMicrotask(() {
      if (!_loadedOnce && _inFlight == null) unawaited(load());
    });
  }

  /// A listener (a `Follow` in a screen) triggers the first load, so screens
  /// never need State to start a controller.
  @override
  void addListener(void Function() listener) {
    super.addListener(listener);
    ensureLoaded();
  }

  /// Loads now. Concurrent calls share one request.
  Future<void> load() {
    final Future<void>? running = _inFlight;
    if (running != null) return running;
    final Future<void> pending = _runLoad();
    _inFlight = pending;
    return pending;
  }

  Future<void> _runLoad() async {
    if (disposed) return;
    _loading = true;
    _loadedAt = _revisions[kind];
    notify();
    try {
      await fetch();
      _error = null;
      _loadedOnce = true;
      _readAt = clock.now();
    } on Object catch (e) {
      _error = e;
    } finally {
      _loading = false;
      _inFlight = null;
      final bool again = _returned && _error != null;
      _returned = false;
      notify();
      if (again && !disposed) {
        unawaited(load());
      } else if (_refetchAgain && !disposed) {
        _refetchAgain = false;
        _scheduleRefetch();
      }
    }
  }

  /// A load that is under way may still wait for the answer of before.
  void _onReturn() {
    if (disposed) return;
    if (_inFlight != null) {
      _returned = true;
    } else if (_error != null) {
      unawaited(load());
    }
  }

  void _onRevision() {
    if (disposed || !_loadedOnce) return;
    if (_revisions[kind] == _loadedAt) return;
    if (_inFlight != null) {
      _refetchAgain = true;
      return;
    }
    _scheduleRefetch();
  }

  void _scheduleRefetch() {
    _refetchTimer?.cancel();
    _refetchTimer = Timer(refetchDelay, () {
      _refetchTimer = null;
      if (disposed || _revisions[kind] == _loadedAt) return;
      unawaited(load());
    });
  }

  void notify() {
    if (disposed) return;
    _stamp++;
    notifyListeners();
  }

  /// Guards a write: a disposed controller (its server was removed) never
  /// sends anything.
  void ensureOpen() {
    if (disposed) throw const ReactUnavailable('Server removed');
  }

  @override
  void dispose() {
    if (disposed) return;
    _refetchTimer?.cancel();
    _refetchTimer = null;
    _revisionSub?.cancel();
    _revisionSub = null;
    _returnSub?.cancel();
    _returnSub = null;
    super.dispose();
  }
}
