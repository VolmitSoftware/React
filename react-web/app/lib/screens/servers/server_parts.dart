/// Small pieces that pairing, the lists and the details of servers share.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../state/standing.dart';
import '../../ui/ui.dart';

/// Text for a machine. It breaks anywhere and always reads from the left.
class CommandText extends StatelessWidget {
  const CommandText(this.text, {super.key});

  final String text;

  static const BoxStyle _style = BoxStyle(
    display: BoxDisplay.block,
    fontSize: Length.rem(.75),
    leading: 1.4,
    wordBreaking: WordBreaking.anywhere,
    minWidth: Length.zero,
  );

  @override
  Widget build(BuildContext context) => StyledBox.text(
    text,
    reading: BoxReading.leftToRight,
    tag: BoxTag.span,
    styles: <BoxStyle>[
      _style,
      BoxStyle(
        fonts: <String>[
          WorkColors.of(context).theme.typefaces.mono,
          'ui-monospace',
          'Menlo',
          'monospace',
        ],
      ),
    ],
  );
}

/// A server by its mark and its name.
class ServerName extends StatelessWidget {
  const ServerName(this.standing, this.name, {super.key});

  final Standing standing;
  final String name;

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.span,
    styles: const <BoxStyle>[markedLine],
    children: <Widget>[
      StandingMark(standing),
      StyledBox.text(name, styles: const <BoxStyle>[oneLine]),
    ],
  );
}

/// How a server stands, in the ink of its tone.
class ProblemText extends StatelessWidget {
  const ProblemText(this.text, this.standing, {super.key});

  final String text;
  final Standing standing;

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox.text(
      text,
      styles: <BoxStyle>[
        oneLine,
        BoxStyle(
          color: switch (standing.tone) {
            WorkTone.problem || WorkTone.warning => c.inkOf(standing.tone),
            _ => c.muted,
          },
        ),
      ],
    );
  }
}

/// A number of players. Without a head over it, it says what it counts.
class PlayerCount extends StatelessWidget {
  const PlayerCount(this.count, {super.key});

  final int count;

  @override
  Widget build(BuildContext context) => StyledBox.text(
    FoldedRows.of(context)
        ? reactorText(SharedText.countPlayersShort, <String, Object?>{
            'count': count,
          })
        : '$count',
  );
}
