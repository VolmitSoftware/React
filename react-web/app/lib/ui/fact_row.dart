import 'package:arcane_ui/arcane_ui.dart';

import 'dock_parts.dart';
import 'reading.dart';

/// A name and what is known under it, in a [DockPart]. The name stands on the
/// first line of the value.
class FactRow extends StatelessWidget {
  const FactRow(this.name, String this.value, {this.hint, super.key})
    : child = null,
      tools = const <Widget>[],
      wide = false;

  const FactRow.of(
    this.name, {
    required Widget this.child,
    this.tools = const <Widget>[],
    this.wide = false,
    super.key,
  }) : value = null,
       hint = null;

  final String name;
  final String? value;

  /// The value in full, for the pointer.
  final String? hint;
  final Widget? child;

  /// What to do with the value, such as to copy it.
  final List<Widget> tools;

  /// Gives a long value the whole width under the name.
  final bool wide;

  static const BoxWhen _narrow = BoxWhen.boxAtMost(
    Length.px(260),
    container: DockPart.container,
  );
  static const BoxStyle _under = BoxStyle(columns: Track.one);
  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.grid,
    columns: <Track>[
      Track.share(2, min: Length.px(96)),
      Track.share(3),
    ],
    columnGap: Length.px(10),
    align: BoxAlign.start,
    leading: 1.5,
    minHeight: Length.px(28),
    padding: Insets.symmetric(vertical: Length.px(4), horizontal: Length.px(8)),
    on: <BoxOn>[BoxOn(_narrow, _under)],
  );
  static const BoxStyle _name = BoxStyle(
    minWidth: Length.zero,
    wordBreaking: WordBreaking.breakWord,
  );
  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(4),
    minWidth: Length.zero,
  );
  static const BoxStyle _value = BoxStyle(
    grow: 1,
    basis: Length.zero,
    minWidth: Length.zero,
    tabularFigures: true,
    wordBreaking: WordBreaking.anywhere,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    semantics: BoxSemantics(role: BoxRole.group, label: name),
    styles: <BoxStyle>[_row, if (wide) _under],
    children: <Widget>[
      StyledBox.text(name, styles: const <BoxStyle>[_name]),
      StyledBox(
        styles: const <BoxStyle>[_line],
        children: <Widget>[
          if (value case final String value)
            StyledBox.text(
              value,
              title: hint,
              reading: sideFor(context, value),
              styles: const <BoxStyle>[_value],
            )
          else
            StyledBox(
              styles: const <BoxStyle>[_value],
              children: <Widget>[?child],
            ),
          ...tools,
        ],
      ),
    ],
  );
}

/// A few values under each other, such as what a pairing allows.
class FactLines extends StatelessWidget {
  const FactLines(this.lines, {super.key});

  final List<String> lines;

  static const BoxStyle _list = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    margin: Insets.zero,
    padding: Insets.zero,
    marker: BoxMarker.none,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.ul,
    styles: const <BoxStyle>[_list],
    children: <Widget>[
      for (final String line in lines) StyledBox.text(line, tag: BoxTag.li),
    ],
  );
}
