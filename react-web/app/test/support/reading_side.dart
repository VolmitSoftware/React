import 'package:arcane_ui_test/arcane_ui_test.dart';

/// The side from which the page reads the box around [words].
BoxReading? readingOf(PageDriver page, String words) => page
    .widgets<StyledBox>()
    .firstWhere(
      (StyledBox box) => switch (box.children) {
        <Widget>[TextRun(:final String text)] => text == words,
        _ => false,
      },
    )
    .reading;
