/// The lines of the console as they show: with their level, narrowed by a
/// search, and in blocks of which only the last one changes with a new line.
library;

import '../../model/log_level.dart';

/// Which levels show.
enum LogShown {
  all,
  problems,
  errors;

  bool takes(LogLevel level) => switch (this) {
    all => true,
    problems => level == LogLevel.warn || level == LogLevel.error,
    errors => level == LogLevel.error,
  };
}

final class LogEntry {
  LogEntry(this.number, this.text, this.level);

  /// Its place among all lines of this visit.
  final int number;
  final String text;
  final LogLevel level;

  late final String _folded = text.toLowerCase();
}

/// Lines beside each other that are drawn together.
final class LogBlock {
  const LogBlock(this.id, this.entries);

  final int id;
  final List<LogEntry> entries;

  bool holds(int? number) =>
      number != null &&
      number >= entries.first.number &&
      number <= entries.last.number;

  @override
  bool operator ==(Object other) {
    if (other is! LogBlock ||
        other.id != id ||
        other.entries.length != entries.length) {
      return false;
    }
    for (int index = 0; index < entries.length; index++) {
      if (!identical(other.entries[index], entries[index])) return false;
    }
    return true;
  }

  @override
  int get hashCode => Object.hash(id, entries.length);
}

final class LogLines {
  static const int blockSize = 50;

  List<String>? _source;
  List<LogEntry> _all = const <LogEntry>[];
  List<LogEntry> _shown = const <LogEntry>[];
  List<LogBlock>? _blocks;
  String _query = '';
  LogShown _levels = LogShown.all;

  int get count => _all.length;

  /// What passes the filter.
  List<LogEntry> get shown => _shown;

  bool get narrowed => _query.isNotEmpty || _levels != LogShown.all;

  /// The number of the line that comes next.
  int get end => _all.isEmpty ? 0 : _all.last.number + 1;

  /// How many of the lines that show came at [number] or later.
  int since(int number) {
    int count = 0;
    for (int index = _shown.length - 1; index >= 0; index--) {
      if (_shown[index].number < number) break;
      count++;
    }
    return count;
  }

  /// Takes over [lines], whose first one has the number [first]. A line that
  /// was there keeps its level, also when the error over its stack trace has
  /// left the view.
  void follow(List<String> lines, int first) {
    if (identical(lines, _source)) return;
    _source = lines;
    final List<LogEntry> before = _all;
    final int start = before.isEmpty ? 0 : before.first.number;
    LogLevel above = LogLevel.info;
    _all = List<LogEntry>.generate(lines.length, (int index) {
      final int number = first + index;
      final int old = number - start;
      if (old >= 0 &&
          old < before.length &&
          identical(before[old].text, lines[index])) {
        above = before[old].level;
        return before[old];
      }
      above = logLevelOf(lines[index]) ?? above;
      return LogEntry(number, lines[index], above);
    }, growable: false);
    _narrow();
  }

  void show(String query, LogShown levels) {
    _query = query.trim().toLowerCase();
    _levels = levels;
    _narrow();
  }

  void _narrow() {
    _blocks = null;
    _shown = narrowed
        ? <LogEntry>[
            for (final LogEntry entry in _all)
              if (_levels.takes(entry.level) && entry._folded.contains(_query))
                entry,
          ]
        : _all;
  }

  /// The lines that show, by their number, so that a block keeps its lines
  /// when old ones leave at the front.
  List<LogBlock> get blocks {
    if (_blocks case final List<LogBlock> known) return known;
    final List<LogBlock> blocks = <LogBlock>[];
    List<LogEntry> entries = <LogEntry>[];
    int? id;
    for (final LogEntry entry in _shown) {
      final int at = (entry.number / blockSize).floor();
      if (at != id) {
        if (id != null) blocks.add(LogBlock(id, entries));
        id = at;
        entries = <LogEntry>[];
      }
      entries.add(entry);
    }
    if (id != null) blocks.add(LogBlock(id, entries));
    return _blocks = blocks;
  }
}

/// Where [query] stands in [text], without regard to case.
List<(int, int)> hitsIn(String text, String query) {
  final String needle = query.trim().toLowerCase();
  if (needle.isEmpty) return const <(int, int)>[];
  final String folded = text.toLowerCase();
  // A few letters change their length in lower case, and the places would be
  // wrong then.
  if (folded.length != text.length) return const <(int, int)>[];
  final List<(int, int)> hits = <(int, int)>[];
  int at = folded.indexOf(needle);
  while (at >= 0) {
    hits.add((at, at + needle.length));
    at = folded.indexOf(needle, at + needle.length);
  }
  return hits;
}
