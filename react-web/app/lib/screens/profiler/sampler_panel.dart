import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';
import 'package:clock/clock.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/profiler.dart';
import '../../model/units.dart';
import '../../state/notifier.dart';
import '../../state/profiler_view.dart';
import '../../ui/ui.dart';
import 'profile_words.dart';
import 'profiler_model.dart';

/// What the sampler does, or how it will do it with the next start. The same
/// rows either way, so nothing moves when it starts.
class SamplerPanel extends StatelessWidget {
  const SamplerPanel(this.model, {super.key});

  final ProfilerModel model;

  @override
  Widget build(BuildContext context) =>
      Follow<(ProfilerStatus?, bool, int, ProfilerThreads, int)>(
        of: <Watchable>[model, ...model.watches],
        pick: () => (
          model.status,
          model.refusal == null && !model.source!.control.busy,
          model.interval,
          model.threads,
          model.limit,
        ),
        builder:
            (
              BuildContext context,
              (ProfilerStatus?, bool, int, ProfilerThreads, int) now,
            ) {
              final ProfilerStatus? running = model.running ? now.$1 : null;
              return StyledBox(
                children: <Widget>[
                  DockPart.plain(
                    rows: <Widget>[
                      FactRow(
                        reactorText(CodeText.profilerSamples),
                        now.$1 == null ? '--' : groupThousands(now.$1!.samples),
                      ),
                      if (running != null) ..._facts(running),
                    ],
                  ),
                  DockProperties(
                    children: <Widget>[
                      if (running == null) ..._choices(enabled: now.$2),
                      _refresh(),
                      _idle(),
                    ],
                  ),
                ],
              );
            },
      );

  static List<Widget> _facts(ProfilerStatus status) => <Widget>[
    FactRow(
      reactorText(CodeText.profilerInterval),
      withUnit('${status.intervalMs}', 'ms'),
    ),
    FactRow(reactorText(CodeText.profilerThreads), threadsName(status.threads)),
    FactRow(reactorText(CodeText.profilerStopsAfter), _limitText(status)),
  ];

  /// "10 min, 9 min 18 s left".
  static String _limitText(ProfilerStatus status) {
    final (DateTime? from, DateTime? to) = (status.startedAt, status.stopsAt);
    if (to == null) return reactorText(SharedText.commonNever);
    final Duration left = to.difference(clock.now());
    final String rest = reactorText(
      CodeText.profilerTimeLeft,
      <String, Object?>{
        'time': runText(left.isNegative ? 0 : left.inMilliseconds),
      },
    );
    if (from == null) return rest;
    return '${_minutes(to.difference(from).inMinutes)}, $rest';
  }

  static String _minutes(int minutes) =>
      reactorText(SharedText.ageMinutes, <String, Object?>{'value': minutes});

  List<Widget> _choices({required bool enabled}) => <Widget>[
    _choice(
      'profiler-interval',
      CodeText.profilerInterval,
      '${model.interval}',
      <String, String>{
        for (final int each in ProfilerModel.intervals)
          '$each': withUnit('$each', 'ms'),
      },
      (String value) => model.chooseInterval(int.parse(value)),
      enabled: enabled,
    ),
    _choice(
      'profiler-threads',
      CodeText.profilerThreads,
      model.threads.name,
      <String, String>{
        for (final ProfilerThreads each in ProfilerThreads.values)
          each.name: threadsName(each),
      },
      (String value) =>
          model.chooseThreads(ProfilerThreads.values.byName(value)),
      enabled: enabled,
    ),
    _choice(
      'profiler-limit',
      CodeText.profilerStopsAfter,
      '${model.limit}',
      <String, String>{
        for (final int each in ProfilerModel.limits) '$each': _minutes(each),
      },
      (String value) => model.chooseLimit(int.parse(value)),
      enabled: enabled,
    ),
  ];

  Widget _refresh() => Follow<ProfilerRefresh>(
    of: <Watchable>[model.source!],
    pick: () => model.source!.control.refresh,
    builder: (BuildContext context, ProfilerRefresh refresh) => _choice(
      'profiler-refresh',
      CodeText.profilerRefreshEvery,
      refresh.name,
      <String, String>{
        for (final ProfilerRefresh each in ProfilerRefresh.values)
          each.name: each == ProfilerRefresh.paused
              ? reactorText(SharedText.profilerPaused)
              : reactorText(SharedText.ageSeconds, <String, Object?>{
                  'value': each.seconds,
                }),
      },
      (String value) => model.source!.control.setRefresh(
        ProfilerRefresh.values.byName(value),
      ),
    ),
  );

  Widget _idle() => Follow<bool>(
    of: <Watchable>[model.source!],
    pick: () => model.source!.control.idle,
    builder: (BuildContext context, bool idle) => WorkProperty(
      label: reactorText(CodeText.profilerIdle),
      controlId: 'profiler-idle',
      control: OnOff(
        id: 'profiler-idle',
        label: reactorText(CodeText.profilerIdle),
        value: idle,
        onChanged: (bool on) => model.source!.control.setIdle(on),
      ),
    ),
  );

  static Widget _choice(
    String id,
    CodeText name,
    String value,
    Map<String, String> options,
    ValueChanged<String> onChanged, {
    bool enabled = true,
  }) => WorkProperty(
    label: reactorText(name),
    controlId: id,
    control: ArcaneSelect(
      id: id,
      fullWidth: true,
      ariaLabel: reactorText(name),
      disabled: !enabled,
      value: value,
      options: <ArcaneSelectOption>[
        for (final MapEntry<String, String> option in options.entries)
          ArcaneSelectOption(label: option.value, value: option.key),
      ],
      onChanged: onChanged,
    ),
  );
}

String threadsName(ProfilerThreads threads) => reactorText(switch (threads) {
  ProfilerThreads.server => CodeText.profilerThreadsServer,
  ProfilerThreads.all => CodeText.profilerThreadsAll,
});
