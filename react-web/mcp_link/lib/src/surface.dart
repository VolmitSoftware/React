import 'dart:convert';

import 'package:crypto/crypto.dart';

import 'access.dart';
import 'arguments.dart';
import 'handshake.dart';

final class McpTool {
  const McpTool(
    this.name,
    this.about, {
    this.arguments = const <String, Arg>{},
    this.edits = false,
    this.tries,
  });

  /// Without the prefix of the editor.
  final String name;
  final String about;
  final Map<String, Arg> arguments;
  final bool edits;

  /// The flag that makes an edit only show what it would do. It is allowed in a read-only session.
  final String? tries;

  bool needsEdit(Json given) =>
      edits && (tries == null || given[tries] != true);
}

/// A request that the person picks in the client. `{task}` in [text] is what they typed.
final class McpPrompt {
  const McpPrompt(this.name, this.about, this.text, this.task);

  final String name;
  final String about;
  final String text;

  /// What the person is asked for.
  final String task;
}

final class McpResource {
  const McpResource(
    this.path,
    this.about,
    this.tool, {
    this.arguments = const <String, Object?>{},
  });

  final String path;
  final String about;
  final String tool;
  final Json arguments;
}

final class McpTemplate {
  const McpTemplate(this.path, this.name, this.about, this.tool, this.argument);

  /// Ends with the one part in braces, such as `file/{+path}`.
  final String path;
  final String name;
  final String about;
  final String tool;
  final String argument;
}

/// Everything a client sees of an editor. The page and the program are both built from it.
final class McpSurface {
  const McpSurface({
    required this.id,
    required this.title,
    required this.version,
    required this.port,
    required this.instructions,
    required this.tools,
    this.prompts = const <McpPrompt>[],
    this.resources = const <McpResource>[],
    this.templates = const <McpTemplate>[],
  });

  final String id;
  final String title;
  final String version;
  final int port;
  final String instructions;
  final List<McpTool> tools;
  final List<McpPrompt> prompts;
  final List<McpResource> resources;
  final List<McpTemplate> templates;

  String get file => '$id-mcp.mjs';

  McpTool? toolOf(String name) =>
      tools.where((McpTool tool) => '${id}_${tool.name}' == name).firstOrNull;

  /// Differs when a program and a page do not fit together: other tools, arguments or rights.
  /// Words do not count, so that a better description asks nobody for a new download.
  String get mark => base64Url
      .encode(
        sha256
            .convert(
              utf8.encode(
                jsonEncode(<Object?>[
                  linkVersion,
                  id,
                  for (final McpTool tool in tools)
                    <Object?>[
                      tool.name,
                      _bare(schemaOf(tool.arguments)),
                      tool.edits,
                      tool.tries,
                    ],
                ]),
              ),
            )
            .bytes,
      )
      .substring(0, 16);

  static Json _bare(Json schema) => <String, Object?>{
    for (final MapEntry<String, Object?>(:String key, :Object? value)
        in schema.entries)
      if (key == 'properties' && value is Json)
        key: <String, Object?>{
          for (final MapEntry<String, Object?>(
                key: String name,
                value: Object? inner,
              )
              in value.entries)
            name: _bare(inner! as Json),
        }
      else if (key == 'items')
        key: _bare(value! as Json)
      else if (key != 'description')
        key: value,
  };

  /// The data of the program.
  Json toJson() => <String, Object?>{
    'id': id,
    'title': title,
    'file': file,
    'version': version,
    'port': port,
    'mark': mark,
    'instructions': instructions,
    'tools': <Json>[
      for (final McpTool tool in tools)
        <String, Object?>{
          'name': '${id}_${tool.name}',
          'description': tool.about,
          'inputSchema': schemaOf(tool.arguments),
          'annotations': <String, Object?>{
            'readOnlyHint': !tool.edits,
            'destructiveHint': false,
            'openWorldHint': false,
          },
        },
    ],
    'resources': <Json>[
      for (final McpResource resource in resources)
        <String, Object?>{
          'uri': '$id://${resource.path}',
          'name': resource.path,
          'description': resource.about,
          'mimeType': 'application/json',
          'tool': '${id}_${resource.tool}',
          'arguments': resource.arguments,
        },
    ],
    'templates': <Json>[
      for (final McpTemplate template in templates)
        <String, Object?>{
          'uriTemplate': '$id://${template.path}',
          'name': template.name,
          'description': template.about,
          'mimeType': 'application/json',
          'tool': '${id}_${template.tool}',
          'argument': template.argument,
        },
    ],
    'prompts': <Json>[
      for (final McpPrompt prompt in prompts)
        <String, Object?>{
          'name': prompt.name,
          'description': prompt.about,
          'arguments': <Json>[
            <String, Object?>{
              'name': 'task',
              'description': prompt.task,
              'required': true,
            },
          ],
          'text': prompt.text,
        },
    ],
  };
}
