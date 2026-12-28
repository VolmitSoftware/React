import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/go_to.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/reading.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'now_model.dart';
import 'vital.dart';

/// TPS, tick time, players and heap in one strip. Each one leads to its
/// metric.
class Vitals extends StatelessWidget {
  const Vitals(this.model, {super.key});

  final NowModel model;

  static const String _container = 'vitals';

  /// Where the names stand over the values. The longest languages need this
  /// much for one line.
  static const BoxWhen _narrow = BoxWhen.boxAtMost(
    Length.px(800),
    container: _container,
  );
  static const BoxStyle _strip = BoxStyle(
    container: _container,
    display: BoxDisplay.flex,
    shrink: 0,
  );

  /// Breaks into more lines for a reader with large letters.
  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    align: BoxAlign.center,
    grow: 1,
    minWidth: Length.zero,
    minHeight: Length.px(40),
    columnGap: Length.px(12),
    padding: Insets.symmetric(horizontal: Length.px(rowInset)),
    on: <BoxOn>[
      BoxOn(
        _narrow,
        BoxStyle(
          columnGap: Length.px(4),
          padding: Insets.symmetric(
            horizontal: Length.px(6),
            vertical: Length.px(2),
          ),
        ),
      ),
    ],
  );
  static const BoxStyle _vital = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    justify: BoxAlign.center,
    minHeight: Length.px(32),
    minWidth: Length.minContent,
    padding: Insets.symmetric(horizontal: Length.px(8)),
    corners: BoxCorners.all(Length.px(4)),
    decoration: TextDecoration.none,
    on: <BoxOn>[
      BoxOn(
        _narrow,
        BoxStyle(
          basis: Length.zero,
          padding: Insets.symmetric(horizontal: Length.px(6)),
        ),
      ),
      BoxOn(BoxWhen.coarsePointer, BoxStyle(minHeight: Length.px(44))),
    ],
  );

  /// The parts of a phone's width, so that no language cuts a name and no
  /// value moves the one beside it.
  static const Map<Vital, BoxStyle> _parts = <Vital, BoxStyle>{
    Vital.tps: BoxStyle(on: <BoxOn>[BoxOn(_narrow, BoxStyle(grow: .62))]),
    Vital.tickTime: BoxStyle(on: <BoxOn>[BoxOn(_narrow, BoxStyle(grow: 1.33))]),
    Vital.players: BoxStyle(on: <BoxOn>[BoxOn(_narrow, BoxStyle(grow: 1.05))]),
    Vital.heap: BoxStyle(on: <BoxOn>[BoxOn(_narrow, BoxStyle(grow: 2))]),
  };
  static const BoxStyle _pair = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    minWidth: Length.zero,
    on: <BoxOn>[
      BoxOn(
        _narrow,
        BoxStyle(direction: FlexDirection.column, align: BoxAlign.start),
      ),
    ],
  );
  static const BoxStyle _name = BoxStyle(
    maxWidth: Length.full,
    on: <BoxOn>[BoxOn(_narrow, BoxStyle(fontSize: Length.rem(.75)))],
  );
  static const BoxStyle _figure = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    minWidth: Length.zero,
    maxWidth: Length.full,
  );
  static const BoxStyle _value = BoxStyle(
    display: BoxDisplay.block,
    minWidth: Length.zero,
    overflowX: BoxOverflow.hidden,
    fontSize: Length.rem(.875),
  );
  static const BoxStyle _wideOnly = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    on: <BoxOn>[BoxOn(_narrow, BoxStyle(display: BoxDisplay.none))],
  );
  static const BoxStyle _note = BoxStyle(
    fontSize: Length.rem(.6875),
    whiteSpace: WhiteSpace.nowrap,
    on: <BoxOn>[BoxOn(_narrow, BoxStyle(display: BoxDisplay.none))],
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      styles: <BoxStyle>[
        _strip,
        BoxStyle(border: BoxLines.only(bottom: BoxLine(1, c.divider))),
      ],
      children: <Widget>[
        StyledBox(
          styles: const <BoxStyle>[_row],
          children: <Widget>[
            for (final Vital vital in Vital.values)
              Follow<(VitalValue, bool, Object)>(
                of: <Watchable>[
                  model.live,
                  model.console.alerts,
                  model.server.catalog,
                ],
                pick: () => (
                  vitalOf(vital, model.snapshot, model.console.alerts.limits),
                  model.server.catalog.notReported(vital.samplerId),
                  model.answers,
                ),
                builder: (
                  BuildContext context,
                  (VitalValue, bool, Object) now,
                ) => _link(context, c, vital, now.$1, missing: now.$2),
              ),
          ],
        ),
      ],
    );
  }

  Widget _link(
    BuildContext context,
    WorkColors c,
    Vital vital,
    VitalValue shown, {
    required bool missing,
  }) {
    final ReactConsole console = model.console;
    final MetricsPlace metric = MetricsPlace(
      model.server.serverId,
      metric: vital.samplerId,
    );
    final bool none = shown.reading.value == Reading.none.value;
    final String? why = none && missing
        ? reactorText(SharedText.commonNotReported)
        : null;
    final double? share = shown.share;
    final String? percent = share == null ? null : '${(share * 100).round()}%';
    // A value that cannot be there does not wear a tone.
    final WorkTone tone = model.answers ? shown.tone : WorkTone.neutral;
    return StyledBox(
      tag: BoxTag.a,
      id: 'vital-${vital.name}',
      href: console.route.href(metric),
      onTap: () {
        console.frame.openedRow = 'vital-${vital.name}';
        openPlace(console, metric);
      },
      title: why,
      semantics: BoxSemantics(
        label: <String>[
          vital.label,
          if (why != null) why else shown.reading.text,
          if (percent != null && percent != shown.reading.text) percent,
        ].join(', '),
      ),
      styles: <BoxStyle>[
        _vital,
        _parts[vital]!,
        BoxStyle(
          color: model.answers ? c.ink : c.muted,
          on: <BoxOn>[BoxOn(BoxWhen.hovered, BoxStyle(background: c.hover))],
        ),
      ],
      children: <Widget>[
        StyledBox(
          tag: BoxTag.span,
          styles: const <BoxStyle>[_pair],
          children: <Widget>[
            StyledBox.text(
              vital.label,
              styles: <BoxStyle>[
                oneLine,
                _name,
                BoxStyle(color: c.muted),
              ],
            ),
            StyledBox(
              tag: BoxTag.span,
              styles: const <BoxStyle>[_figure],
              children: <Widget>[
                StyledBox(
                  tag: BoxTag.span,
                  styles: const <BoxStyle>[_value],
                  children: <Widget>[
                    ValueText(shown.reading, tone: tone, strong: true),
                  ],
                ),
                if (share != null)
                  StyledBox(
                    tag: BoxTag.span,
                    styles: const <BoxStyle>[_wideOnly],
                    children: <Widget>[
                      WorkMeter(
                        share,
                        width: 72,
                        tone: tone == WorkTone.neutral ? WorkTone.accent : tone,
                      ),
                      if (percent != shown.reading.text)
                        StyledBox.text(
                          percent!,
                          styles: <BoxStyle>[
                            const BoxStyle(tabularFigures: true),
                            BoxStyle(color: c.muted),
                          ],
                        ),
                    ],
                  ),
              ],
            ),
          ],
        ),
        if (why != null)
          StyledBox.text(
            why,
            styles: <BoxStyle>[
              _note,
              BoxStyle(color: c.muted),
            ],
          ),
      ],
    );
  }
}
