/// The geometry of the share bars: the biggest parts of a whole with the rest
/// as "Other", and the segments of a stacked bar.
library;

import 'dart:math' as math;

/// The colours of `SeriesPalette`, and as the last one the grey of "Other".
const int kShareColors = 7;

/// One part of a whole.
class ShareItem {
  const ShareItem(this.id, this.label, this.value);

  final String id;
  final String label;
  final double value;
}

/// One slice: [start] and [end] are fractions of the turn (0 to 1), [color]
/// the series index. [id] is null for "Other".
class ShareSlice {
  const ShareSlice({
    required this.id,
    required this.label,
    required this.value,
    required this.start,
    required this.end,
    required this.color,
  });

  final String? id;
  final String label;
  final double value;
  final double start;
  final double end;
  final int color;

  double get share => end - start;
  bool get isOther => id == null;
}

int _hash(String id) {
  int hash = 0;
  for (final int unit in id.codeUnits) {
    hash = (hash * 31 + unit) & 0x7fffffff;
  }
  return hash;
}

/// The [top] biggest positive [items] as slices, biggest first, and the
/// rest summed into one [otherLabel] slice at the end. Each named slice
/// keeps the colour its id hashes to unless a bigger slice took it, so an
/// owner tends to keep its colour while the ranking moves.
List<ShareSlice> shareSlices(
  List<ShareItem> items, {
  int top = kShareColors - 1,
  required String otherLabel,
}) {
  final List<ShareItem> positive = <ShareItem>[
    for (final ShareItem item in items)
      if (item.value > 0 && item.value.isFinite) item,
  ]..sort((ShareItem a, ShareItem b) => b.value.compareTo(a.value));
  final double whole = positive.fold(
    0,
    (double sum, ShareItem item) => sum + item.value,
  );
  if (whole <= 0) return const <ShareSlice>[];
  final int named = math.min(
    positive.length <= top + 1 ? positive.length : top,
    kShareColors - 1,
  );
  final Set<int> taken = <int>{};
  final List<ShareSlice> slices = <ShareSlice>[];
  double cursor = 0;
  for (final ShareItem item in positive.take(named)) {
    int color = _hash(item.id) % (kShareColors - 1);
    while (taken.contains(color)) {
      color = (color + 1) % (kShareColors - 1);
    }
    taken.add(color);
    final double end = cursor + item.value / whole;
    slices.add(
      ShareSlice(
        id: item.id,
        label: item.label,
        value: item.value,
        start: cursor,
        end: end,
        color: color,
      ),
    );
    cursor = end;
  }
  final double rest = positive
      .skip(named)
      .fold(0, (double sum, ShareItem item) => sum + item.value);
  if (rest > 0) {
    slices.add(
      ShareSlice(
        id: null,
        label: otherLabel,
        value: rest,
        start: cursor,
        end: 1,
        color: kShareColors - 1,
      ),
    );
  }
  return slices;
}
