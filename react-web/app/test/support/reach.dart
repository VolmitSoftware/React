import 'package:arcane_ui_test/arcane_ui_test.dart';
import 'package:test/test.dart';

/// Goes to [target] with the Tab key. It is the way to a control that is off
/// and says why: nothing happens there, so the driver gives it no focus itself.
/// The key leads to what stands in a row from this [row] only.
void tabTo(PageDriver page, PageFind target, {PageFind? row}) {
  target.mustExist();
  row?.focus();
  for (int stop = 0; stop < 500; stop++) {
    if (target.isFocused) return;
    page.press('Tab');
  }
  fail('Tab never reaches ${target.name}');
}

/// [control] is off, the keyboard reaches it, and there it says [reason].
void mustBeOff(
  PageDriver page,
  PageFind control,
  String reason, {
  PageFind? row,
}) {
  expect(control.isDisabled, isTrue, reason: control.name);
  tabTo(page, control, row: row);
  page.pump(const Duration(seconds: 1));
  expect('${control.name}, ${control.description}', contains(reason));
}
