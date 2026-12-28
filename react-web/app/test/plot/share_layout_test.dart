library;

import 'package:react_web/plot/share_layout.dart';
import 'package:test/test.dart';

void main() {
  group('shareSlices', () {
    test('keeps the biggest six and sums the rest into Other', () {
      final List<ShareSlice> slices = shareSlices(<ShareItem>[
        for (int index = 0; index < 9; index++)
          ShareItem('o$index', 'Owner $index', (index + 1).toDouble()),
      ], otherLabel: 'Other');
      expect(slices.length, 7);
      expect(slices.take(6).map((ShareSlice slice) => slice.id), <String>[
        'o8',
        'o7',
        'o6',
        'o5',
        'o4',
        'o3',
      ]);
      expect(slices.last.isOther, isTrue);
      expect(slices.last.value, 1 + 2 + 3);
      expect(slices.last.color, kShareColors - 1);
      expect(slices.first.start, 0);
      expect(slices.last.end, 1);
      for (int index = 1; index < slices.length; index++) {
        expect(slices[index].start, closeTo(slices[index - 1].end, 1e-9));
      }
      expect(slices.first.share, closeTo(9 / 45, 1e-9));
    });

    test('gives every named slice its own colour', () {
      final List<ShareSlice> slices = shareSlices(<ShareItem>[
        for (int index = 0; index < 6; index++)
          ShareItem('same-ish-$index', 'x', 1),
      ], otherLabel: 'Other');
      expect(slices.map((ShareSlice slice) => slice.color).toSet().length, 6);
      expect(slices.any((ShareSlice slice) => slice.isOther), isFalse);
    });

    test('keeps an owner on its colour while the ranking moves', () {
      int colorOf(List<ShareSlice> slices, String id) =>
          slices.firstWhere((ShareSlice slice) => slice.id == id).color;
      final List<ShareSlice> before = shareSlices(const <ShareItem>[
        ShareItem('Iris', 'Iris', 5),
        ShareItem('React', 'React', 1),
      ], otherLabel: 'Other');
      final List<ShareSlice> after = shareSlices(const <ShareItem>[
        ShareItem('Iris', 'Iris', 1),
        ShareItem('React', 'React', 5),
      ], otherLabel: 'Other');
      expect(colorOf(after, 'Iris'), colorOf(before, 'Iris'));
    });

    test('drops zero, negative and broken values; nothing left is empty', () {
      expect(
        shareSlices(const <ShareItem>[
          ShareItem('a', 'a', 0),
          ShareItem('b', 'b', -2),
          ShareItem('c', 'c', double.nan),
        ], otherLabel: 'Other'),
        isEmpty,
      );
    });
  });
}
