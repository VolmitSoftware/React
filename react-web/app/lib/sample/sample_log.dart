import 'sample_metrics.dart' show SampleJson;

/// The console of a sample server: the recorded lines, then one of them
/// again every few seconds.
final class SampleLog {
  SampleLog(List<String> lines, int nowMs)
    : _texts = <String>[
        for (final String line in lines) line.substring(line.indexOf(' ') + 1),
      ],
      _nextMs = nowMs + _everyMs {
    for (final (int index, String text) in _texts.indexed) {
      add(text, nowMs - (_texts.length - index) * 2000);
    }
  }

  static const int _everyMs = 4000;
  static const int _kept = 2000;

  final List<String> _texts;
  final List<(int, String)> _lines = <(int, String)>[];
  int _nextMs;
  int _next = 0;
  int _seq = 0;

  /// Adds [text], which starts with its level: `INFO]: Saved the game`.
  void add(String text, int atMs) {
    final DateTime at = DateTime.fromMillisecondsSinceEpoch(atMs);
    String two(int value) => value.toString().padLeft(2, '0');
    _lines.add((
      ++_seq,
      '[${two(at.hour)}:${two(at.minute)}:${two(at.second)} $text',
    ));
    if (_lines.length > _kept) _lines.removeAt(0);
  }

  SampleJson page(Map<String, String> query, int nowMs) {
    while (_texts.isNotEmpty && _nextMs <= nowMs) {
      add(_texts[_next++ % _texts.length], _nextMs);
      _nextMs += _everyMs;
    }
    final int limit = (int.tryParse(query['limit'] ?? '') ?? 200).clamp(
      1,
      1000,
    );
    final int? after = int.tryParse(query['after'] ?? '');
    final List<(int, String)> shown = after == null
        ? _lines.skip((_lines.length - limit).clamp(0, _lines.length)).toList()
        : _lines
              .where(((int, String) line) => line.$1 > after)
              .take(limit)
              .toList();
    return <String, Object?>{
      'data': <Object?>[
        for (final (int seq, String line) in shown)
          after == null ? line : <String, Object?>{'seq': seq, 'line': line},
      ],
      'lastSeq': shown.isEmpty ? _seq : shown.last.$1,
    };
  }
}
