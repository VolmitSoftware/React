import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../frame/place_view.dart';
import '../localization/error_text.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/ages.dart';

/// "From 14:05:12", on what could not be read again. A press tries it.
class StaleTag extends StatelessWidget {
  const StaleTag(this.mark, {super.key});

  final StaleMark mark;

  @override
  Widget build(BuildContext context) {
    final String text = reactorText(SharedText.staleFrom, <String, Object?>{
      'time': clockText(mark.readAt, seconds: true),
    });
    return StyledBox(
      styles: const <BoxStyle>[BoxStyle(shrink: 0)],
      children: <Widget>[_button(context, text)],
    );
  }

  Widget _button(BuildContext context, String text) => Button.ghost(
    semanticLabel: '$text, ${reactorText(SharedText.frameTryAgain)}',
    tooltip: fullReactorError(mark.error),
    onPressed: mark.retry,
    child: StyledBox(
      tag: BoxTag.span,
      styles: <BoxStyle>[
        _row,
        BoxStyle(color: WorkColors.of(context).warning),
      ],
      children: <Widget>[
        Icon.catalogue(ArcaneIcon.clock, size: IconSize.sm),
        StyledBox.text(text),
      ],
    ),
  );

  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.inlineFlex,
    align: BoxAlign.center,
    columnGap: Length.px(5),
    whiteSpace: WhiteSpace.nowrap,
    tabularFigures: true,
  );
}
