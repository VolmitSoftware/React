import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/reading_side.dart';

/// The side from which a box reads [text], data or words. A value without words
/// starts at its own side; one with words of a language from the right starts
/// where the page does, also when its unit comes first.
BoxReading? sideFor(BuildContext context, String text) =>
    WorkReading.isRightToLeft(context) && readsFromRight(text)
    ? null
    : BoxReading.ofText;

/// One line that ends in dots where it does not fit.
const BoxStyle oneLine = BoxStyle(
  display: BoxDisplay.block,
  minWidth: Length.zero,
  whiteSpace: WhiteSpace.nowrap,
  overflowX: BoxOverflow.hidden,
  ellipsis: true,
);
