/// Colours that stand for a value. Every other colour comes from the theme.
library;

import 'package:arcane_ui/arcane_ui.dart' show BuildContext, Color;
import 'package:arcane_ui/workbench.dart' show WorkColors;

/// The colours of a map, also of its picture.
final class MapPalette {
  const MapPalette({
    required this.ground,
    required this.text,
    required this.empty,
    required this.ramp,
  });

  final Color ground;
  final Color text;

  /// A cell without samples.
  final Color empty;

  /// Five steps from nothing to the highest score.
  final List<Color> ramp;

  static const MapPalette light = MapPalette(
    ground: Color(0xfffafbfc),
    text: Color(0xff1d1f24),
    empty: Color(0xfff0f2f5),
    ramp: <Color>[
      Color(0xffe3e7ec),
      Color(0xffeec2ba),
      Color(0xffe4928a),
      Color(0xffd05750),
      Color(0xffa11d1f),
    ],
  );

  static const MapPalette dark = MapPalette(
    ground: Color(0xff202125),
    text: Color(0xffe2e5eb),
    empty: Color(0xff26282c),
    ramp: <Color>[
      Color(0xff303338),
      Color(0xff5c3b3c),
      Color(0xff8e403d),
      Color(0xffc34c43),
      Color(0xfff56c5f),
    ],
  );

  /// The colour of [level], 0 for the lowest and 1 for the highest score.
  Color colorAt(double level) {
    final double place = level.clamp(0.0, 1.0) * (ramp.length - 1);
    final int step = place.floor().clamp(0, ramp.length - 2);
    final Color from = ramp[step];
    final Color to = ramp[step + 1];
    int mix(int start, int end) =>
        (start + (end - start) * (place - step)).round();
    return Color.fromARGB(
      255,
      mix(from.red, to.red),
      mix(from.green, to.green),
      mix(from.blue, to.blue),
    );
  }
}

/// The colours of the lines and parts of a chart. Each has three to one
/// against every ground of the page, and neighbours stay apart for the three
/// common kinds of colour blindness.
final class SeriesPalette {
  const SeriesPalette({required this.series, required this.other});

  factory SeriesPalette.of(BuildContext context) =>
      WorkColors.of(context).dark ? dark : light;

  final List<Color> series;

  /// "Other": everything that has no colour of its own.
  final Color other;

  static const SeriesPalette light = SeriesPalette(
    series: <Color>[
      Color(0xff257de0),
      Color(0xffd9601c),
      Color(0xff00957a),
      Color(0xffb07800),
      Color(0xffd24f86),
      Color(0xff6a4ce2),
    ],
    other: Color(0xff76818f),
  );

  static const SeriesPalette dark = SeriesPalette(
    series: <Color>[
      Color(0xff338ced),
      Color(0xffe76624),
      Color(0xff00a888),
      Color(0xffd28e05),
      Color(0xffe24d8b),
      Color(0xff9887ef),
    ],
    other: Color(0xff868f9c),
  );

  /// The colour of the part [index]. Past the last one it is "Other".
  Color at(int index) =>
      index >= 0 && index < series.length ? series[index] : other;
}
