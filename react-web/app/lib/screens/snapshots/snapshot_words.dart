import 'package:clock/clock.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/ages.dart';
import '../../model/snapshot.dart';

/// "Profile", or the label of a kind that this page does not know.
String kindWord(SnapshotMeta meta) => switch (meta.kind) {
  SnapshotKind.profile => reactorText(CodeText.snapshotKindProfile),
  SnapshotKind.heatmap => reactorText(CodeText.snapshotKindHeatmap),
  null => meta.label,
};

String nameOf(SnapshotMeta meta) => snapshotName(meta, kind: kindWord(meta));

/// "2026-12-27 14:03".
String takenText(DateTime at) => stampText(at).substring(0, 16);

/// "13:51", with the day for another one than today.
String takenShort(DateTime at) {
  final String stamp = takenText(at);
  return stamp.startsWith(stampText(clock.now()).substring(0, 10))
      ? stamp.substring(11)
      : stamp;
}
