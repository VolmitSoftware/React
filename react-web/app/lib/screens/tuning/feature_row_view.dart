import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../model/knob.dart';
import '../../state/control_list_controller.dart';
import '../../state/grants.dart';
import '../../ui/ui.dart';
import 'feature_rows.dart';
import 'features_model.dart';
import 'setting_row.dart';

/// A feature or tweak with its switch, and under it its settings.
class FeatureRowView extends StatelessWidget {
  const FeatureRowView(
    this.model,
    this.row, {
    required this.grant,
    required this.unfolds,
    required this.open,
    required this.phone,
    required this.odd,
    super.key,
  });

  final FeaturesModel model;
  final FeatureRow row;
  final Grant grant;

  /// Whether it has settings to show.
  final bool unfolds;
  final bool open;

  /// The switch leaves too little of a phone for most names, so there they
  /// have the row for themselves and may take two lines.
  final bool phone;

  /// Whether it lies on a stripe.
  final bool odd;

  static String idOf(FeatureRow row) => row.key;

  static const BoxStyle _names = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.baseline,
    columnGap: Length.px(8),
    minWidth: Length.zero,
  );
  static const BoxStyle _small = BoxStyle(
    fontSize: Length.rem(.75),
    whiteSpace: WhiteSpace.nowrap,
    shrink: 0,
  );
  static const BoxStyle _wraps = BoxStyle(
    wrap: true,
    leading: 1.35,
    padding: Insets.symmetric(vertical: Length.px(3)),
  );
  static const BoxStyle _corners = BoxStyle(
    corners: BoxCorners.all(Length.px(4)),
  );
  static const BoxStyle _inset = BoxStyle(
    padding: Insets.only(start: Length.px(24), bottom: Length.px(6)),
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final String name = row.item.name;
    final String does = row.item.description.trim();
    final String tip = '${idOf(row)}-tip';
    final BoxStyle muted = BoxStyle(color: c.muted);
    final Widget? edited = row.edits == 0
        ? null
        : StyledBox.text(
            reactorText(OperateText.featureChanged, <String, Object?>{
              'count': row.edits,
            }),
            styles: <BoxStyle>[
              _small,
              BoxStyle(color: c.link),
            ],
          );
    return StyledBox(
      styles: <BoxStyle>[
        _corners,
        BoxStyle(background: c.row(0, odd: odd)),
      ],
      children: <Widget>[
        WorkRow(
          id: idOf(row),
          name: name,
          depth: 1,
          expanded: unfolds ? open : null,
          onTap: unfolds
              ? () => model.toggleOpen(row)
              : grant is Allowed
              ? () => model.toggle(row, !row.item.enabled).ignore()
              : null,
          content: StyledBox(
            tag: BoxTag.span,
            styles: <BoxStyle>[_names, if (phone) _wraps],
            children: <Widget>[
              StyledBox.text(
                name,
                styles: phone ? const <BoxStyle>[] : const <BoxStyle>[oneLine],
              ),
              if (row.tweak)
                StyledBox.text(
                  reactorText(OperateText.tweaksColumnTweak),
                  styles: <BoxStyle>[_small, muted],
                ),
              if (phone) ?edited,
              if (phone && row.moved) const MovedMark(),
            ],
          ),
          marks: <Widget>[
            if (row.moved && !phone) const MovedMark(),
            if (edited != null && !phone)
              edited
            else if (unfolds && !phone)
              StyledBox.text(
                countedText(
                  row.item.knobs.length,
                  OperateText.featureOneSetting,
                  OperateText.featureSettings,
                ),
                styles: <BoxStyle>[_small, muted],
              ),
          ],
          keepsTools: true,
          tools: <Widget>[
            if (does.isNotEmpty) RowTip(does, id: tip),
            Gated(
              grant: grant,
              label: name,
              builder: (bool enabled) => OnOff(
                label: name,
                value: row.item.enabled,
                describedBy: does.isEmpty ? null : tip,
                marksOff: true,
                onChanged: enabled
                    ? (bool on) => model.toggle(row, on).ignore()
                    : null,
              ),
            ),
          ],
        ),
        if (open)
          StyledBox(
            styles: const <BoxStyle>[_inset],
            children: <Widget>[_properties()],
          ),
      ],
    );
  }

  Widget _properties() {
    final ControlListController list = model.listOf(row);
    final String id = row.item.id;
    return WorkProperties(
      children: <Widget>[
        // By their place, since a feature may name two settings alike.
        for (final (int place, Knob knob) in row.item.knobs.indexed)
          SettingRow(
            knob,
            key: ValueKey<int>(place),
            id: '${row.key}-$place',
            grant: grant,
            edit: list.editOf(id, knob.key),
            server: list.serverValue(id, knob.key),
            onChanged: (Object? value) => model.stage(row, knob.key, value),
            onUndo: () => list.unstageKnob(id, knob.key),
          ),
      ],
    );
  }
}
