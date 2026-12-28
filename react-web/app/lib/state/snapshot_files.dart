/// The names of files made from a map snapshot.
library;

import '../model/snapshot.dart';

String heatmapPngName(SnapshotMeta meta) =>
    snapshotFileName(meta).replaceFirst(RegExp(r'\.json\.gz$'), '.png');
