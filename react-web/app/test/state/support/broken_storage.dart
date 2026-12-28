library;

import 'package:react_web/state/fleet_storage.dart';

/// A browser that has storage switched off.
final class BrokenStorage implements FleetStorage {
  const BrokenStorage();

  @override
  String? read(String key) => throw StateError('Storage unavailable');

  @override
  void write(String key, String value) =>
      throw StateError('Storage unavailable');

  @override
  void remove(String key) => throw StateError('Storage unavailable');
}
