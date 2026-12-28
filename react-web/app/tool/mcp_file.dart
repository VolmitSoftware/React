import 'package:react_web/mcp/surface.dart';

import '../../mcp_link/tool/build.dart';

/// Writes the program that a person downloads to connect an MCP client.
void main(List<String> arguments) =>
    buildProgram(reactSurface, arguments.single);
