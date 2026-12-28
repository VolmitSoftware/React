library;

import 'package:react_web/localization/error_text.dart';
import 'package:react_web/localization/text/shared_text.dart';
import 'package:react_web/service/react_exceptions.dart';
import 'package:test/test.dart';

void main() {
  test('names the wait of a rate limit when the server gives one', () {
    expect(
      localizedReactorError(
        const ReactRateLimited('slow', Duration(seconds: 12)),
      ),
      'Too many requests. Try again in 12 s.',
    );
    expect(
      localizedReactorError(
        const ReactRateLimited('slow', Duration(milliseconds: 80)),
      ),
      'Too many requests. Try again in 1 s.',
    );
    expect(
      localizedReactorError(const ReactRateLimited('slow')),
      SharedText.errorRateLimited.english,
    );
  });

  test('says what kept the server from an answer', () {
    expect(
      fullReactorError(const ReactNoAnswerInTime()),
      'The server did not answer in time.',
    );
    expect(
      fullReactorError(const ReactServerFault('The plugin is reloading.', 500)),
      'The server answered with an error. The plugin is reloading.',
    );
    expect(
      fullReactorError(const ReactServerFault('Malformed response: no data')),
      'The server answered with an error.',
    );
    expect(
      fullReactorError(const ReactUnavailable('server offline', 503)),
      'The React server is unavailable.',
    );
  });

  test('an unknown error still gets a line', () {
    expect(
      localizedReactorError(StateError('x')),
      SharedText.errorUnexpected.english,
    );
    expect(
      localizedReactorError(const ReactUnavailable('down')),
      SharedText.errorUnavailable.english,
    );
  });
}
