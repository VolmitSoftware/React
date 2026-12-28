library;

import 'package:react_web/model/log_level.dart';
import 'package:test/test.dart';

void main() {
  group('log levels', () {
    test('reads the level from the line prefix', () {
      expect(logLevelOf('[12:00:01 WARN]: x'), LogLevel.warn);
      expect(logLevelOf('[12:00:01 WARNING]: x'), LogLevel.warn);
      expect(logLevelOf('[ERROR] x'), LogLevel.error);
      expect(logLevelOf('[12:00:01 SEVERE]: x'), LogLevel.error);
      expect(logLevelOf('[12:00:01 INFO]: an ERROR later'), LogLevel.info);
      expect(logLevelOf('[TRACE] x'), LogLevel.debug);
      expect(logLevelOf('plain text'), isNull);
    });
  });
}
