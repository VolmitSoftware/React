import 'dart:convert';

import 'package:mcp_link/mcp_link.dart';
import 'package:test/test.dart';

import 'demo.dart';

void main() {
  McpSurface withTools(
    List<McpTool> tools, {
    String version = '1.0.0',
    String instructions = '',
  }) => McpSurface(
    id: 'demo',
    title: 'Demo Editor',
    version: version,
    port: 28464,
    instructions: instructions,
    tools: tools,
  );

  test('the program gets names with the prefix, schemas and rights', () {
    final Json data = jsonDecode(jsonEncode(demo.toJson())) as Json;
    expect(data['file'], 'demo-mcp.mjs');
    expect(data['mark'], demo.mark);
    final List<Json> tools = (data['tools']! as List<Object?>).cast<Json>();
    expect(
      <Object?>[for (final Json tool in tools) tool['name']],
      <String>['demo_project', 'demo_edit', 'demo_open', 'demo_undo'],
    );
    expect(tools[0]['inputSchema'], schemaOf(const <String, Arg>{}));
    expect(tools[0]['annotations'], <String, Object?>{
      'readOnlyHint': true,
      'destructiveHint': false,
      'openWorldHint': false,
    });
    expect((tools[1]['annotations']! as Json)['readOnlyHint'], isFalse);
    expect(data['resources'], <Object?>[
      <String, Object?>{
        'uri': 'demo://project',
        'name': 'project',
        'description': 'The open project.',
        'mimeType': 'application/json',
        'tool': 'demo_project',
        'arguments': <String, Object?>{},
      },
    ]);
    expect(data['templates'], <Object?>[
      <String, Object?>{
        'uriTemplate': 'demo://file/{+path}',
        'name': 'file',
        'description': 'One file.',
        'mimeType': 'application/json',
        'tool': 'demo_edit',
        'argument': 'name',
      },
    ]);
    expect(data['prompts'], <Object?>[
      <String, Object?>{
        'name': 'rename',
        'description': 'Give the project a better name.',
        'arguments': <Object?>[
          <String, Object?>{
            'name': 'task',
            'description': 'What the name should say.',
            'required': true,
          },
        ],
        'text': 'Rename: {task}',
      },
    ]);
  });

  test('a tool is found by its whole name only', () {
    expect(demo.toolOf('demo_edit')?.name, 'edit');
    expect(demo.toolOf('edit'), isNull);
    expect(demo.toolOf('demo_other'), isNull);
  });

  test('the mark changes with names, arguments and rights, not with words or versions', () {
    const McpTool tool = McpTool(
      'a',
      'One.',
      arguments: <String, Arg>{'x': TextArg(about: 'One.')},
    );
    final String mark = withTools(<McpTool>[tool]).mark;
    expect(
      withTools(
        const <McpTool>[
          McpTool(
            'a',
            'Two.',
            arguments: <String, Arg>{'x': TextArg(about: 'Two.')},
          ),
        ],
        version: '2.0.0',
        instructions: 'Two.',
      ).mark,
      mark,
    );
    for (final McpTool other in const <McpTool>[
      McpTool('b', 'One.', arguments: <String, Arg>{'x': TextArg()}),
      McpTool('a', 'One.', arguments: <String, Arg>{'y': TextArg()}),
      McpTool(
        'a',
        'One.',
        arguments: <String, Arg>{'x': TextArg(needed: true)},
      ),
      McpTool('a', 'One.', arguments: <String, Arg>{'x': WholeArg()}),
      McpTool(
        'a',
        'One.',
        arguments: <String, Arg>{'x': TextArg()},
        edits: true,
      ),
    ]) {
      expect(withTools(<McpTool>[other]).mark, isNot(mark));
    }
  });

  test('an argument called description still counts', () {
    final String one = withTools(const <McpTool>[
      McpTool('a', '', arguments: <String, Arg>{'description': TextArg()}),
    ]).mark;
    final String other = withTools(const <McpTool>[
      McpTool('a', '', arguments: <String, Arg>{'description': WholeArg()}),
    ]).mark;
    expect(one, isNot(other));
  });

  test('the key and the origin are filled into the file', () {
    const String template = "a();\nconst KEY = '';\nconst ORIGIN = '';\nb();\n";
    expect(
      fillProgram(template, key: 'k_-1', origin: 'https://demo.example'),
      'a();\nconst KEY = "k_-1";\nconst ORIGIN = "https://demo.example";\nb();\n',
    );
    expect(
      () => fillProgram('<!doctype html>', key: 'k', origin: 'o'),
      throwsStateError,
    );
  });
}
