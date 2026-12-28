import 'dart:convert';
import 'dart:io';

import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

import '../tool/build.dart';
import 'demo.dart';

void main() {
  late Directory folder;
  late String path;
  setUp(() {
    folder = Directory.systemTemp.createTempSync('mcp_link');
    path = '${folder.path}/${demo.file}';
    buildProgram(demo, path);
  });
  tearDown(() => folder.deleteSync(recursive: true));

  test('the file stands for itself and holds what the editor defines', () {
    final String text = File(path).readAsStringSync();
    expect(text, startsWith('#!/usr/bin/env node\n'));
    expect(RegExp(r"from '(?!node:)").hasMatch(text), isFalse);
    expect(RegExp('^export ', multiLine: true).hasMatch(text), isFalse);
    final int start =
        text.indexOf('const SURFACE = ') + 'const SURFACE = '.length;
    final String data = text.substring(start, text.indexOf('\n};', start) + 2);
    expect(jsonDecode(data), jsonDecode(jsonEncode(demo)));
    final String filled = fillProgram(text, key: newSecret(), origin: 'null');
    expect(filled.length, greaterThan(text.length));
  });

  // Without a key the program opens no port.
  test('Node runs it over standard input and output', () async {
    expect(Process.runSync('node', <String>['--check', path]).exitCode, 0);
    final Process program = await Process.start('node', <String>[path]);
    program.stdin
      ..writeln(
        '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-11-25"}}',
      )
      ..writeln('{"jsonrpc":"2.0","method":"notifications/initialized"}')
      ..write('{"jsonrpc":"2.0","id":2,')
      ..writeln('"method":"tools/list"}')
      ..writeln(
        '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"demo_project","arguments":{}}}',
      );
    final List<Json> answers = <Json>[];
    await for (final String line
        in program.stdout
            .transform(utf8.decoder)
            .transform(const LineSplitter())) {
      answers.add(jsonDecode(line) as Json);
      if (answers.length == 3) await program.stdin.close();
    }
    expect(await program.exitCode, 0);
    expect((answers[0]['result']! as Json)['serverInfo'], <String, Object?>{
      'name': 'demo-mcp',
      'title': 'Demo Editor',
      'version': '1.0.0',
    });
    expect(
      ((answers[1]['result']! as Json)['tools']! as List<Object?>),
      hasLength(4),
    );
    final Json refused = answers[2]['result']! as Json;
    expect(refused['isError'], isTrue);
    expect(jsonEncode(refused), contains('This file has no key.'));
  });
}
