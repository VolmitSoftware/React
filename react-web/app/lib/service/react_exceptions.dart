class ReactAuthException implements Exception {
  final String message;

  const ReactAuthException([this.message = 'Authentication failed (401)']);

  @override
  String toString() => 'ReactAuthException: $message';
}

/// A paired credential the server no longer accepts (401 or close code 4401).
/// Terminal for the entry: retrying cannot succeed.
class ReactRevoked extends ReactAuthException {
  const ReactRevoked([super.message = 'Access revoked']);

  @override
  String toString() => 'ReactRevoked: $message';
}

/// The address answered with a different server fingerprint than the pairing.
class ReactWrongServer extends ReactAuthException {
  const ReactWrongServer([
    super.message = 'This code or address belongs to another server',
  ]);

  @override
  String toString() => 'ReactWrongServer: $message';
}

/// The server cannot be reached, unless it is one of the two below.
class ReactUnavailable implements Exception {
  final String message;
  final int? status;

  const ReactUnavailable([this.message = 'Server unavailable', this.status]);

  @override
  String toString() => 'ReactUnavailable: $message';
}

/// It did not answer within the time that the page waits.
final class ReactNoAnswerInTime extends ReactUnavailable {
  const ReactNoAnswerInTime([
    super.message = 'Request timed out',
    super.status,
  ]);

  @override
  String toString() => 'ReactNoAnswerInTime: $message';
}

/// It answered, but with a failure of its own or with something that is no
/// answer. [message] is the server's only when there is a [status].
final class ReactServerFault extends ReactUnavailable {
  const ReactServerFault(super.message, [super.status]);

  @override
  String toString() => 'ReactServerFault: $message';
}

class ReactMutationOutcomeUnknown implements Exception {
  const ReactMutationOutcomeUnknown();
}

class ReactRelayResponseTooLarge implements Exception {
  const ReactRelayResponseTooLarge();
}

class ReactBadRequest implements Exception {
  final String message;

  const ReactBadRequest([this.message = 'Bad request (400)']);

  @override
  String toString() => 'ReactBadRequest: $message';
}

class ReactForbidden implements Exception {
  final String message;

  const ReactForbidden([this.message = 'Forbidden (403): missing scope']);

  @override
  String toString() => 'ReactForbidden: $message';
}

class ReactNotFound implements Exception {
  final String message;

  const ReactNotFound([this.message = 'Not found (404)']);

  @override
  String toString() => 'ReactNotFound: $message';
}

class ReactConflict implements Exception {
  final String message;

  const ReactConflict([
    this.message =
        'Counter conflict (409): missing or replayed X-React-Counter',
  ]);

  @override
  String toString() => 'ReactConflict: $message';
}

/// A 409 caused by a stale `X-React-Counter`; carries the server's last
/// accepted counter so the client can re-base.
class ReactCounterConflict extends ReactConflict {
  final int lastCounter;

  const ReactCounterConflict(this.lastCounter)
    : super('Counter conflict (409): stale X-React-Counter');

  @override
  String toString() => 'ReactCounterConflict: $lastCounter';
}

/// The id of a text belongs to another pack that is installed.
final class PackTaken implements Exception {
  const PackTaken(this.id);

  final String id;

  @override
  String toString() => 'PackTaken: $id';
}

class ReactRateLimited implements Exception {
  final String message;
  final Duration? retryAfter;

  const ReactRateLimited([this.message = 'Too many requests', this.retryAfter]);

  @override
  String toString() => 'ReactRateLimited: $message';
}

enum ReactErrorKind {
  revoked,
  wrongServer,
  authentication,
  forbidden,
  notFound,
  badRequest,
  counterConflict,
  conflict,
  rateLimited,
  unavailable,
  unexpected,
}

/// One mapping from any client error to the message a screen should show.
ReactErrorKind reactErrorKind(Object error) => switch (error) {
  ReactRevoked() => ReactErrorKind.revoked,
  ReactWrongServer() => ReactErrorKind.wrongServer,
  ReactAuthException() => ReactErrorKind.authentication,
  ReactForbidden() => ReactErrorKind.forbidden,
  ReactNotFound() => ReactErrorKind.notFound,
  ReactBadRequest() => ReactErrorKind.badRequest,
  ReactCounterConflict() => ReactErrorKind.counterConflict,
  ReactConflict() => ReactErrorKind.conflict,
  ReactRateLimited() => ReactErrorKind.rateLimited,
  ReactUnavailable() => ReactErrorKind.unavailable,
  _ => ReactErrorKind.unexpected,
};
