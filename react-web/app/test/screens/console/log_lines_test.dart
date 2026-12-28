import 'package:react_web/model/log_level.dart';
import 'package:react_web/screens/console/log_lines.dart';
import 'package:test/test.dart';

LogLines _lines(List<String> lines, {int first = 0}) =>
    LogLines()..follow(lines, first);

List<String> _texts(LogLines lines) => <String>[
  for (final LogEntry entry in lines.shown) entry.text,
];

void main() {
  const List<String> some = <String>[
    '[14:05:11 INFO]: Steve joined the game',
    "[14:05:12 WARN]: Can't keep up!",
    '[14:05:14 ERROR]: Could not pass event',
    '    at example.Plugin.onMove(Plugin.java:41)',
    '[14:05:15 INFO]: Saved the game',
  ];

  test('should give a stack trace the level of the line above it', () {
    final LogLines lines = _lines(some);
    expect(lines.shown[3].level, LogLevel.error);
    expect(lines.shown[4].level, LogLevel.info);
  });

  test('should show errors with their traces among warnings and errors', () {
    final LogLines lines = _lines(some)..show('', LogShown.problems);
    expect(_texts(lines), some.sublist(1, 4));
    lines.show('', LogShown.errors);
    expect(_texts(lines), some.sublist(2, 4));
    expect(lines.count, 5);
    expect(lines.narrowed, isTrue);
  });

  test('should search without regard to case and spaces around', () {
    final LogLines lines = _lines(some)..show(' STEVE ', LogShown.all);
    expect(_texts(lines), <String>[some.first]);
  });

  test('should keep the level of a trace whose error has left the view', () {
    final LogLines lines = _lines(some)..follow(some.sublist(3), 3);
    expect(lines.shown.first.level, LogLevel.error);
    expect(lines.shown.first.number, 3);
  });

  test('should count what came since a line, of what shows', () {
    final LogLines lines = _lines(some);
    expect(lines.since(3), 2);
    expect(lines.end, 5);
    lines.show('game', LogShown.all);
    expect(lines.since(3), 1);
  });

  test('should keep old blocks when lines come and go', () {
    final List<String> many = List<String>.generate(
      180,
      (int index) => '[INFO] line $index',
    );
    final LogLines lines = _lines(many.sublist(0, 170));
    final List<LogBlock> before = lines.blocks;
    expect(before.map((LogBlock block) => block.id), <int>[0, 1, 2, 3]);
    lines.follow(many.sublist(20), 20);
    final List<LogBlock> after = lines.blocks;
    expect(after[1], before[1]);
    expect(after[2], before[2]);
    expect(after[0] == before[0], isFalse);
    expect(after[3] == before[3], isFalse);
    expect(after[1].holds(75), isTrue);
    expect(after[1].holds(100), isFalse);
    expect(after[1].holds(null), isFalse);
  });

  group('Hits', () {
    test('should find every place without regard to case', () {
      expect(hitsIn('Iris and iris', 'IRIS'), <(int, int)>[(0, 4), (9, 13)]);
    });

    test('should find nothing for an empty search', () {
      expect(hitsIn('Iris', '  '), isEmpty);
    });

    test('should cut nothing wrong where lower case has another length', () {
      const String text = '\u0130stanbul iris';
      for (final (int start, int end) in hitsIn(text, 'iris')) {
        expect(text.substring(start, end), 'iris');
      }
    });
  });
}
