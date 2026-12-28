import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../frame/frame_state.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/range_history.dart';
import '../state/notifier.dart';
import '../state/range_pick.dart';
import 'follow.dart';

String rangeText(ChartRange range) => switch (range) {
  ChartRange.live => reactorText(SharedText.chartRangeLive),
  ChartRange.all => reactorText(SharedText.commonAll),
  _ => range.id,
};

/// The time range of every chart in the app. Where the words do not fit it is
/// a select.
class RangeChoice extends StatelessWidget {
  const RangeChoice(
    this.ranges, {
    this.offers = ChartRange.values,
    this.missing,
    this.id = 'chart-range',
    super.key,
  });

  final RangePick ranges;

  /// The ranges that there are values for, the shortest one first. The others
  /// cannot be chosen.
  final List<ChartRange> offers;

  /// Why the others cannot be chosen.
  final String? missing;
  final String id;

  @override
  Widget build(BuildContext context) {
    final FrameState frame = ReactConsole.of(context).frame;
    return Follow<(ChartRange, bool)>(
      of: <Watchable>[ranges, frame],
      pick: () => (ranges.within(offers), frame.fit == FrameFit.phone),
      builder: (BuildContext context, (ChartRange, bool) now) =>
          now.$2 ? _select(now.$1) : _choice(now.$1),
    );
  }

  Widget _choice(ChartRange range) => WorkChoice<ChartRange>(
    id: id,
    label: reactorText(SharedText.chartRange),
    value: range,
    onChanged: ranges.select,
    options: <WorkOption<ChartRange>>[
      for (final ChartRange each in ChartRange.values)
        WorkOption<ChartRange>(
          each,
          rangeText(each),
          disabled: !offers.contains(each),
          disabledBecause: offers.contains(each) ? null : missing,
        ),
    ],
  );

  /// As wide as its word, where the choice would take the whole line for it.
  Widget _select(ChartRange range) => ArcaneSelect(
    id: id,
    ariaLabel: reactorText(SharedText.chartRange),
    value: range.name,
    onChanged: (String name) => ranges.select(ChartRange.values.byName(name)),
    options: <ArcaneSelectOption>[
      for (final ChartRange each in ChartRange.values)
        ArcaneSelectOption(
          value: each.name,
          label: switch (missing) {
            final String missing when !offers.contains(each) =>
              '${rangeText(each)}: $missing',
            _ => rangeText(each),
          },
          disabled: !offers.contains(each),
        ),
    ],
  );
}
