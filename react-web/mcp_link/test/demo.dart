import 'package:mcp_link/mcp_link.dart';

const McpSurface demo = McpSurface(
  id: 'demo',
  title: 'Demo Editor',
  version: '1.0.0',
  port: 28464,
  instructions: 'Start with demo_project.',
  tools: <McpTool>[
    McpTool('project', 'The open project and its revision.'),
    McpTool(
      'edit',
      'Renames the project. One undoable step.',
      arguments: <String, Arg>{
        'revision': TextArg(needed: true),
        'name': TextArg(needed: true),
        'dryRun': FlagArg(),
      },
      edits: true,
      tries: 'dryRun',
    ),
    McpTool('open', 'Shows a part of the project.', edits: true),
    McpTool('undo', 'Takes the last edit back.', edits: true),
  ],
  prompts: <McpPrompt>[
    McpPrompt(
      'rename',
      'Give the project a better name.',
      'Rename: {task}',
      'What the name should say.',
    ),
  ],
  resources: <McpResource>[
    McpResource('project', 'The open project.', 'project'),
  ],
  templates: <McpTemplate>[
    McpTemplate('file/{+path}', 'file', 'One file.', 'edit', 'name'),
  ],
);
