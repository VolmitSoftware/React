import '../../localization/reactor_text.dart';
import '../../localization/reading_side.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/call_tree.dart';
import '../../model/profiler.dart';
import '../../model/units.dart';

/// "4,210 samples".
String samplesText(int count) => count == 1
    ? reactorText(CodeText.profilerOneSample)
    : reactorText(CodeText.profilerSampleCount, <String, Object?>{
        'count': groupThousands(count),
      });

/// How long the sampler has run: "42 s", "5 min 12 s", "1 h 2 min".
String runText(int milliseconds) {
  final int seconds = milliseconds ~/ 1000;
  String part(SharedText unit, int value) =>
      reactorText(unit, <String, Object?>{'value': value});
  if (seconds < 60) return part(SharedText.ageSeconds, seconds);
  final int minutes = seconds ~/ 60;
  if (minutes < 60) {
    return '${part(SharedText.ageMinutes, minutes)} '
        '${part(SharedText.ageSeconds, seconds % 60)}';
  }
  return '${part(SharedText.ageHours, minutes ~/ 60)} '
      '${part(SharedText.ageMinutes, minutes % 60)}';
}

/// What [node] is called: its method without the package, "(12 frames)" for
/// the ones that it folds, "Other" for the rest under a frame.
String nodeName(ProfilerNode node) => node.isCollapsed
    ? reactorText(CodeText.profilerFrames, <String, Object?>{
        'count': node.collapsed.length,
      })
    : node.isOther
    ? reactorText(SharedText.chartOther)
    : splitFrame(node.method).short;

/// "NoiseGenerator.sample, Iris, 38.2%, 1,608 samples", with the frames that
/// it folds under it.
String nodeText(ProfilerNode node, int samples) => <String>[
  inOneLine(<String>[
    nodeName(node),
    if (node.ownerName.isNotEmpty) node.ownerName,
    if (samples > 0) profilerPercentText(node.total * 100 / samples),
    samplesText(node.total),
  ]),
  ...node.collapsed,
].join('\n');
