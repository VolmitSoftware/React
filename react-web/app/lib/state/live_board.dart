import 'dart:async';

import 'package:clock/clock.dart';

import '../host/react_host.dart' show FrameBeat;
import 'connection_manager.dart';
import 'fleet_live_model.dart';
import 'fleet_manager.dart';
import 'server_live.dart';
import 'notifier.dart';
import 'standing.dart';

final class _Signal extends Notifier {
  void fire() {
    if (!disposed) notifyListeners();
  }
}

/// What every saved server said last. News of one server reaches only those
/// who watch it, and at most once per frame.
class LiveBoard {
  LiveBoard(this._fleet, FrameBeat Function(void Function() paint) beat)
    : _model = FleetLiveModel(_fleet.liveSources()) {
    _beat = beat(_paint);
    _changes = _model.changes.listen(_onChange);
    _fleet.addListener(_followFleet);
    _model.servers.forEach(_trackSilence);
  }

  final FleetManager _fleet;
  final FleetLiveModel _model;
  late final FrameBeat _beat;
  late final StreamSubscription<String?> _changes;

  final Map<String, _Signal> _watched = <String, _Signal>{};
  final _Signal _all = _Signal();
  final _Signal _now = _Signal();
  final Set<String> _news = <String>{};
  bool _everyone = false;
  final Map<String, DateTime> _silent = <String, DateTime>{};

  FleetServerLive? server(String id) => _model.server(id);

  /// In the order of the list.
  List<FleetServerLive> get servers => _model.servers;

  /// Tells when something about the server [id] changed.
  Watchable watch(String id) => _watched.putIfAbsent(id, _Signal.new);

  /// Tells once per frame when something about any server changed.
  Watchable get all => _all;

  /// Tells at once, also while the page is hidden. For what a person reads
  /// in the title of a tab, not for drawing.
  Watchable get now => _now;

  /// Since when the server [id] has not answered. Null while it does, and
  /// before it was asked.
  DateTime? silentSince(String id) => _silent[id];

  /// Whether the server [id] was tried and does not answer.
  bool isSilent(String id) => switch (server(id)) {
    final FleetServerLive now => Link.of(now) == Link.noAnswer,
    null => false,
  };

  void _followFleet() => _model.update(_fleet.liveSources());

  void _onChange(String? id) {
    if (id == null) {
      _everyone = true;
      _silent.removeWhere((String each, DateTime _) => server(each) == null);
      servers.forEach(_trackSilence);
    } else {
      _news.add(id);
      if (server(id) case final FleetServerLive news) _trackSilence(news);
    }
    _now.fire();
    _beat.schedule();
  }

  void _trackSilence(FleetServerLive server) {
    if (server.access != ConnAccess.granted || server.state == ConnState.live) {
      _silent.remove(server.id);
    } else if (server.state != ConnState.connecting) {
      _silent.putIfAbsent(server.id, clock.now);
    }
  }

  void _paint() {
    final Set<String> news = _news.toSet();
    final bool everyone = _everyone;
    _news.clear();
    _everyone = false;
    for (final MapEntry<String, _Signal> each in _watched.entries.toList()) {
      if (everyone || news.contains(each.key)) each.value.fire();
    }
    _all.fire();
  }

  void dispose() {
    _fleet.removeListener(_followFleet);
    unawaited(_changes.cancel());
    _beat.dispose();
    _model.dispose();
    for (final _Signal signal in _watched.values) {
      signal.dispose();
    }
    _all.dispose();
    _now.dispose();
  }
}
