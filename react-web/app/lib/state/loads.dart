import '../service/react_exceptions.dart';
import 'notifier.dart';

/// Something read from a server: whether it is there, how old it is, and what
/// went wrong the last time.
abstract interface class Loads implements Watchable {
  bool get hasValue;
  bool get loading;

  /// Why the last read failed. Null again after one that worked.
  Object? get error;

  /// When what is there was read.
  DateTime? get readAt;

  /// Another number each time there is something new to draw.
  int get stamp;

  /// Reads again, or joins the read that is under way.
  Future<void> now();
}

/// Whether asking again can end otherwise.
bool worthAnotherTry(Object error) => switch (reactErrorKind(error)) {
  ReactErrorKind.revoked ||
  ReactErrorKind.authentication ||
  ReactErrorKind.wrongServer ||
  ReactErrorKind.forbidden ||
  ReactErrorKind.notFound => false,
  _ => true,
};
