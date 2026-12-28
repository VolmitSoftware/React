/// How long ago something was, in the one short form every place uses.
library;

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';

/// "42 s", "5 min", "3 h", "2 d" from [at] to [now]. A clock that runs
/// ahead reads as "0 s".
String ageText(DateTime at, DateTime now) {
  final int seconds = now.difference(at).inSeconds;
  final (SharedText unit, int value) = switch (seconds) {
    <= 0 => (SharedText.ageSeconds, 0),
    < 60 => (SharedText.ageSeconds, seconds),
    < 3600 => (SharedText.ageMinutes, seconds ~/ 60),
    < 86400 => (SharedText.ageHours, seconds ~/ 3600),
    _ => (SharedText.ageDays, seconds ~/ 86400),
  };
  return reactorText(unit, <String, Object?>{'value': value});
}

/// The full local time behind an age: "2026-12-27 14:03:09".
String stampText(DateTime at) {
  final DateTime time = at.toLocal();
  String two(int value) => value.toString().padLeft(2, '0');
  return '${time.year}-${two(time.month)}-${two(time.day)} '
      '${two(time.hour)}:${two(time.minute)}:${two(time.second)}';
}

/// "14:05", or "14:05:12" with [seconds].
String clockText(DateTime at, {bool seconds = false}) =>
    stampText(at).substring(11, seconds ? 19 : 16);
