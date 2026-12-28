import '../../model/environment_info.dart';
import '../../model/ring_buffer.dart';
import '../../model/sampler_sample.dart';
import '../../model/series_view.dart';
import '../../model/units.dart';
import '../../service/client_interfaces.dart';
import '../../state/notifier.dart';
import '../../state/polled.dart';
import 'metric_rows.dart';

/// The host facts of a server, and the values that this page works out of
/// them: how full each disk is, and the disk and network rates of a server
/// that does not measure them itself.
final class HostWatch extends Notifier {
  HostWatch(IEnvironmentClient client, PageSight sight) {
    facts = Polled<EnvironmentInfo>(
      client.environment,
      every: const Duration(seconds: 5),
      sight: sight,
    )..addListener(_take);
  }

  /// Four minutes, as long as the live values of a sampler reach back.
  static const int _kept = 48;

  static const String diskRead = 'disk-read-rate';
  static const String diskWrite = 'disk-write-rate';
  static const String received = 'network-receive-rate';
  static const String sent = 'network-send-rate';

  late final Polled<EnvironmentInfo> facts;
  final Map<String, _Track> _tracks = <String, _Track>{};
  final Map<String, SeriesView> _series = <String, SeriesView>{};
  EnvironmentInfo? _last;
  DateTime? _lastAt;
  int _stamp = 0;

  /// Whether nobody waits for the first facts any more.
  bool get settled => !facts.running || facts.hasValue || facts.error != null;

  List<EnvironmentMount> get mounts =>
      facts.value?.mounts ?? const <EnvironmentMount>[];

  EnvironmentMount? mount(String id) => mounts
      .where((EnvironmentMount each) => mountId(each.mount) == id)
      .firstOrNull;

  /// The rates that the facts have, also before there are two of them to
  /// measure between.
  Set<String> get rates => switch (facts.value) {
    null => const <String>{},
    final EnvironmentInfo info => <String>{
      if (info.disks.isNotEmpty) ...<String>[diskRead, diskWrite],
      if (info.network.isNotEmpty) ...<String>[received, sent],
    },
  };

  SamplerSample? sample(String id) => _tracks[id]?.sample;

  /// [id] with its [companions], which are measured at the same times. The
  /// same object until there is another value.
  SeriesView series(String id, {List<String> companions = const <String>[]}) =>
      _series[<String>[id, ...companions].join(' ')] ??= switch (_tracks[id]) {
        null => const SeriesView(),
        final _Track own => SeriesView(
          times: List<DateTime>.of(own.times),
          lines: <SeriesLine>[
            for (final String each in <String>[id, ...companions])
              if (_tracks[each] case final _Track track
                  when track.times.length == own.times.length)
                SeriesLine(each, track.sample.history),
          ],
        ),
      };

  void _take() {
    if (disposed) return;
    if (facts.stamp != _stamp) {
      _stamp = facts.stamp;
      _measure(facts.value!, facts.readAt!);
    }
    notifyListeners();
  }

  void _measure(EnvironmentInfo now, DateTime at) {
    _series.clear();
    final Set<String> there = <String>{};
    for (final EnvironmentMount mount in now.mounts) {
      final String id = mountId(mount.mount);
      there.add(id);
      _add(id, mount.mount, '%', mount.usedFraction * 100, at);
    }
    _tracks.removeWhere(
      (String id, _Track _) => id.startsWith('mount:') && !there.contains(id),
    );
    final EnvironmentInfo? last = _last;
    final DateTime? lastAt = _lastAt;
    _last = now;
    _lastAt = at;
    if (last == null || lastAt == null) return;
    final double seconds = at.difference(lastAt).inMilliseconds / 1000;
    if (seconds <= 0) return;
    void rate(String id, int before, int after) => _add(
      id,
      id,
      'B/s',
      // A counter starts again with the machine.
      after < before ? 0 : (after - before) / seconds,
      at,
    );
    if (now.disks.isNotEmpty && last.disks.isNotEmpty) {
      rate(diskRead, last.totalDiskReadBytes, now.totalDiskReadBytes);
      rate(diskWrite, last.totalDiskWriteBytes, now.totalDiskWriteBytes);
    }
    if (now.network.isNotEmpty && last.network.isNotEmpty) {
      rate(
        received,
        last.totalNetworkReceivedBytes,
        now.totalNetworkReceivedBytes,
      );
      rate(sent, last.totalNetworkSentBytes, now.totalNetworkSentBytes);
    }
  }

  void _add(String id, String name, String unit, double value, DateTime at) =>
      (_tracks[id] ??= _Track(id, name, unit)).add(value, at);

  @override
  void dispose() {
    if (disposed) return;
    facts.dispose();
    super.dispose();
  }
}

/// The last values of one row.
final class _Track {
  _Track(this.id, this.name, this.unit);

  final String id;
  final String name;
  final String unit;
  final RingBuffer _values = RingBuffer(HostWatch._kept);
  final List<DateTime> times = <DateTime>[];
  late SamplerSample sample;

  void add(double value, DateTime at) {
    _values.add(value);
    times.add(at);
    if (times.length > HostWatch._kept) times.removeAt(0);
    sample = SamplerSample(
      id: id,
      name: name,
      suffix: unit,
      value: value,
      display: unit == '%' ? value.toStringAsFixed(1) : compactNumber(value),
      min: _values.minimum ?? value,
      max: _values.maximum ?? value,
      history: _values.snapshot(),
    );
  }
}
