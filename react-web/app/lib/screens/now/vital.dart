/// The four values that say how a server feels, without a widget.
library;

import 'package:arcane_ui/workbench.dart' show WorkTone;

import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/alert_thresholds.dart';
import '../../model/limits.dart';
import '../../model/reading.dart';
import '../../model/sampler_sample.dart';
import '../../model/server_snapshot.dart';

enum Vital {
  tps('ticks-per-second', SharedText.overviewTps),
  tickTime('tick-time', SharedText.commonTickTime),
  players('players', SharedText.commonPlayers),
  heap('jvm-heap-utilization', SharedText.memoryHeapInUse);

  const Vital(this.samplerId, this._label);

  /// The metric that it leads to.
  final String samplerId;
  final SharedText _label;

  String get label => reactorText(_label);
}

/// What a vital shows. [share] is only there for one that is part of a whole.
typedef VitalValue = ({Reading reading, WorkTone tone, double? share});

const VitalValue _none = (
  reading: Reading.none,
  tone: WorkTone.neutral,
  share: null,
);

VitalValue vitalOf(
  Vital vital,
  ServerSnapshot? snapshot,
  AlertThresholds limits,
) {
  final SamplerSample? sample = snapshot?.sampler(vital.samplerId);
  if (vital != Vital.heap) {
    return sample == null
        ? _none
        : (
            reading: readingOf(sample),
            tone: toneOf(vital.samplerId, sample.value, limits),
            share: null,
          );
  }
  final Reading used = readingOf(snapshot?.sampler('memory-used'));
  if (sample == null && used.value == Reading.none.value) return _none;
  return (
    reading: _heap(used, sample, snapshot?.sampler('jvm-heap-max')),
    tone: sample == null
        ? WorkTone.neutral
        : toneOf(vital.samplerId, sample.value, limits),
    share: sample == null ? null : (sample.value / 100).clamp(0.0, 1.0),
  );
}

/// "11.2 of 16.0 GB", as much of it as the server says.
Reading _heap(Reading used, SamplerSample? share, SamplerSample? most) {
  if (used.value == Reading.none.value) return readingOf(share);
  if (most == null) return used;
  final Reading total = readingOf(most);
  return Reading(
    value: reactorText(SharedText.valueOfTotal, <String, Object?>{
      'used': used.unit == total.unit ? used.value : used.text,
      'total': total.text,
    }),
    unit: '',
  );
}
