import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

/// The box of a search among the controls of a header. On a phone it takes
/// what is left of its line.
const BoxStyle headerSearch = BoxStyle(
  grow: 1,
  width: Length.px(180),
  maxWidth: Length.px(280),
  minWidth: Length.px(120),
  on: <BoxOn>[
    BoxOn(BoxWhen.atMost(WorkSize.narrow), BoxStyle(maxWidth: Length.none)),
  ],
);
