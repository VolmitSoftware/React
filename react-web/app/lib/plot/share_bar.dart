import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import 'palette.dart';
import 'share_layout.dart';

/// One part of a [ShareBar].
final class SharePart {
  const SharePart({
    required this.id,
    required this.label,
    required this.share,
    required this.color,
  });

  SharePart.of(ShareSlice slice)
    : id = slice.id ?? other,
      label = slice.label,
      share = slice.share,
      color = slice.color;

  /// The id of the rest without a name of its own.
  static const String other = '-other';

  final String id;
  final String label;

  /// Of the whole bar, from 0 to 1.
  final double share;

  /// The place of its colour in `SeriesPalette`.
  final int color;

  @override
  bool operator ==(Object other) =>
      other is SharePart &&
      other.id == id &&
      other.label == label &&
      other.share == share &&
      other.color == color;

  @override
  int get hashCode => Object.hash(id, label, share, color);
}

/// Parts of a whole in one bar. What the parts do not fill stays the ground of
/// the bar. The names stand in a table or legend beside it, and what the
/// pointer rests on there or here is [lit].
class ShareBar extends StatelessWidget {
  const ShareBar(
    this.parts, {
    this.height = 14,
    this.lit,
    this.onLit,
    this.label,
    super.key,
  });

  final List<SharePart> parts;
  final double height;
  final String? lit;
  final ValueChanged<String?>? onLit;

  /// For a bar whose parts nothing beside it says.
  final String? label;

  static const BoxStyle _bar = BoxStyle(
    display: BoxDisplay.flex,
    width: Length.full,
    // The ground of the page keeps two parts apart.
    columnGap: Length.px(2),
    corners: BoxCorners.all(Length.px(3)),
    overflowX: BoxOverflow.hidden,
    overflowY: BoxOverflow.hidden,
  );
  static const BoxStyle _part = BoxStyle(
    height: Length.full,
    basis: Length.zero,
    minWidth: Length.px(1),
    transitions: <BoxTransition>[
      BoxTransition(<BoxChange>[BoxChange.opacity], duration: WorkMotion.quick),
    ],
    on: <BoxOn>[
      BoxOn(BoxWhen.reducedMotion, BoxStyle(transitions: <BoxTransition>[])),
    ],
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final SeriesPalette palette = SeriesPalette.of(context);
    final double free =
        1 - parts.fold(0, (double sum, SharePart part) => sum + part.share);
    return StyledBox(
      semantics: label == null
          ? BoxSemantics.decoration
          : BoxSemantics(role: BoxRole.img, label: label),
      onHover: onLit == null
          ? null
          : (bool over) {
              if (!over) onLit!(null);
            },
      styles: <BoxStyle>[
        _bar,
        BoxStyle(height: Length.px(height)),
      ],
      children: <Widget>[
        for (final SharePart part in parts)
          StyledBox(
            key: ValueKey<String>(part.id),
            title: part.label,
            onHover: onLit == null
                ? null
                : (bool over) {
                    if (over) onLit!(part.id);
                  },
            styles: <BoxStyle>[
              _part,
              BoxStyle(
                background: palette.at(part.color),
                opacity: lit == null || lit == part.id ? 1 : .35,
              ),
            ],
            moving: BoxStyle(grow: part.share),
          ),
        if (free > .001)
          StyledBox(
            styles: <BoxStyle>[
              _part,
              BoxStyle(background: c.inset),
            ],
            moving: BoxStyle(grow: free),
          ),
      ],
    );
  }
}

/// The colour of a part beside its name.
class SeriesSwatch extends StatelessWidget {
  const SeriesSwatch(this.color, {super.key});

  /// The place of the colour in `SeriesPalette`.
  final int color;

  static const BoxStyle _box = BoxStyle(
    display: BoxDisplay.inlineBlock,
    width: Length.px(10),
    height: Length.px(10),
    shrink: 0,
    corners: BoxCorners.all(Length.px(2)),
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    semantics: BoxSemantics.decoration,
    styles: <BoxStyle>[
      _box,
      BoxStyle(background: SeriesPalette.of(context).at(color)),
    ],
  );
}

/// [items] as the parts of a bar, the biggest ones by name.
List<SharePart> shareParts(List<ShareItem> items) => <SharePart>[
  for (final ShareSlice slice in shareSlices(
    items,
    otherLabel: reactorText(SharedText.chartOther),
  ))
    SharePart.of(slice),
];
