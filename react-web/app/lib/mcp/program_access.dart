import 'package:arcane_ui/arcane_ui.dart';
import 'package:mcp_link/panel.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../routes/guide_pages.dart';
import 'react_mcp.dart';
import 'surface.dart';

/// The mark in the footer, and the panel behind it.
class ProgramAccess extends StatelessWidget {
  const ProgramAccess({super.key});

  @override
  Widget build(BuildContext context) {
    final ReactMcp mcp = ReactConsole.of(context).mcp;
    return McpMark(
      link: mcp.link,
      guide: '${guidePages}21-mcp.md',
      onDownload: () => mcp.download().ignore(),
      onCopy: mcp.copy,
      words: _words(),
    );
  }

  static McpWords _words() {
    final Map<String, Object?> file = <String, Object?>{
      'file': reactSurface.file,
    };
    return McpWords(
      title: reactorText(SharedText.mcpTitle),
      access: reactorText(SharedText.mcpAccess),
      off: reactorText(SharedText.switchOff),
      read: reactorText(SharedText.mcpRead),
      edit: reactorText(SharedText.mcpEdit),
      reach: reactorText(SharedText.mcpReach),
      status: reactorText(SharedText.mcpStatus),
      tryNow: reactorText(SharedText.frameTryNow),
      connected: reactorText(SharedText.mcpConnected),
      waiting: reactorText(SharedText.mcpWaiting, file),
      resting: reactorText(SharedText.mcpResting),
      asks: reactorText(SharedText.mcpAsks),
      refused: reactorText(SharedText.mcpRefused),
      refusedHelp: reactorText(SharedText.mcpRefusedHelp),
      stranger: reactorText(SharedText.mcpStranger),
      strangerHelp: reactorText(SharedText.mcpStrangerHelp, file),
      outdated: reactorText(SharedText.mcpOutdated),
      taken: reactorText(SharedText.mcpTaken),
      unsupported: reactorText(SharedText.mcpUnsupported),
      unsupportedHelp: reactorText(SharedText.mcpUnsupportedHelp),
      program: reactorText(SharedText.mcpProgram),
      download: reactorText(SharedText.mcpDownload, file),
      needs: reactorText(SharedText.mcpNeeds),
      newKey: reactorText(SharedText.mcpNewKey),
      newKeyTip: reactorText(SharedText.mcpNewKeyTip),
      command: reactorText(SharedText.mcpCommand),
      powerShell: reactorText(SharedText.mcpPowerShell),
      copy: reactorText(SharedText.mcpCopy),
      close: reactorText(SharedText.frameClose),
    );
  }
}
