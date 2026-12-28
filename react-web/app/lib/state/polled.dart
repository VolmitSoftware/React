import 'dart:async';

import 'package:clock/clock.dart';

import '../service/react_exceptions.dart';
import 'loads.dart';
import 'notifier.dart';

/// Whether the page shows. A hidden one asks a server for nothing.
abstract interface class PageSight {
  bool get visible;
  Stream<bool> get visibleChanges;
}

/// A value that is read again and again while somebody needs it. Never two
/// reads at once, and an error keeps the last value. Once the pairing has
/// ended only [now] asks.
final class Polled<T> extends Notifier implements Loads {
  Polled(this._read, {required this._every, required this._sight});

  final Future<T> Function() _read;
  final PageSight _sight;
  Duration _every;
  T? _value;
  Object? _error;
  DateTime? _readAt;
  int _stamp = 0;
  bool _running = false;
  bool _outdone = false;
  Future<void>? _inFlight;
  Timer? _next;
  StreamSubscription<bool>? _sightSub;

  T? get value => _value;
  @override
  bool get hasValue => _readAt != null;
  @override
  Object? get error => _error;
  @override
  DateTime? get readAt => _readAt;
  @override
  bool get loading => _inFlight != null;
  @override
  int get stamp => _stamp;

  /// The last read failed, and what shows is from before it.
  bool get stale => _error != null && hasValue;

  bool get running => _running;

  Duration get every => _every;

  set every(Duration next) {
    if (next == _every) return;
    _every = next;
    if (_running && _inFlight == null) _plan();
  }

  /// Reads now when what is there is older than [every], then again each
  /// [every] until [stop].
  void start() {
    if (_running || disposed) return;
    _running = true;
    _sightSub = _sight.visibleChanges.listen((bool visible) {
      if (visible) {
        _plan();
      } else {
        _next?.cancel();
      }
    });
    _plan();
  }

  void stop() {
    _running = false;
    _next?.cancel();
    _next = null;
    unawaited(_sightSub?.cancel());
    _sightSub = null;
  }

  bool get _over => switch (_error) {
    final Object error => reactErrorKind(error) == ReactErrorKind.revoked,
    null => false,
  };

  void _plan() {
    _next?.cancel();
    if (!_running || !_sight.visible || _inFlight != null || _over) return;
    final DateTime? last = _readAt;
    final Duration wait = last == null || _error != null && !hasValue
        ? Duration.zero
        : _every - clock.now().difference(last);
    if (wait <= Duration.zero) {
      unawaited(now());
    } else {
      _next = Timer(wait, () => unawaited(now()));
    }
  }

  /// Whoever waits for the first value, or for a fresh one, does not wait a
  /// whole [every] after one read that failed.
  Duration get _pause {
    final Object? error = _error;
    return error != null && _every > _sooner && worthAnotherTry(error)
        ? _sooner
        : _every;
  }

  static const Duration _sooner = Duration(seconds: 5);

  @override
  Future<void> now() => _inFlight ??= _run();

  /// Takes what somebody else has read. The answer to a read that is under
  /// way is older.
  void put(T fresh) {
    if (disposed) return;
    _outdone = _inFlight != null;
    _take(fresh);
    notifyListeners();
    if (_running) _plan();
  }

  void _take(T fresh) {
    _value = fresh;
    _error = null;
    _readAt = clock.now();
    _stamp++;
  }

  Future<void> _run() async {
    _next?.cancel();
    // Whoever asked sees that it loads only after this turn.
    await null;
    if (disposed) return;
    notifyListeners();
    try {
      final T fresh = await _read();
      if (disposed) return;
      if (!_outdone) _take(fresh);
    } on Object catch (failure) {
      if (disposed) return;
      if (!_outdone) _error = failure;
    } finally {
      _outdone = false;
      _inFlight = null;
    }
    notifyListeners();
    if (_running && _sight.visible && !_over) {
      _next?.cancel();
      _next = Timer(_pause, () => unawaited(now()));
    }
  }

  @override
  void dispose() {
    if (disposed) return;
    stop();
    super.dispose();
  }
}
