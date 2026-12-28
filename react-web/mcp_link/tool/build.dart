import 'dart:convert';
import 'dart:io';
import 'dart:isolate';

import 'package:mcp_link/mcp_link.dart';

/// The program of an editor in one file. The page fills in the key and its address.
String programOf(McpSurface surface) {
  final Uri package = Isolate.resolvePackageUriSync(
    Uri.parse('package:mcp_link/'),
  )!;
  String part(String name) =>
      File.fromUri(package.resolve('../program/$name.mjs')).readAsStringSync();
  final List<String> lines = <String>[
    ...part('core').split('\n'),
    ...part('main').split('\n'),
  ];
  final List<String> imports = <String>[
    for (final String line in lines)
      if (line.startsWith('import ') && !line.contains("from './")) line,
  ]..sort();
  final String code = lines
      .where((String line) => !line.startsWith('import '))
      .map(
        (String line) => line.startsWith('export ') ? line.substring(7) : line,
      )
      .join('\n');
  return '''
#!/usr/bin/env node
// Connects an MCP client on this computer to ${surface.title} in the browser. Needs Node.js 20.
// Keep this file to yourself: whoever has the key in it can use the access that you turn on.

${imports.join('\n')}

$emptyKey$emptyOrigin
/** @type {Surface} */
const SURFACE = ${const JsonEncoder.withIndent('  ').convert(surface)};

${code.trim().replaceAll(RegExp(r'\n{3,}'), '\n\n')}
''';
}

void buildProgram(McpSurface surface, String path) {
  File(path)
    ..parent.createSync(recursive: true)
    ..writeAsStringSync(programOf(surface));
}
