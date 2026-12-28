import 'package:react_web/ui/ui.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

void main() {
  test('should fade only on the side where there is more', () {
    final ScreenTester tester = ScreenTester.open()
      ..showPart(
        const FadingLine(
          id: 'line',
          child: StyledBox(
            id: 'line',
            styles: <BoxStyle>[BoxStyle(overflowX: BoxOverflow.auto)],
          ),
        ),
      );
    List<bool> faded() {
      final List<BoxFill> masks = <BoxFill>[
        for (final StyledBox box in tester.page.widgets<StyledBox>())
          for (final BoxStyle style in box.styles) ...?style.mask,
      ];
      if (masks.isEmpty) return <bool>[false, false];
      final List<ColorStop> stops = (masks.single as LinearFill).stops;
      return <bool>[stops.first.color.alpha == 0, stops.last.color.alpha == 0];
    }

    void place(double content) {
      tester.page.place(
        'line',
        const BoxArea(0, 0, 300, 44),
        contentWidth: content,
      );
      tester.wait();
    }

    place(300);
    expect(faded(), <bool>[false, false]);
    place(500);
    expect(faded(), <bool>[false, true]);
    tester.page.window.scrollOf('line')!.moveTo(x: 90);
    tester.wait();
    expect(faded(), <bool>[true, true]);
    tester.page.window.scrollOf('line')!.moveTo(x: 200);
    tester.wait();
    expect(faded(), <bool>[true, false]);
  });
}
