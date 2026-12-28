library;

import 'dart:math' as math;

import 'package:arcane_ui/workbench.dart' show WorkColors;
import 'package:react_web/plot/palette.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

/// Red, green and blue as light, each from 0 to 1.
typedef _Light = (double, double, double);

_Light _lightOf(Color color) {
  double linear(int part) {
    final double share = part / 255;
    return share <= .04045
        ? share / 12.92
        : math.pow((share + .055) / 1.055, 2.4).toDouble();
  }

  return (linear(color.red), linear(color.green), linear(color.blue));
}

double _contrast(Color one, Color other) {
  double luminance(Color color) {
    final _Light light = _lightOf(color);
    return .2126 * light.$1 + .7152 * light.$2 + .0722 * light.$3;
  }

  final double a = luminance(one) + .05;
  final double b = luminance(other) + .05;
  return a > b ? a / b : b / a;
}

/// What an eye without red, green or blue cones sees, after Machado, Oliveira
/// and Fernandes (2009).
const Map<String, List<_Light>> _eyes = <String, List<_Light>>{
  'every cone': <_Light>[(1, 0, 0), (0, 1, 0), (0, 0, 1)],
  'no red cones': <_Light>[
    (.152286, 1.052583, -.204868),
    (.114503, .786281, .099216),
    (-.003882, -.048116, 1.051998),
  ],
  'no green cones': <_Light>[
    (.367322, .860646, -.227968),
    (.280085, .672501, .047413),
    (-.011820, .042940, .968881),
  ],
  'no blue cones': <_Light>[
    (1.255528, -.076749, -.178779),
    (-.078411, .930809, .147602),
    (.004733, .691367, .303900),
  ],
};

/// How far apart two colours look, in hundredths of OKLab.
double _distance(Color one, Color other, List<_Light> eye) {
  double along(_Light row, _Light light) =>
      row.$1 * light.$1 + row.$2 * light.$2 + row.$3 * light.$3;
  _Light seen(Color color) {
    final _Light light = _lightOf(color);
    double part(int row) => along(eye[row], light).clamp(0.0, 1.0);
    final _Light rgb = (part(0), part(1), part(2));
    double root(_Light row) => math.pow(along(row, rgb), 1 / 3).toDouble();
    final _Light cones = (
      root((.4122214708, .5363325363, .0514459929)),
      root((.2119034982, .6806995451, .1073969566)),
      root((.0883024619, .2817188376, .6299787005)),
    );
    return (
      along((.2104542553, .7936177850, -.0040720468), cones),
      along((1.9779984951, -2.4285922050, .4505937099), cones),
      along((.0259040371, .7827717662, -.8086757660), cones),
    );
  }

  final _Light a = seen(one);
  final _Light b = seen(other);
  return 100 *
      math.sqrt(
        math.pow(a.$1 - b.$1, 2) +
            math.pow(a.$2 - b.$2, 2) +
            math.pow(a.$3 - b.$3, 2),
      );
}

void main() {
  for (final (String name, MapPalette palette) in <(String, MapPalette)>[
    ('light', MapPalette.light),
    ('dark', MapPalette.dark),
  ]) {
    test('$name ramp starts and ends on its first and last step', () {
      expect(palette.ramp, hasLength(5));
      expect(palette.colorAt(0), palette.ramp.first);
      expect(palette.colorAt(1), palette.ramp.last);
      expect(palette.colorAt(-3), palette.ramp.first);
      expect(palette.colorAt(7), palette.ramp.last);
      expect(palette.colorAt(0.25), palette.ramp[1]);
    });

    test('$name ramp mixes between two steps', () {
      final Color mixed = palette.colorAt(0.125);
      final Color from = palette.ramp[0];
      final Color to = palette.ramp[1];
      expect(mixed.red, ((from.red + to.red) / 2).round());
      expect(mixed.blue, ((from.blue + to.blue) / 2).round());
    });
  }

  for (final (bool dark, SeriesPalette palette) in <(bool, SeriesPalette)>[
    (false, SeriesPalette.light),
    (true, SeriesPalette.dark),
  ]) {
    group(dark ? 'series on dark' : 'series on light', () {
      late WorkColors colors;
      setUp(() {
        final ScreenTester tester = ScreenTester.open(
          address: '/pair',
          kept: <String, String>{'reactor.theme': dark ? 'dark' : 'light'},
        );
        tester.showPart(
          Builder(
            builder: (BuildContext context) {
              colors = WorkColors.of(context);
              expect(SeriesPalette.of(context), same(palette));
              return const SizedBox();
            },
          ),
        );
      });

      test('should stand out from every ground of the page', () {
        for (final Color color in <Color>[...palette.series, palette.other]) {
          for (final Color ground in <Color>[
            colors.editor,
            colors.panel,
            colors.inset,
          ]) {
            expect(_contrast(color, ground), greaterThanOrEqualTo(3));
          }
        }
      });

      test('should tell neighbours apart for every eye', () {
        final List<Color> series = palette.series;
        for (int index = 1; index < series.length; index++) {
          for (final MapEntry<String, List<_Light>> eye in _eyes.entries) {
            expect(
              _distance(series[index - 1], series[index], eye.value),
              greaterThanOrEqualTo(eye.key == 'every cone' ? 15 : 8),
              reason: '$index with ${eye.key}',
            );
          }
        }
      });
    });
  }
}
