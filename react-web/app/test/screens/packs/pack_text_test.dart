import 'package:arcane_ui/workbench.dart';
import 'package:react_web/screens/packs/pack_text.dart';
import 'package:react_web/screens/packs/pack_words.dart';
import 'package:test/test.dart';

String _inks(String line, [Object? before]) => tomlColoring(line, before).spans
    .map(
      (WorkSpan span) =>
          '${line.substring(span.start, span.end)}:'
          '${span.ink.name}',
    )
    .join(' ');

({int line, int? column})? _place(String text, String message) =>
    packProblemPlace(text, message);

void main() {
  test('should colour keys, tables, values and comments', () {
    expect(
      _inks('id = "towns" # own'),
      'id:key =:sign "towns":string # own:comment',
    );
    expect(_inks('[[metrics]]'), '[[:sign metrics:name ]]:sign');
    expect(_inks('foliaSafe = true'), 'foliaSafe:key =:sign true:word');
    expect(
      _inks('sampleEveryMs = 1000'),
      'sampleEveryMs:key =:sign 1000:number',
    );
    // A sign in a text is part of the text.
    expect(_inks('unit = "# = 3"'), 'unit:key =:sign "# = 3":string');
    // A quote that is missing runs to the end of its line only.
    expect(_inks('id = "towns'), 'id:key =:sign "towns:string');
    expect(tomlColoring('id = "towns', null).open, isNull);
  });

  test('should follow a list over several lines', () {
    final Object? open = tomlColoring('targetVersions = [', null).open;
    expect(open, isNotNull);
    expect(tomlColoring('  "1.0",', open).open, isNotNull);
    expect(_inks(']', open), ']:sign');
    expect(tomlColoring(']', open).open, isNull);
  });

  test('should go to the line that the server names', () {
    expect(_place(packTemplate, 'Bad value at line 4, column 9'), (
      line: 4,
      column: 9,
    ));
    expect(_place(packTemplate, 'Bad value (line 12)'), (
      line: 12,
      column: null,
    ));
  });

  test('should find the field that the server means', () {
    final List<String> lines = packTemplate.split('\n');
    int lineOf(String start) =>
        lines.indexWhere((String line) => line.startsWith(start)) + 1;
    expect(_place(packTemplate, 'Unknown key root.version')?.line, 3);
    expect(_place(packTemplate, 'targetPlugin must not be empty')?.line, 8);
    expect(
      _place(packTemplate, 'metrics[0].kind is not supported')?.line,
      lineOf('kind'),
    );
    expect(
      _place(packTemplate, 'metrics[0].source.pluginId is missing')?.line,
      lineOf('pluginId'),
    );
    // The closest thing around a field that is not there.
    expect(
      _place(packTemplate, 'metrics[0].source.path is missing')?.line,
      lineOf('[metrics.source]'),
    );
    expect(_place(packTemplate, 'metrics[3].kind is missing'), isNull);
    expect(_place(packTemplate, 'Missing schema, id or [[metrics]]'), isNull);
  });

  test('should tell the metrics of a pack apart', () {
    final String two =
        '$packTemplate\n${packTemplate.substring(packTemplate.indexOf('[[metrics]]'))}';
    final int second = _place(two, 'metrics[1].kind is not supported')!.line;
    expect(two.split('\n')[second - 1], 'kind = "gauge"');
    expect(second, greaterThan(_place(two, 'metrics[0].kind is bad')!.line));
  });

  test('should find the line that is no TOML', () {
    expect(packProblemPlace(packTemplate, 'Invalid toml'), isNull);
    expect(
      _place(packTemplate.replaceFirst('"1.0.0"', '"1.0.0'), 'Invalid toml'),
      (line: 3, column: null),
    );
  });

  test('should put states and reasons of the plugin into words', () {
    expect(packStateText('HEALTHY'), 'Working');
    expect(packStateText('TARGET_MISSING'), 'Plugin missing');
    expect(packStateText('WARMING_UP'), 'Warming up');
    expect(
      serverReason('sampler-id-conflict:towny'),
      'Sampler id conflict: towny',
    );
    expect(serverReason('The key is not known'), 'The key is not known');
  });
}
