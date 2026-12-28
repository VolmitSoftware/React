/// The text of an API pack: what a new one starts with, its colours, and
/// where the server has found something wrong.
library;

import 'package:arcane_ui/workbench.dart' show WorkInk, WorkSpan;

/// A pack that shows every field once.
const String packTemplate = '''
schema = "react.plugin-api/v1"
id = "community.example"
version = "1.0.0"
name = "Community Example"
authors = ["Your Name"]
enabled = true
trusted = false
targetPlugin = "ExamplePlugin"
targetVersions = ["*"]

[[metrics]]
id = "example-value"
displayName = "Example Value"
kind = "gauge"
unit = " value"
icon = "CLOCK"
sampleEveryMs = 1000
staleAfterMs = 15000

[metrics.source]
type = "integration"
pluginId = "example"
key = "example.metric"
foliaSafe = true
''';

final RegExp _part = RegExp(
  r'''(#.*)'''
  r'''|("(?:[^"\\]|\\.)*"?|'[^']*'?)'''
  r'''|(\b(?:true|false)\b)'''
  r'''|([+-]?\b\d[\d_.:TZeE+-]*)'''
  r'''|([\[\]{},=])''',
);
final RegExp _key = RegExp(r'^\s*([\w-]+(?:\s*\.\s*[\w-]+)*)\s*=');
final RegExp _table = RegExp(r'^\s*(\[\[?)([^\[\]#]*)(\]\]?)?');

/// The parts of one line of TOML. A text over several lines, which no pack
/// needs, keeps the ink of the page.
({List<WorkSpan> spans, Object? open}) tomlColoring(
  String line,
  Object? before,
) {
  final List<WorkSpan> spans = <WorkSpan>[];
  int from = 0;
  final RegExpMatch? table = _table.firstMatch(line);
  final RegExpMatch? key = _key.firstMatch(line);
  // An array goes on over lines that start with a bracket as well.
  if (table != null && before == null) {
    final int open = line.indexOf('[');
    final int name = open + table[1]!.length;
    final int end = name + table[2]!.length;
    spans
      ..add(WorkSpan(open, name, WorkInk.sign))
      ..add(WorkSpan(name, end, WorkInk.name));
    if (table[3] case final String close) {
      spans.add(WorkSpan(end, end + close.length, WorkInk.sign));
    }
    from = table.end;
  } else if (key != null) {
    final int start = line.length - line.trimLeft().length;
    spans.add(WorkSpan(start, start + key[1]!.length, WorkInk.key));
    from = key.end - 1;
  }
  int depth = before is int ? before : 0;
  for (final RegExpMatch part in _part.allMatches(line, from)) {
    final WorkInk ink = part[1] != null
        ? WorkInk.comment
        : part[2] != null
        ? WorkInk.string
        : part[3] != null
        ? WorkInk.word
        : part[4] != null
        ? WorkInk.number
        : WorkInk.sign;
    if (part[5] == '[') depth++;
    if (part[5] == ']' && depth > 0) depth--;
    spans.add(WorkSpan(part.start, part.end, ink));
  }
  return (spans: spans, open: depth == 0 ? null : depth);
}

final RegExp _place = RegExp(
  r'line:?\s*(\d+)(?:,?\s*col(?:umn)?:?\s*(\d+))?',
  caseSensitive: false,
);
final RegExp _metric = RegExp(r'metrics\[(\d+)\]((?:\.\w+)*)');
final RegExp _root = RegExp(r'\broot\.(\w+)');
final RegExp _first = RegExp(r'^(\w+)\s');
final RegExp _metricHead = RegExp(r'^\s*\[\[\s*metrics\s*\]\]');
final RegExp _anyHead = RegExp(r'^\s*\[\[?\s*([\w.-]+)');

/// Where in [text] the server means with [message]. It names a line, a metric
/// by its number or a field, and for a text that is no TOML at all nothing.
/// Null when no line fits.
({int line, int? column})? packProblemPlace(String text, String message) {
  if (_place.firstMatch(message) case final RegExpMatch found) {
    return (
      line: int.parse(found[1]!),
      column: found[2] == null ? null : int.parse(found[2]!),
    );
  }
  final List<String> lines = text.split('\n');
  if (_metric.firstMatch(message) case final RegExpMatch found) {
    final int? at = _metricLine(
      lines,
      int.parse(found[1]!),
      found[2]!.split('.').where((String key) => key.isNotEmpty).toList(),
    );
    return at == null ? null : (line: at + 1, column: null);
  }
  if (message.toLowerCase().contains('toml')) {
    final int at = lines.indexWhere((String line) => !_reads(line));
    return at < 0 ? null : (line: at + 1, column: null);
  }
  if (_root.firstMatch(message) ?? _first.firstMatch(message)
      case final RegExpMatch found) {
    final int end = lines.indexWhere(_anyHead.hasMatch);
    final int at = _keyLine(lines, found[1]!, 0, end);
    return at < 0 ? null : (line: at + 1, column: null);
  }
  return null;
}

/// The line of the field [path] in the metric with the number [index], or of
/// the closest thing around it.
int? _metricLine(List<String> lines, int index, List<String> path) {
  int from = -1;
  for (int seen = 0; seen <= index; seen++) {
    from = lines.indexWhere(_metricHead.hasMatch, from + 1);
    if (from < 0) return null;
  }
  final int next = lines.indexWhere(_metricHead.hasMatch, from + 1);
  final int end = next < 0 ? lines.length : next;
  int best = from;
  int start = from + 1;
  for (final (int depth, String key) in path.indexed) {
    final String table = <String>['metrics', ...path.take(depth + 1)].join('.');
    int at = -1;
    for (int line = start; line < end && at < 0; line++) {
      if (_anyHead.firstMatch(lines[line])?[1] == table) at = line;
    }
    if (at < 0) at = _keyLine(lines, key, start, end);
    if (at < 0) break;
    best = at;
    start = at + 1;
  }
  return best;
}

int _keyLine(List<String> lines, String key, int from, int end) {
  final RegExp starts = RegExp('^\\s*["\']?${RegExp.escape(key)}["\']?\\s*=');
  final int stop = end < 0 ? lines.length : end;
  for (int line = from; line < stop; line++) {
    if (starts.hasMatch(lines[line])) return line;
  }
  return -1;
}

final RegExp _fine = RegExp(
  r'''^\s*(?:#.*'''
  r'''|\[\[?\s*[\w."'-]+\s*\]\]?\s*(?:#.*)?'''
  r'''|[\w."'-]+\s*=\s*(?:"(?:[^"\\]|\\.)*"|'[^']*'|true|false|[+-]?[\d][\w.:+-]*|[+-]?(?:inf|nan)|\[.*|\{.*\}|""".*|\'\'\'.*)\s*(?:#.*)?'''
  r'''|[\]"'\d+-].*'''
  r''')?$''',
);

/// Whether [line] can be a line of TOML. It only finds the common slips, such
/// as a quote that is missing.
bool _reads(String line) => _fine.hasMatch(line);
