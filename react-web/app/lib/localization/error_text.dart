/// A request error as one line for the person using the page.
library;

import '../service/react_exceptions.dart';
import '../service/react_status.dart';
import 'reactor_text.dart';
import 'text/shared_text.dart';

String localizedReactorError(Object error) => switch (error) {
  ReactRateLimited(retryAfter: final Duration wait) => reactorText(
    SharedText.errorRateLimitedWait,
    <String, Object?>{'seconds': wait.inSeconds < 1 ? 1 : wait.inSeconds},
  ),
  PackTaken(id: final String id) => reactorText(
    SharedText.errorPackTaken,
    <String, Object?>{'id': id},
  ),
  _ => reactorText(switch (error) {
    ReactAuthException() => SharedText.errorAuthentication,
    ReactMutationOutcomeUnknown() => SharedText.errorMutationOutcomeUnknown,
    ReactRelayResponseTooLarge() => SharedText.errorRelayResponseTooLarge,
    ReactNoAnswerInTime() => SharedText.errorTimeout,
    ReactServerFault() => SharedText.errorFault,
    ReactUnavailable() => SharedText.errorUnavailable,
    ReactBadRequest() => SharedText.errorBadRequest,
    ReactForbidden() => SharedText.errorForbidden,
    ReactNotFound() => SharedText.errorNotFound,
    ReactConflict() => SharedText.errorConflict,
    ReactRateLimited() => SharedText.errorRateLimited,
    _ => SharedText.errorUnexpected,
  }),
};

/// What the server has said about [error] in its own words, for a line after
/// the sentence above. Null where it has only sent a code.
String? serverWords(Object error) {
  final String? message = switch (error) {
    ReactCounterConflict() => null,
    ReactBadRequest(:final String message) ||
    ReactConflict(:final String message) ||
    ReactNotFound(:final String message) ||
    ReactForbidden(:final String message) => message.trim(),
    ReactServerFault(:final String message, status: int()) => message.trim(),
    _ => null,
  };
  return message == null || !message.contains(' ') || _silent.contains(message)
      ? null
      : message;
}

/// Both in one text, for a place with a single line.
String fullReactorError(Object error) =>
    <String>[localizedReactorError(error), ?serverWords(error)].join(' ');

/// What stands in an error whose answer had no words.
final Set<String> _silent = <String>{
  reactErrorMessage(null),
  const ReactBadRequest().message,
  const ReactConflict().message,
  const ReactNotFound().message,
  const ReactForbidden().message,
};
