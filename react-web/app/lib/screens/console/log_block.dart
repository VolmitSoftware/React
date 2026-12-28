import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../model/log_level.dart';
import 'log_lines.dart';

/// Some lines of the log, each in the ink of its level.
class LogBlockView extends StatelessWidget {
  const LogBlockView._(this.block, this.query, this.hit);

  final LogBlock block;
  final String query;

  /// The number of the line that the search stands on.
  final int? hit;

  /// The line that the search stands on.
  static const String hitId = 'log-hit';

  /// Built again only when one of its lines changes.
  static Widget kept(LogBlock block, {required String query, int? hit}) =>
      WorkMemo(
        key: ValueKey<int>(block.id),
        inputs: (block, query, hit),
        builder: () => LogBlockView._(block, query, hit),
      );

  static const BoxStyle _line = BoxStyle(
    padding: Insets.symmetric(horizontal: Length.px(10)),
    whiteSpace: WhiteSpace.preWrap,
    wordBreaking: WordBreaking.anywhere,
    textAlign: TextAlign.left,
  );
  static const BoxStyle _mark = BoxStyle(corners: BoxCorners.all(Length.px(2)));

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final BoxStyle ground = BoxStyle(background: c.selected, color: c.ink);
    final Map<LogLevel, BoxStyle> inks = <LogLevel, BoxStyle>{
      LogLevel.error: BoxStyle(color: c.problem),
      LogLevel.warn: BoxStyle(color: c.warning),
      LogLevel.debug: BoxStyle(color: c.muted),
    };
    return StyledBox(
      reading: BoxReading.leftToRight,
      styles: <BoxStyle>[
        BoxStyle(
          fonts: <String>[
            c.theme.typefaces.mono,
            'ui-monospace',
            'Menlo',
            'monospace',
          ],
        ),
      ],
      children: <Widget>[
        for (final LogEntry entry in block.entries)
          StyledBox(
            key: ValueKey<int>(entry.number),
            id: entry.number == hit ? hitId : null,
            styles: <BoxStyle>[
              _line,
              ?inks[entry.level],
              if (entry.number == hit) BoxStyle(background: c.hover),
            ],
            children: _parts(entry.text, ground),
          ),
      ],
    );
  }

  List<Widget> _parts(String text, BoxStyle ground) {
    final List<(int, int)> hits = hitsIn(text, query);
    // An empty line keeps its height.
    if (hits.isEmpty) return <Widget>[TextRun(text.isEmpty ? '\u200b' : text)];
    int at = 0;
    return <Widget>[
      for (final (int start, int end) in hits) ...<Widget>[
        if (start > at) TextRun(text.substring(at, start)),
        StyledBox.text(
          text.substring(start, at = end),
          tag: BoxTag.span,
          styles: <BoxStyle>[_mark, ground],
        ),
      ],
      if (at < text.length) TextRun(text.substring(at)),
    ];
  }
}
