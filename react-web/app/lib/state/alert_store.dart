import 'dart:convert';
import 'dart:developer' as developer;

import '../model/alert.dart';
import '../model/alert_thresholds.dart';
import 'fleet_storage.dart';

/// What a person has seen of the alerts of one server.
final class AlertMarks {
  const AlertMarks({required this.acked, required this.resolved});

  final Set<String> acked;
  final Set<String> resolved;
}

/// The limits and the alerts that a person has acknowledged, kept per
/// browser. Another tab may have written since, so the marks are read again
/// before each change.
class AlertStore {
  static const String ackedKey = 'reactor.alerts.acked';

  /// Marks of the time when an alert could also be cleared. They count as
  /// acknowledged.
  static const String resolvedKey = 'reactor.alerts.resolved';
  static const String thresholdsKey = 'reactor.alerts.thresholds';

  final FleetStorage storage;

  late Set<String> _acked;
  late Set<String> _resolved;
  late AlertThresholds _thresholds;

  final Map<String, DateTime> _firstSeenByKey = <String, DateTime>{};

  AlertStore(this.storage) {
    reload();
  }

  /// Takes over what another tab has written.
  void reload() {
    _readMarks();
    _thresholds = _loadThresholds();
  }

  void _readMarks() {
    _acked = _loadStringSet(ackedKey);
    _resolved = _loadStringSet(resolvedKey);
  }

  AlertThresholds get thresholds => _thresholds;

  set thresholds(AlertThresholds t) {
    _thresholds = t;
    storage.write(thresholdsKey, jsonEncode(t.toJson()));
  }

  bool isAcknowledged(String key) =>
      _acked.contains(key) || _resolved.contains(key);

  void acknowledge(Iterable<String> keys) {
    _readMarks();
    _acked.addAll(keys);
    _persistSet(ackedKey, _acked);
  }

  void reopen(Iterable<String> keys) {
    _readMarks();
    _acked.removeAll(keys);
    _resolved.removeAll(keys);
    _persistMarks();
  }

  /// The marks of one server, for [restoreMarks].
  AlertMarks marksOf(String serverId) {
    final String prefix = '$serverId/';
    bool own(String key) => key.startsWith(prefix);
    return AlertMarks(
      acked: _acked.where(own).toSet(),
      resolved: _resolved.where(own).toSet(),
    );
  }

  /// Puts back what [clearServer] took.
  void restoreMarks(AlertMarks marks) {
    _readMarks();
    _acked.addAll(marks.acked);
    _resolved.addAll(marks.resolved);
    _persistMarks();
  }

  void clearServer(String serverId) {
    final String prefix = '$serverId/';
    _readMarks();
    _acked.removeWhere((String key) => key.startsWith(prefix));
    _resolved.removeWhere((String key) => key.startsWith(prefix));
    _firstSeenByKey.removeWhere(
      (String key, DateTime _) => key.startsWith(prefix),
    );
    _persistMarks();
  }

  /// [live] with the time each alert was first seen, critical first, then
  /// the oldest. The mark of an alert that is no longer raised on a server in
  /// [reporting] (servers with data now) is forgotten, so its next occurrence
  /// counts again; servers without data keep theirs.
  List<FleetAlert> reconcile(
    List<FleetAlert> live, {
    Set<String> reporting = const <String>{},
  }) {
    final Set<String> liveKeys = <String>{
      for (final FleetAlert alert in live) alert.key,
    };
    _forgetEnded(liveKeys, reporting);
    _firstSeenByKey.removeWhere(
      (String key, DateTime _) => !liveKeys.contains(key),
    );
    return <FleetAlert>[
      for (final FleetAlert alert in live)
        alert.copyWith(
          firstSeen: _firstSeenByKey.putIfAbsent(
            alert.key,
            () => alert.firstSeen,
          ),
        ),
    ]..sort(_byUrgency);
  }

  static int _byUrgency(FleetAlert a, FleetAlert b) {
    final int rank = alertSeverityRank(b.severity)
        .compareTo(alertSeverityRank(a.severity));
    if (rank != 0) return rank;
    final int age = a.firstSeen.compareTo(b.firstSeen);
    if (age != 0) return age;
    final int name = a.serverName.compareTo(b.serverName);
    return name != 0 ? name : a.metricId.compareTo(b.metricId);
  }

  void _forgetEnded(Set<String> liveKeys, Set<String> reporting) {
    if (reporting.isEmpty) return;
    bool ended(String key) {
      final int slash = key.indexOf('/');
      return slash > 0 &&
          reporting.contains(key.substring(0, slash)) &&
          !liveKeys.contains(key);
    }

    if (!_acked.any(ended) && !_resolved.any(ended)) return;
    _readMarks();
    _resolved.removeWhere(ended);
    _acked.removeWhere(ended);
    _persistMarks();
  }

  Set<String> _loadStringSet(String key) {
    final String? raw = storage.read(key);
    if (raw == null) return <String>{};
    try {
      final List<Object?> list = jsonDecode(raw) as List<Object?>;
      return list.map((Object? e) => e as String).toSet();
    } on Object catch (e) {
      developer.log(
        'corrupt alert storage at $key, starting fresh: $e',
        name: 'AlertStore',
        level: 500,
      );
      return <String>{};
    }
  }

  AlertThresholds _loadThresholds() {
    final String? raw = storage.read(thresholdsKey);
    if (raw == null) return AlertThresholds.defaults;
    try {
      final Map<String, Object?> json = jsonDecode(raw) as Map<String, Object?>;
      return AlertThresholds.fromJson(json);
    } on Object catch (e) {
      developer.log(
        'corrupt thresholds storage, using defaults: $e',
        name: 'AlertStore',
        level: 500,
      );
      return AlertThresholds.defaults;
    }
  }

  void _persistMarks() {
    _persistSet(ackedKey, _acked);
    _persistSet(resolvedKey, _resolved);
  }

  void _persistSet(String key, Set<String> set) {
    if (set.isEmpty && storage.read(key) == null) return;
    storage.write(key, jsonEncode(set.toList()));
  }
}
