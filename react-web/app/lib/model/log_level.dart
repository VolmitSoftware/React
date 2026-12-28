/// What kind of line a console line is, read from its text.
library;

enum LogLevel { info, warn, error, debug }

final RegExp _levelWord = RegExp(
  r'\b(SEVERE|ERROR|FATAL|WARNING|WARN|INFO|DEBUG|TRACE)\b',
);

/// The level in [line]'s prefix, or null for a line without one (a stack
/// trace or a wrapped message).
LogLevel? logLevelOf(String line) {
  if (!line.startsWith('[')) return null;
  final int end = line.indexOf(']');
  final String prefix = (end < 0 ? line : line.substring(0, end)).toUpperCase();
  final RegExpMatch? match = _levelWord.firstMatch(prefix);
  return switch (match?.group(1)) {
    'SEVERE' || 'ERROR' || 'FATAL' => LogLevel.error,
    'WARNING' || 'WARN' => LogLevel.warn,
    'DEBUG' || 'TRACE' => LogLevel.debug,
    'INFO' => LogLevel.info,
    _ => null,
  };
}
