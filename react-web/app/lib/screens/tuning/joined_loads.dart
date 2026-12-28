import '../../state/loads.dart';

/// Several things that one list shows, read as one: it is there once each of
/// them has answered and at least one of them with something.
final class JoinedLoads implements Loads {
  const JoinedLoads(this.parts);

  final List<Loads> parts;

  @override
  void addListener(void Function() listener) {
    for (final Loads part in parts) {
      part.addListener(listener);
    }
  }

  @override
  void removeListener(void Function() listener) {
    for (final Loads part in parts) {
      part.removeListener(listener);
    }
  }

  @override
  bool get hasValue =>
      parts.any((Loads part) => part.hasValue) &&
      parts.every((Loads part) => part.hasValue || part.error != null);

  @override
  bool get loading => parts.any((Loads part) => part.loading);

  @override
  Object? get error {
    for (final Loads part in parts) {
      if (part.error case final Object error) return error;
    }
    return null;
  }

  /// The older of the times.
  @override
  DateTime? get readAt {
    DateTime? oldest;
    for (final Loads part in parts) {
      final DateTime? at = part.readAt;
      if (at != null && (oldest == null || at.isBefore(oldest))) oldest = at;
    }
    return oldest;
  }

  @override
  int get stamp => parts.fold(0, (int sum, Loads part) => sum + part.stamp);

  @override
  Future<void> now() =>
      Future.wait(<Future<void>>[for (final Loads part in parts) part.now()]);
}
