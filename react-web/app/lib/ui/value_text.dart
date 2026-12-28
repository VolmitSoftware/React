import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/reading.dart';
import 'reading.dart';

/// A value with its unit, "--" without one. The digits have one width, so
/// nothing moves sideways when they change.
class ValueText extends StatelessWidget {
  const ValueText(
    this.reading, {
    this.tone = WorkTone.neutral,
    this.strong = false,
    this.note,
    super.key,
  });

  final Reading reading;
  final WorkTone tone;
  final bool strong;

  /// Why there is no value, or what the value is of, beside the pointer.
  final String? note;

  static const BoxStyle _value = BoxStyle(
    display: BoxDisplay.inlineBlock,
    whiteSpace: WhiteSpace.nowrap,
    tabularFigures: true,
  );
  static const BoxStyle _strong = BoxStyle(weight: 600);

  static bool _missing(Reading reading) => reading.value == Reading.none.value;

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final bool missing = _missing(reading);
    return StyledBox.text(
      reading.text,
      reading: sideFor(context, reading.text),
      title: note,
      semantics: BoxSemantics(
        role: missing ? BoxRole.img : null,
        label: missing ? note ?? reactorText(SharedText.valueNone) : null,
      ),
      styles: <BoxStyle>[
        _value,
        if (strong) _strong,
        if (missing)
          BoxStyle(color: c.muted)
        else if (tone != WorkTone.neutral)
          BoxStyle(color: c.inkOf(tone)),
      ],
    );
  }
}
