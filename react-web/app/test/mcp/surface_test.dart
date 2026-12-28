import 'dart:convert';
import 'dart:io';

import 'package:mcp_link/mcp_link.dart';
import 'package:react_web/mcp/surface.dart';
import 'package:test/test.dart';

import '../../../mcp_link/tool/build.dart';

void main() {
  test('the version is the one of the package', () {
    final String version = RegExp(
      r'^version: (\S+)$',
      multiLine: true,
    ).firstMatch(File('pubspec.yaml').readAsStringSync())![1]!;
    expect(reactSurface.version, version);
  });

  test('the program holds exactly these tools', () {
    final String program = programOf(reactSurface);
    const String start = 'const SURFACE = ';
    final int from = program.indexOf(start) + start.length;
    final Object? held = jsonDecode(
      program.substring(from, program.indexOf('\n};', from) + 2),
    );
    expect(held, jsonDecode(jsonEncode(reactSurface)));
  });

  test('only the tools that change something need the editing', () {
    expect(<String>[
      for (final McpTool tool in reactSurface.tools)
        if (tool.edits) tool.name,
    ], unorderedEquals(<String>['open', 'edit', 'undo', 'redo']));
  });
}
