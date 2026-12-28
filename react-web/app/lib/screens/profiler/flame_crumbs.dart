import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/profiler.dart';
import '../../ui/ui.dart';
import 'profile_words.dart';

/// The frames over the one that fills the flame graph. A press goes back out
/// to one of them.
class FlameCrumbs extends StatelessWidget {
  const FlameCrumbs({required this.trail, required this.onPick, super.key});

  /// From all threads down to the frame on top of the graph.
  final List<ProfilerNode> trail;

  /// Gets the place of a frame in [trail].
  final ValueChanged<int> onPick;

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(2),
    shrink: 1,
    grow: 1,
    minWidth: Length.zero,
  );

  @override
  Widget build(BuildContext context) {
    if (trail.length < 2) return nothing;
    final int last = trail.length - 1;
    final bool short = ReactConsole.of(context).frame.fit != FrameFit.wide;
    // Room for the last ones, which say where the graph is.
    final int from = short ? last : last - 1;
    final List<int> between = <int>[
      for (int depth = short ? 0 : 1; depth < from; depth++) depth,
    ];
    return StyledBox(
      styles: const <BoxStyle>[_line],
      children: <Widget>[
        if (!short) _crumb(0),
        if (between.isNotEmpty) ...<Widget>[
          if (!short) _next(context),
          ArcaneDropdownMenu(
            trigger: Button.ghost(
              icon: ArcaneIcon.ellipsis(size: IconSize.sm),
              size: ButtonSize.iconSm,
              semanticLabel: reactorText(SharedText.commonMoreActions),
            ),
            items: <ArcaneMenuItem>[
              for (final int depth in between)
                MenuItemAction(
                  label: nodeName(trail[depth]),
                  onSelect: () => onPick(depth),
                ),
            ],
          ),
        ],
        for (
          int depth = from < 1 ? 1 : from;
          depth <= last;
          depth++
        ) ...<Widget>[
          _next(context),
          if (depth < last)
            _crumb(depth)
          else
            StyledBox.text(
              nodeName(trail[depth]),
              title: nodeName(trail[depth]),
              semantics: const BoxSemantics(current: BoxCurrent.location),
              styles: const <BoxStyle>[
                oneLine,
                // As far from the arrow as the text of a button.
                BoxStyle(
                  weight: 600,
                  shrink: 1,
                  fontSize: Length.rem(.8125),
                  padding: Insets.symmetric(horizontal: Length.px(8)),
                ),
              ],
            ),
        ],
      ],
    );
  }

  Widget _crumb(int depth) => Button.ghost(
    label: nodeName(trail[depth]),
    truncate: true,
    onPressed: () => onPick(depth),
  );

  static Widget _next(BuildContext context) => Icon.catalogue(
    ArcaneIcon.chevronRight,
    size: IconSize.xs,
    tint: WorkColors.of(context).muted,
  );
}
