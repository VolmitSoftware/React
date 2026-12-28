/// What a dock is made of: parts with a name, and rows under it.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../frame/go_to.dart';
import '../routes/addresses.dart';
import 'reading.dart';

/// A name with its rows, every second one on a stripe.
class DockPart extends StatelessWidget {
  const DockPart(
    String this.title, {
    required this.rows,
    this.headed = true,
    super.key,
  });

  /// Rows that belong to the title over them.
  const DockPart.plain({required this.rows, super.key})
    : title = null,
      headed = false;

  /// Its rows ask for the width of this.
  static const String container = 'dock-part';

  final String? title;

  /// Whether the name shows. Under a title that says the same it is only read
  /// out.
  final bool headed;
  final List<Widget> rows;

  static const BoxStyle _part = BoxStyle(
    container: container,
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    shrink: 0,
  );
  static const BoxStyle _rounded = BoxStyle(
    corners: BoxCorners.all(Length.px(4)),
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      tag: title == null ? BoxTag.div : BoxTag.section,
      semantics: BoxSemantics(label: title),
      styles: <BoxStyle>[
        _part,
        if (headed) const BoxStyle(padding: Insets.only(top: Length.px(10))),
      ],
      children: <Widget>[
        if (headed) WorkHeading(title!, tag: BoxTag.h3),
        for (final (int index, Widget row) in rows.indexed)
          StyledBox(
            key: row.key,
            styles: <BoxStyle>[
              _rounded,
              BoxStyle(background: c.row(0, odd: index.isOdd)),
            ],
            children: <Widget>[row],
          ),
      ],
    );
  }
}

/// A name with its value or a button at the end. A long value goes under the
/// name instead of being cut.
class DockRow extends StatelessWidget {
  const DockRow(
    this.name, {
    this.value,
    this.end = const <Widget>[],
    this.under,
    super.key,
  });

  final String name;
  final String? value;
  final List<Widget> end;

  /// More about [name], in a line of its own.
  final Widget? under;

  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    minHeight: Length.px(WorkSize.row),
    padding: Insets.symmetric(vertical: Length.px(3), horizontal: Length.px(8)),
  );
  static const BoxStyle _words = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    shrink: 1,
    basis: Length.px(110),
    minWidth: Length.zero,
    wordBreaking: WordBreaking.anywhere,
  );
  static const BoxStyle _value = BoxStyle(
    tabularFigures: true,
    minWidth: Length.zero,
    wordBreaking: WordBreaking.anywhere,
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_row],
    children: <Widget>[
      StyledBox(
        styles: const <BoxStyle>[_words],
        children: <Widget>[
          StyledBox.text(name, reading: sideFor(context, name)),
          ?under,
        ],
      ),
      if (value case final String value)
        StyledBox.text(
          value,
          reading: sideFor(context, value),
          styles: const <BoxStyle>[_value],
        ),
      ...end,
    ],
  );
}

/// Words over the whole width, such as the cause of a problem.
class DockText extends StatelessWidget {
  const DockText(this.text, {super.key});

  final String text;

  @override
  Widget build(BuildContext context) => StyledBox.text(
    text,
    tag: BoxTag.p,
    reading: sideFor(context, text),
    styles: const <BoxStyle>[
      BoxStyle(
        margin: Insets.zero,
        padding: Insets.symmetric(
          vertical: Length.px(5),
          horizontal: Length.px(8),
        ),
        wordBreaking: WordBreaking.anywhere,
      ),
    ],
  );
}

/// Leads to another place.
class DockLink extends StatelessWidget {
  const DockLink(this.text, {required this.href, super.key});

  final String text;

  /// The address of the place, as `RouteState.href` writes it.
  final String href;

  void _open(ReactConsole console) {
    final Uri address = Uri.parse(href);
    openPlace(
      console,
      placeAt(address.hasFragment ? Uri.parse(address.fragment) : address),
    );
  }

  static const BoxStyle _link = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    alignSelf: BoxAlign.start,
    minHeight: Length.px(WorkSize.row),
    padding: Insets.symmetric(horizontal: Length.px(8)),
    corners: BoxCorners.all(Length.px(4)),
    decoration: TextDecoration.none,
    on: <BoxOn>[
      BoxOn(BoxWhen.hovered, BoxStyle(decoration: TextDecoration.underline)),
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    tag: BoxTag.a,
    href: href,
    onTap: () => _open(ReactConsole.of(context)),
    styles: <BoxStyle>[
      _link,
      BoxStyle(color: WorkColors.of(context).link),
    ],
    children: <Widget>[TextRun(text)],
  );
}

/// Muted words under the name of a row.
Widget dockNote(BuildContext context, String text, {WorkTone? tone}) {
  final WorkColors c = WorkColors.of(context);
  return StyledBox.text(
    text,
    styles: <BoxStyle>[
      const BoxStyle(fontSize: Length.rem(.75)),
      BoxStyle(color: tone == null ? c.muted : c.inkOf(tone)),
    ],
  );
}

/// The first line of the dock, over the parts.
const BoxStyle dockFacts = BoxStyle(
  display: BoxDisplay.flex,
  wrap: true,
  align: BoxAlign.center,
  columnGap: Length.px(12),
  rowGap: Length.px(2),
  minHeight: Length.px(WorkSize.row),
  padding: Insets.symmetric(horizontal: Length.px(8)),
);
