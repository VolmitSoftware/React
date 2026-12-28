/// What stands at the start of a header: the fact that the place is about.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import 'reading.dart';

abstract final class _Look {
  static const BoxStyle text = BoxStyle(
    weight: 600,
    fontSize: Length.rem(.9375),
    shrink: 1,
  );
  static const BoxStyle quiet = BoxStyle(shrink: 1);
  static const BoxStyle count = BoxStyle(
    shrink: 0,
    whiteSpace: WhiteSpace.nowrap,
    padding: Insets.symmetric(horizontal: Length.px(6)),
    minHeight: Length.px(24),
    columnGap: Length.px(5),
    corners: BoxCorners.all(Length.px(4)),
    cursor: BoxCursor.pointer,
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    on: <BoxOn>[
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );

  static final Expando<BoxStyle> _hover = Expando<BoxStyle>();
  static BoxStyle hoverOf(WorkColors c) => _hover[c] ??= BoxStyle(
    on: <BoxOn>[BoxOn(BoxWhen.hovered, BoxStyle(background: c.hover))],
  );
}

/// The fact itself, such as "Critical for 12 min". A [quiet] one stands
/// beside it.
class LeadText extends StatelessWidget {
  const LeadText(
    this.text, {
    this.tone = WorkTone.neutral,
    this.quiet = false,
    super.key,
  });

  final String text;
  final WorkTone tone;
  final bool quiet;

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox.text(
      text,
      reading: sideFor(context, text),
      title: text,
      styles: <BoxStyle>[
        oneLine,
        quiet ? _Look.quiet : _Look.text,
        if (tone != WorkTone.neutral)
          BoxStyle(color: c.inkOf(tone))
        else if (quiet)
          BoxStyle(color: c.muted),
      ],
    );
  }
}

/// The name of what is open and when it was made. On a phone the second
/// stands under the first.
class LeadPair extends StatelessWidget {
  const LeadPair(this.name, this.detail, {super.key});

  final String name;
  final String detail;

  static const BoxStyle _pair = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(10),
    shrink: 1,
    minWidth: Length.zero,
    on: <BoxOn>[
      BoxOn(
        BoxWhen.atMost(WorkSize.narrow),
        BoxStyle(direction: FlexDirection.column, align: BoxAlign.start),
      ),
    ],
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_pair],
    children: <Widget>[LeadText(name), LeadText(detail, quiet: true)],
  );
}

/// A count in the lead that narrows what is under it, such as "1 critical".
/// A second press takes that back. In little room it shows [short] beside an
/// [icon], and [text] is its name.
class LeadCount extends StatelessWidget {
  const LeadCount(
    this.text, {
    required this.pressed,
    required this.onPressed,
    this.tone = WorkTone.neutral,
    this.icon,
    this.short,
    super.key,
  });

  final String text;
  final bool pressed;
  final VoidCallback onPressed;
  final WorkTone tone;
  final IconData? icon;
  final String? short;

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      tag: BoxTag.button,
      onTap: onPressed,
      title: short == null ? null : text,
      semantics: BoxSemantics(
        pressed: pressed,
        label: short == null ? null : text,
      ),
      styles: <BoxStyle>[
        _Look.count,
        pressed ? BoxStyle(background: c.selected) : _Look.hoverOf(c),
        BoxStyle(color: tone == WorkTone.neutral ? c.ink : c.inkOf(tone)),
      ],
      children: <Widget>[
        ?icon?.call(size: IconSize.sm),
        TextRun(short ?? text),
      ],
    );
  }
}
