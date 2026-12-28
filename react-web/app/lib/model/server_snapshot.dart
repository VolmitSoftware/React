import 'sampler_sample.dart';
import 'server_revisions.dart';

class ServerSnapshot {
  final Map<String, SamplerSample> byId;
  final DateTime at;
  final int seq;
  final ServerRevisions? revisions;

  /// When each of the recent snapshots was captured (epoch ms, oldest
  /// first): the time axis of the samplers' live histories, which end with
  /// this snapshot.
  final List<double> times;

  const ServerSnapshot({
    required this.byId,
    required this.at,
    this.seq = 0,
    this.revisions,
    this.times = const <double>[],
  });

  factory ServerSnapshot.fromJson(Map<String, Object?> json) {
    final Map<String, Object?> data = json['data'] as Map<String, Object?>;
    final List<Object?> samplers = data['samplers'] as List<Object?>;
    final Map<String, SamplerSample> byId = <String, SamplerSample>{};
    for (final Object? entry in samplers) {
      final SamplerSample sample = SamplerSample.fromJson(
        entry as Map<String, Object?>,
      );
      byId[sample.id] = sample;
    }
    return ServerSnapshot(
      byId: byId,
      at: DateTime.fromMillisecondsSinceEpoch(
        (data['capturedAtMs'] as num).toInt(),
      ),
      seq: (data['sequence'] as num).toInt(),
      revisions: ServerRevisions.fromEnvelope(json),
    );
  }

  SamplerSample? sampler(String id) {
    final SamplerSample? sample = byId[id];
    return sample != null && sample.available ? sample : null;
  }
}
