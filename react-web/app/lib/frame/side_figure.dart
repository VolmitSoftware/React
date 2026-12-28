import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

/// The number or word at the end of a row of the side column, in one size and
/// at one edge for servers and places.
class SideFigure extends StatelessWidget {
  const SideFigure(
    this.text, {
    this.tone = WorkTone.neutral,
    this.spoken,
    this.quiet = false,
    super.key,
  });

  SideFigure.count(int value, {this.tone = WorkTone.neutral, this.spoken})
    : text = '$value',
      quiet = false;

  final String text;
  final WorkTone tone;

  /// What a screen reader says for it.
  final String? spoken;
  final bool quiet;

  static const BoxStyle _look = BoxStyle(
    shrink: 0,
    textAlign: TextAlign.end,
    fontSize: Length.rem(.75),
    tabularFigures: true,
    whiteSpace: WhiteSpace.nowrap,
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox.text(
      text,
      semantics: BoxSemantics(
        role: spoken == null ? null : BoxRole.img,
        label: spoken,
      ),
      styles: <BoxStyle>[
        _look,
        if (quiet)
          BoxStyle(color: c.muted)
        else if (tone != WorkTone.neutral)
          BoxStyle(color: c.inkOf(tone)),
      ],
    );
  }
}
