import 'dart:async';

import '../../model/profiler.dart';
import '../../service/client_interfaces.dart';
import '../../state/fleet_storage.dart';
import '../../state/polled.dart' show PageSight;
import '../../state/profiler_view.dart';
import 'profile_source.dart';

/// The profile of the sampler of one server, of all its code or of one
/// plugin. Only the one that shows asks the server.
final class LiveProfile extends ProfileSource {
  LiveProfile(
    this._client, {
    required this._storage,
    required this._sight,
    required this._onAll,
    required super.identity,
    required super.onView,
    required super.onDetails,
  }) : _control = ProfilerViewController(_client, storage: _storage);

  final IProfilerClient _client;
  final FleetStorage _storage;
  final PageSight _sight;
  final void Function() _onAll;

  ProfilerViewController _control;
  bool _running = false;
  bool _heard = false;
  StreamSubscription<bool>? _sightSub;
  ProfileData? _profile;
  ProfilerStatus? _status;
  ProfilerOwners _owners = ProfilerOwners.empty;

  /// Asks the server, starts and stops it.
  ProfilerViewController get control => _control;

  @override
  ProfileData? get profile => _profile;

  /// What the sampler does. Null until the first answer.
  ProfilerStatus? get status => _control.status ?? _status;

  @override
  (String, String)? get only {
    final String? owner = _control.owner;
    return owner == null ? null : (owner, _nameOf(owner));
  }

  @override
  void Function()? get onAll => _control.owner == null ? null : _onAll;

  String _nameOf(String owner) {
    for (final ProfilerOwner each in _owners.owners) {
      if (each.id == owner) return each.name;
    }
    return owner;
  }

  /// Shows the part of [owner] alone, or everything for null.
  void narrow(String? owner) {
    if (owner == _control.owner) return;
    final ProfilerViewController before = _control;
    _hear(false);
    _control = ProfilerViewController(
      _client,
      owner: owner,
      storage: _storage,
      idle: before.idle,
    );
    before.dispose();
    _profile = null;
    forgetRows();
    if (_running && _sight.visible) _hear(true);
    notifyListeners();
  }

  void start() {
    if (_running) return;
    _running = true;
    _sightSub = _sight.visibleChanges.listen(_hear);
    if (_sight.visible) _hear(true);
  }

  void stop() {
    _running = false;
    unawaited(_sightSub?.cancel());
    _sightSub = null;
    _hear(false);
  }

  /// The controller asks as long as somebody listens to it.
  void _hear(bool hears) {
    if (hears == _heard) return;
    _heard = hears;
    hears ? _control.addListener(_take) : _control.removeListener(_take);
  }

  void _take() {
    _status = _control.status ?? _status;
    _owners = _control.owners ?? _owners;
    final ProfileData? next = _control.data;
    final ProfileData? now = _profile;
    // The state of the sampler moves on each second. What it has counted is
    // another thing.
    if (next == null ||
        now == null ||
        !identical(next.tree, now.tree) ||
        !identical(next.owners, now.owners) ||
        !identical(next.hot, now.hot)) {
      _profile = next;
    }
    notifyListeners();
  }

  @override
  void dispose() {
    if (disposed) return;
    stop();
    _control.dispose();
    super.dispose();
  }
}
