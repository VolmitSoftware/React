library;

import 'package:react_web/localization/reading_side.dart';
import 'package:test/test.dart';

void main() {
  test('should keep the order of a value inside a sentence from the right', () {
    expect(setApart('8.4 ms'), '\u20668.4 ms\u2069');
    expect(setApart('-4'), '\u2066-4\u2069');
  });

  test(
    'should leave a text alone that turns around by itself or not at all',
    () {
      expect(setApart('שרת'), 'שרת');
      expect(setApart('1,608.5'), '1,608.5');
      expect(setApart(''), '');
    },
  );

  test('should set values apart only beside words from the right', () {
    expect(inOneLine(<String>['8.4 ms', 'limit 10']), '8.4 ms, limit 10');
    expect(
      inOneLine(<String>['8.4 ms', 'גבול 10']),
      '\u20668.4 ms\u2069, גבול 10',
    );
    expect(
      inOneLine(<String>['ציון אירוע', '72.4', '+1'], between: ' '),
      'ציון אירוע 72.4 \u2066+1\u2069',
    );
  });
}
