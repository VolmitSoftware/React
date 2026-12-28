import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';
import 'package:clock/clock.dart';

import '../console.dart';
import '../model/ages.dart';
import '../model/onset.dart';
import '../state/ages_clock.dart';
import '../state/notifier.dart';
import 'follow.dart';
import 'reading.dart';

/// How long ago something was. It counts on by itself, and has the full time
/// beside the pointer.
class AgeText extends StatelessWidget {
  AgeText(DateTime at, {super.key}) : onset = Onset(at, exact: true);

  /// Since when a problem is there.
  const AgeText.since(this.onset, {super.key});

  final Onset onset;

  static const BoxStyle _text = BoxStyle(
    whiteSpace: WhiteSpace.nowrap,
    tabularFigures: true,
  );

  @override
  Widget build(BuildContext context) {
    final AgesClock ages = ReactConsole.of(context).ages;
    final WorkColors c = WorkColors.of(context);
    return Follow<String>(
      of: <Watchable>[ages],
      pick: () => onset.text(clock.now()),
      builder: (BuildContext context, String text) => StyledBox.text(
        text,
        reading: sideFor(context, text),
        title: stampText(onset.at),
        styles: <BoxStyle>[
          _text,
          BoxStyle(color: c.muted),
        ],
      ),
    );
  }
}
