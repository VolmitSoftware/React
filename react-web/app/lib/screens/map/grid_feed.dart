import 'dart:async';

import 'package:clock/clock.dart';

import '../../model/heatmap.dart';
import '../../service/client_interfaces.dart';
import '../../state/loads.dart';
import '../../state/notifier.dart';
import '../../state/polled.dart' show PageSight;
import 'map_viewport.dart';

/// Asks for the grid under the view: while a hand moves the map at most every
/// [apart], never twice at once, and again after [every].
final class GridFeed extends Notifier implements Loads {
  GridFeed(this._client, this._sight);

  static const Duration apart = Duration(milliseconds: 250);
  static const Duration every = Duration(seconds: 10);

  final IHeatmapClient _client;
  final PageSight _sight;

  HeatmapGrid? _grid;
  MapQuery? _wanted;
  MapQuery? _asked;
  Object? _error;
  DateTime? _askedAt;
  DateTime? _answeredAt;
  int _stamp = 0;
  bool _running = false;
  Future<void>? _inFlight;
  Timer? _next;
  StreamSubscription<bool>? _sightSub;

  HeatmapGrid? get grid => _grid;
  MapQuery? get wanted => _wanted;
  @override
  bool get hasValue => _grid != null;
  @override
  bool get loading => _inFlight != null;
  @override
  Object? get error => _error;

  /// When the server took what shows.
  @override
  DateTime? get readAt => _grid?.capturedAt;
  @override
  int get stamp => _stamp;

  /// The last try failed, and what shows is from before it.
  bool get stale => _error != null && hasValue;

  void start() {
    if (_running || disposed) return;
    _running = true;
    _sightSub = _sight.visibleChanges.listen((bool _) => _plan());
    _plan();
  }

  void stop() {
    _running = false;
    _next?.cancel();
    unawaited(_sightSub?.cancel());
    _sightSub = null;
  }

  /// What has to be on screen now.
  void want(MapQuery query) {
    if (query == _wanted) return;
    final MapQuery? before = _wanted;
    _wanted = query;
    if (before?.world != query.world || before?.map != query.map) {
      _grid = null;
      _error = null;
      _stamp++;
      notifyListeners();
    }
    _plan();
  }

  void _plan() {
    _next?.cancel();
    if (!_running || !_sight.visible || _wanted == null || loading) return;
    final Object? error = _error;
    if (error != null && !worthAnotherTry(error)) return;
    final DateTime? asked = _askedAt;
    final Duration wait = asked == null
        ? Duration.zero
        : _wanted == _asked
        ? every - clock.now().difference(_answeredAt ?? asked)
        : apart - clock.now().difference(asked);
    if (wait <= Duration.zero) {
      unawaited(now());
    } else {
      _next = Timer(wait, () => unawaited(now()));
    }
  }

  @override
  Future<void> now() {
    final MapQuery? wanted = _wanted;
    if (wanted == null || disposed) return Future<void>.value();
    return _inFlight ??= _run(wanted);
  }

  Future<void> _run(MapQuery query) async {
    _next?.cancel();
    _asked = query;
    _askedAt = clock.now();
    // Whoever asked sees that it loads only after this turn.
    await null;
    if (disposed) return;
    notifyListeners();
    try {
      final HeatmapGrid fresh = await _client.heatmap(
        query.map,
        world: query.world,
        centerChunkX: query.x,
        centerChunkZ: query.z,
        radius: query.radius,
      );
      if (disposed) return;
      if (_showsStill(query)) {
        _grid = fresh;
        _error = null;
        _stamp++;
      }
    } on Object catch (failure) {
      if (disposed) return;
      if (_showsStill(query)) _error = failure;
    } finally {
      _answeredAt = clock.now();
      _inFlight = null;
    }
    notifyListeners();
    _plan();
  }

  /// An answer about the map before is of no use for this one.
  bool _showsStill(MapQuery query) =>
      query.world == _wanted?.world && query.map == _wanted?.map;

  @override
  void dispose() {
    if (disposed) return;
    stop();
    super.dispose();
  }
}
