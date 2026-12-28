import 'dart:convert';
import 'dart:io';

import 'server_profile.dart';

/// A frozen profile or heatmap.
final class FakeSnapshot {
  FakeSnapshot(this.meta, this.data);

  final Map<String, Object?> meta;
  final Map<String, Object?> data;

  Map<String, Object?> get detail => <String, Object?>{
    'meta': meta,
    'data': data,
  };

  String get id => meta['id']! as String;
  String get kind => meta['kind']! as String;

  /// The export route's body: the detail as gzip JSON.
  List<int> get gzip => GZipCodec().encode(utf8.encode(jsonEncode(detail)));

  /// `react-<kind>-<server>-<yyyyMMdd-HHmmss>.json.gz`.
  String get filename {
    final DateTime at = DateTime.fromMillisecondsSinceEpoch(
      meta['createdAt']! as int,
    );
    String two(int value) => value.toString().padLeft(2, '0');
    final String server = (meta['server']! as String).replaceAll(
      RegExp(r'[^A-Za-z0-9._-]+'),
      '-',
    );
    return 'react-$kind-$server-${at.year}${two(at.month)}${two(at.day)}-'
        '${two(at.hour)}${two(at.minute)}${two(at.second)}.json.gz';
  }
}

final class FakeSnapshots {
  FakeSnapshots(this.profile);

  final FakeServerProfile profile;
  final List<FakeSnapshot> _all = <FakeSnapshot>[];
  int _count = 0;

  /// The newest kept, as the plugin's `snapshots.keep`.
  static const int keep = 50;

  List<Map<String, Object?>> list(String? kind) => <Map<String, Object?>>[
    for (final FakeSnapshot snapshot in _all.reversed)
      if (kind == null || kind.isEmpty || snapshot.kind == kind) snapshot.meta,
  ];

  FakeSnapshot? byId(String id) {
    for (final FakeSnapshot snapshot in _all) {
      if (snapshot.id == id) return snapshot;
    }
    return null;
  }

  bool remove(String id) {
    final int before = _all.length;
    _all.removeWhere((FakeSnapshot snapshot) => snapshot.id == id);
    return _all.length != before;
  }

  FakeSnapshot add(
    String kind,
    String? label,
    String summary,
    Map<String, Object?> data,
    DateTime now,
  ) {
    String two(int value) => value.toString().padLeft(2, '0');
    final String stamp =
        '${now.year}-${two(now.month)}-${two(now.day)} '
        '${two(now.hour)}:${two(now.minute)}:${two(now.second)}';
    final String id =
        'snap-${profile.slug}-${++_count}-${now.millisecondsSinceEpoch.toRadixString(36)}';
    final Map<String, Object?> meta = <String, Object?>{
      'id': id,
      'kind': kind,
      'label': label == null || label.trim().isEmpty
          ? '${kind == 'profile' ? 'Profile' : 'Heatmap'} $stamp'
          : label.trim(),
      'createdAt': now.millisecondsSinceEpoch,
      'server': profile.label,
      'bytes': 0,
      'summary': summary,
    };
    final FakeSnapshot snapshot = FakeSnapshot(meta, data);
    meta['bytes'] = snapshot.gzip.length;
    _all.add(snapshot);
    if (_all.length > keep) _all.removeRange(0, _all.length - keep);
    return snapshot;
  }
}
