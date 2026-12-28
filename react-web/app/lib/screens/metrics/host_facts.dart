import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../localization/text/watch_text.dart';
import '../../model/host_facts.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'fact_list.dart';
import 'host_watch.dart';
import 'metrics_model.dart';

/// Everything else that a server says about its machine, folded until a
/// person opens it.
class HostFacts extends StatelessWidget {
  const HostFacts(this.model, {super.key});

  final MetricsModel model;

  static const BoxStyle _part = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    shrink: 0,
    padding: Insets.only(top: Length.px(6)),
  );

  @override
  Widget build(BuildContext context) => Follow<(bool, bool)>(
    of: <Watchable>[model, ?model.host?.facts],
    pick: () => (model.factsOpen, model.facts.isNotEmpty),
    builder: (BuildContext context, (bool, bool) now) => StyledBox(
      styles: const <BoxStyle>[_part],
      children: <Widget>[
        WorkGroup(
          id: 'metric-facts',
          label: reactorText(WatchText.metricsFacts),
          open: now.$1,
          onToggle: model.openFacts,
          tools: <Widget>[if (now.$2) _copy()],
          builder: () => switch (model.host) {
            null => WorkEmpty(title: reactorText(WatchText.metricsFactsLive)),
            final HostWatch host => LoadArea(
              source: host.facts,
              loading: reactorText(WatchText.metricsFactsLoading),
              failed: reactorText(WatchText.metricsFactsFailed),
              builder: (BuildContext context) => _Sections(model),
            ),
          },
        ),
      ],
    ),
  );

  Widget _copy() {
    final String name = reactorText(WatchText.metricsAllFacts);
    return Builder(
      builder: (BuildContext context) => IconButton(
        icon: ArcaneIcon.copy(size: IconSize.sm),
        size: ButtonSize.iconSm,
        tooltip: reactorText(SharedText.frameCopy, <String, Object?>{
          'text': name,
        }),
        onPressed: () =>
            model.console.copy(factLines(model.facts), name: name).ignore(),
      ),
    );
  }
}

class _Sections extends StatelessWidget {
  const _Sections(this.model);

  final MetricsModel model;

  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    align: BoxAlign.center,
    columnGap: Length.px(12),
    minHeight: Length.px(WorkSize.row),
    padding: Insets.symmetric(vertical: Length.px(3), horizontal: Length.px(8)),
    corners: BoxCorners.all(Length.px(4)),
  );
  static const BoxStyle _name = BoxStyle(
    grow: 1,
    basis: Length.px(120),
    minWidth: Length.zero,
    wordBreaking: WordBreaking.anywhere,
  );
  static const BoxStyle _value = BoxStyle(
    grow: 3,
    basis: Length.px(200),
    minWidth: Length.zero,
    tabularFigures: true,
    wordBreaking: WordBreaking.anywhere,
  );

  @override
  Widget build(BuildContext context) => Follow<String>(
    of: <Watchable>[?model.host?.facts],
    pick: () => factLines(model.facts),
    builder: (BuildContext context, String _) {
      final WorkColors c = WorkColors.of(context);
      return StyledBox(
        styles: const <BoxStyle>[
          BoxStyle(display: BoxDisplay.flex, direction: FlexDirection.column),
        ],
        children: <Widget>[
          for (final HostSection section in model.facts) ...<Widget>[
            WorkHeading(section.title, tag: BoxTag.h4),
            for (final (int index, (String name, String value))
                in section.facts.indexed)
              StyledBox(
                key: ValueKey<String>('${section.title} $name'),
                styles: <BoxStyle>[
                  _row,
                  BoxStyle(background: c.row(0, odd: index.isOdd)),
                ],
                children: <Widget>[
                  StyledBox.text(
                    name,
                    styles: <BoxStyle>[
                      _name,
                      BoxStyle(color: c.muted),
                    ],
                  ),
                  StyledBox.text(
                    value,
                    reading: sideFor(context, value),
                    styles: const <BoxStyle>[_value],
                  ),
                ],
              ),
          ],
        ],
      );
    },
  );
}
