import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

/// A field, the arrow that takes its value back, and the mark that says what
/// it is for. Both have their place also while they are not there, so that no
/// field changes its width and all of them end at one line.
class FieldLine extends StatelessWidget {
  const FieldLine({
    required this.child,
    this.undo,
    this.onUndo,
    this.tip,
    this.tipId,
    this.width,
    this.hugs = false,
    super.key,
  });

  final Widget child;

  /// The name of the arrow. Null for a field that never has one.
  final String? undo;

  /// Null while there is nothing to take back.
  final VoidCallback? onUndo;

  /// Empty where only the other fields have one.
  final String? tip;

  /// For the field, which has the tip as its description.
  final String? tipId;

  /// The widest that the field gets. Null for one that fills the row.
  final double? width;

  /// Only as wide as its words, like a switch.
  final bool hugs;

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(4),
    minWidth: Length.zero,
  );
  static const BoxStyle _field = BoxStyle(
    grow: 1,
    basis: Length.zero,
    minWidth: Length.zero,
  );
  static const BoxStyle _place = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    justify: BoxAlign.center,
    width: Length.px(24),
    shrink: 0,
    on: <BoxOn>[BoxOn(BoxWhen.coarsePointer, BoxStyle(width: Length.px(44)))],
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_line],
    children: <Widget>[
      StyledBox(
        styles: <BoxStyle>[
          if (!hugs) _field,
          if (width case final double width)
            BoxStyle(maxWidth: Length.px(width)),
        ],
        children: <Widget>[child],
      ),
      if (undo case final String undo)
        StyledBox(
          styles: const <BoxStyle>[_place],
          children: <Widget>[
            if (onUndo != null)
              IconButton(
                icon: ArcaneIcon.rotateCcw(size: IconSize.sm),
                size: ButtonSize.iconSm,
                tooltip: undo,
                onPressed: onUndo,
              ),
          ],
        ),
      if (tip case final String tip)
        tip.isEmpty
            ? const StyledBox(styles: <BoxStyle>[RowTip._mark])
            : RowTip(tip, id: tipId),
    ],
  );
}

/// The mark that says what a row is for. It is no stop for the Tab key: the
/// control of the row has the words as its description, by the [id].
class RowTip extends StatelessWidget {
  const RowTip(this.text, {this.id, super.key});

  final String text;
  final String? id;

  static const BoxStyle _mark = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    justify: BoxAlign.center,
    width: Length.px(18),
    height: Length.px(18),
    shrink: 0,
    corners: BoxCorners.all(Length.px(4)),
    on: <BoxOn>[
      BoxOn(
        BoxWhen.coarsePointer,
        BoxStyle(
          width: Length.px(44),
          height: Length.px(44),
          margin: Insets.symmetric(vertical: Length.px(-13)),
        ),
      ),
    ],
  );

  @override
  Widget build(BuildContext context) => ArcaneTooltip(
    text: text,
    // Beside the mark there is no other field.
    position: WorkReading.isRightToLeft(context)
        ? FloatingPosition.left
        : FloatingPosition.right,
    child: StyledBox(
      id: id,
      tag: BoxTag.span,
      tabIndex: -1,
      semantics: BoxSemantics(role: BoxRole.note, label: text),
      styles: const <BoxStyle>[_mark],
      children: <Widget>[
        Icon.catalogue(
          ArcaneIcon.info,
          size: IconSize.xs,
          tint: WorkColors.of(context).muted,
        ),
      ],
    ),
  );
}
