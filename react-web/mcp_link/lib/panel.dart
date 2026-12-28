/// The mark in the footer of an editor, and its panel.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import 'mcp_link.dart';

/// The words of the panel. `{file}` in them is the name of the program.
final class McpWords {
  const McpWords({
    this.title = 'Agent access (MCP)',
    this.access = 'Access',
    this.off = 'Off',
    this.read = 'Read only',
    this.edit = 'Edit draft',
    this.reach =
        'While access is on, every program of your user account can use it.',
    this.status = 'Status',
    this.tryNow = 'Try now',
    this.connected = 'Connected',
    this.waiting = 'Waiting for {file}',
    this.resting = 'Not connected',
    this.asks = 'The browser asks for permission',
    this.refused = 'Blocked by the browser',
    this.refusedHelp = 'Allow access to apps on this device in the site settings of the browser.',
    this.stranger = 'Wrong key',
    this.strangerHelp = 'Download {file} again and restart your MCP client.',
    this.outdated = 'Other version',
    this.taken = 'Another page has the access',
    this.unsupported = 'Not possible in this browser',
    this.unsupportedHelp = 'Safari does not let this page reach programs on this computer. Use Chrome, Edge or Firefox.',
    this.program = 'Program',
    this.download = 'Download {file}',
    this.needs = 'Needs Node.js 20 or newer.',
    this.newKey = 'New key',
    this.newKeyTip = 'New key. Files from before stop working.',
    this.command = 'Command',
    this.powerShell = 'Command (PowerShell)',
    this.copy = 'Copy command',
    this.close = 'Close',
  });

  final String title;
  final String access;
  final String off;
  final String read;
  final String edit;
  final String reach;
  final String status;
  final String tryNow;
  final String connected;
  final String waiting;
  final String resting;
  final String asks;
  final String refused;
  final String refusedHelp;
  final String stranger;
  final String strangerHelp;
  final String outdated;
  final String taken;
  final String unsupported;
  final String unsupportedHelp;
  final String program;
  final String download;
  final String needs;
  final String newKey;
  final String newKeyTip;
  final String command;
  final String powerShell;
  final String copy;
  final String close;

  String _of(LinkState state) => switch (state) {
    LinkState.off => off,
    LinkState.waiting => waiting,
    LinkState.resting => resting,
    LinkState.asks => asks,
    LinkState.connected => connected,
    LinkState.refused => refused,
    LinkState.stranger => stranger,
    LinkState.outdated => outdated,
    LinkState.taken => taken,
    LinkState.unsupported => unsupported,
  };

  /// What a person can do about [state].
  String? _help(LinkState state) => switch (state) {
    LinkState.refused => refusedHelp,
    LinkState.stranger || LinkState.outdated => strangerHelp,
    LinkState.unsupported => unsupportedHelp,
    _ => null,
  };
}

WorkTone _toneOf(LinkState state) => switch (state) {
  LinkState.connected => WorkTone.success,
  LinkState.refused ||
  LinkState.stranger ||
  LinkState.outdated ||
  LinkState.unsupported => WorkTone.problem,
  LinkState.asks || LinkState.taken => WorkTone.warning,
  LinkState.waiting => WorkTone.accent,
  LinkState.off || LinkState.resting => WorkTone.neutral,
};

/// A button for the end of `WorkBar.footer`. It shows how things stand, and opens the panel.
class McpMark extends StatelessWidget {
  const McpMark({
    required this.link,
    required this.guide,
    required this.onDownload,
    required this.onCopy,
    this.words = const McpWords(),
    super.key,
  });

  final McpLink link;
  final McpWords words;

  /// The page of the documentation.
  final String guide;

  /// Saves the program as `link.surface.file`.
  final VoidCallback onDownload;

  /// Takes the command.
  final ValueChanged<String> onCopy;

  @override
  Widget build(BuildContext context) => _Heard(
    link: link,
    builder: (BuildContext context) {
      final LinkState state = link.state;
      final String name = state == LinkState.off
          ? words.title
          : '${words.title}, ${words._of(state).replaceAll('{file}', link.surface.file)}';
      return WorkPopover(
        label: words.title,
        position: FloatingPosition.topEnd,
        width: 340,
        closeLabel: words.close,
        trigger: Button.ghost(
          size: ButtonSize.sm,
          semanticLabel: name,
          tooltip: name,
          onPressed: () {},
          child: Icon.catalogue(
            ArcaneIcon.bot,
            size: IconSize.sm,
            tint: state == LinkState.off
                ? null
                : WorkColors.of(context).inkOf(_toneOf(state)),
          ),
        ),
        builder: (VoidCallback _) => McpPanel(
          link: link,
          words: words,
          guide: guide,
          onDownload: onDownload,
          onCopy: onCopy,
        ),
      );
    },
  );
}

/// Access, state, file and command. [McpMark] shows it.
class McpPanel extends StatelessWidget {
  const McpPanel({
    required this.link,
    required this.guide,
    required this.onDownload,
    required this.onCopy,
    this.words = const McpWords(),
    super.key,
  });

  final McpLink link;
  final McpWords words;
  final String guide;
  final VoidCallback onDownload;
  final ValueChanged<String> onCopy;

  static const BoxStyle _state = BoxStyle(wordBreaking: WordBreaking.anywhere);

  @override
  Widget build(BuildContext context) => _Heard(
    link: link,
    builder: (BuildContext context) {
      final WorkColors colors = WorkColors.of(context);
      final LinkState state = link.state;
      final String file = link.surface.file;
      String named(String words) => words.replaceAll('{file}', file);
      final String? help = words._help(state);
      final bool tries = switch (state) {
        LinkState.waiting || LinkState.resting || LinkState.stranger => true,
        _ => false,
      };
      return WorkProperties(
        children: <Widget>[
          WorkProperty(
            key: const ValueKey<String>('access'),
            label: words.access,
            tip: words.reach,
            tipHref: guide,
            wide: true,
            control: WorkChoice<Access>(
              value: link.access,
              options: <WorkOption<Access>>[
                WorkOption<Access>(Access.off, words.off),
                WorkOption<Access>(Access.read, words.read),
                WorkOption<Access>(Access.edit, words.edit),
              ],
              onChanged: link.choose,
            ),
          ),
          if (state != LinkState.off)
            WorkProperty(
              key: const ValueKey<String>('status'),
              label: words.status,
              problem: help == null ? null : named(help),
              tools: <Widget>[
                if (tries)
                  Button.outline(
                    label: words.tryNow,
                    size: ButtonSize.sm,
                    onPressed: link.tryNow,
                  ),
              ],
              control: StyledBox.text(
                named(words._of(state)),
                semantics: const BoxSemantics(role: BoxRole.status),
                styles: <BoxStyle>[
                  _state,
                  BoxStyle(color: colors.inkOf(_toneOf(state))),
                ],
              ),
            ),
          WorkProperty(
            key: const ValueKey<String>('program'),
            label: words.program,
            tip: words.needs,
            wide: true,
            tools: <Widget>[
              IconButton(
                icon: ArcaneIcon.rotateCcwKey(size: IconSize.sm),
                size: ButtonSize.iconSm,
                semanticLabel: words.newKey,
                tooltip: words.newKeyTip,
                onPressed: link.renewKey,
              ),
            ],
            control: Button.outline(
              label: named(words.download),
              size: ButtonSize.sm,
              onPressed: onDownload,
            ),
          ),
          WorkProperty(
            key: const ValueKey<String>('command'),
            label: link.host.windows ? words.powerShell : words.command,
            wide: true,
            tools: <Widget>[
              IconButton(
                icon: ArcaneIcon.copy(size: IconSize.sm),
                size: ButtonSize.iconSm,
                tooltip: words.copy,
                onPressed: () => onCopy(link.command),
              ),
            ],
            control: StyledBox.text(
              link.command,
              reading: BoxReading.ofText,
              styles: <BoxStyle>[
                _state,
                BoxStyle(
                  fonts: <String>[
                    colors.theme.typefaces.mono,
                    'ui-monospace',
                    'monospace',
                  ],
                ),
              ],
            ),
          ),
        ],
      );
    },
  );
}

class _Heard extends StatefulWidget {
  const _Heard({required this.link, required this.builder});

  final McpLink link;
  final Widget Function(BuildContext context) builder;

  @override
  State<_Heard> createState() => _HeardState();
}

class _HeardState extends State<_Heard> {
  void Function()? _stop;

  void _listen() {
    _stop?.call();
    _stop = widget.link.listen(() {
      if (mounted) setState(() {});
    });
  }

  @override
  void initState() => _listen();

  @override
  void didUpdateWidget(_Heard oldWidget) {
    if (oldWidget.link != widget.link) _listen();
  }

  @override
  void dispose() => _stop?.call();

  @override
  Widget build(BuildContext context) => widget.builder(context);
}
