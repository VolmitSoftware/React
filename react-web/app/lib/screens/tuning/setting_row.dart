import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/error_text.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/knob.dart';
import '../../state/edits.dart';
import '../../state/grants.dart';
import '../../ui/ui.dart';
import 'knob_field.dart';

/// Stands on what is folded over an edit whose value has changed on the
/// server.
class MovedMark extends StatelessWidget {
  const MovedMark({super.key});

  static const BoxStyle _small = BoxStyle(
    fontSize: Length.rem(.75),
    whiteSpace: WhiteSpace.nowrap,
    shrink: 0,
  );

  @override
  Widget build(BuildContext context) => StyledBox.text(
    reactorText(OperateText.featureMoved),
    styles: <BoxStyle>[
      _small,
      BoxStyle(color: WorkColors.of(context).inkOf(WorkTone.warning)),
    ],
  );
}

/// One setting of a feature, a tweak or the configuration, with what has
/// become of its edit.
class SettingRow extends StatefulWidget {
  const SettingRow(
    this.knob, {
    required this.id,
    required this.grant,
    required this.edit,
    required this.server,
    required this.onChanged,
    required this.onUndo,
    super.key,
  });

  /// With the value that shows.
  final Knob knob;

  /// Of the control on the page.
  final String id;
  final Grant grant;

  /// Null while the server's value shows.
  final StagedEdit? edit;

  /// What the server has now.
  final Object? server;
  final ValueChanged<Object?> onChanged;

  /// Gives the edit up.
  final VoidCallback onUndo;

  @override
  State<SettingRow> createState() => _SettingRowState();
}

class _SettingRowState extends State<SettingRow> {
  String? _wrong;

  String get _tip => '${widget.id}-tip';

  @override
  Widget build(BuildContext context) {
    final Knob knob = widget.knob;
    final StagedEdit? edit = widget.edit;
    final String doc = knob.doc.trim();
    return WorkProperty(
      label: knob.label,
      controlId: widget.id,
      changed: edit != null,
      changedLabel: reactorText(OperateText.settingUnsaved),
      problem:
          _wrong ??
          switch (edit?.error) {
            final Object error => fullReactorError(error),
            null => null,
          },
      note: edit != null && edit.moved
          ? reactorText(OperateText.settingMoved, <String, Object?>{
              'value': knobWords(knob.type, widget.server),
            })
          : null,
      tools: <Widget>[
        if (edit != null && edit.moved)
          Button.outline(
            label: reactorText(OperateText.settingTake),
            onPressed: widget.onUndo,
          ),
      ],
      control: FieldLine(
        undo: '${reactorText(SharedText.frameUndo)} ${knob.label}',
        onUndo: edit == null ? null : widget.onUndo,
        tip: doc,
        tipId: _tip,
        width: switch (knob.type) {
          KnobType.intType || KnobType.doubleType => 150,
          KnobType.enumType => 240,
          KnobType.boolType || KnobType.stringType => null,
        },
        hugs: knob.type == KnobType.boolType,
        child: Gated(
          grant: widget.grant,
          label: knob.label,
          builder: (bool enabled) => KnobField(
            id: widget.id,
            label: knob.label,
            type: knob.type,
            value: knob.value,
            options: knob.options,
            enabled: enabled,
            describedBy: doc.isEmpty ? null : _tip,
            onChanged: widget.onChanged,
            onProblem: (String? problem) => setState(() => _wrong = problem),
          ),
        ),
      ),
    );
  }
}
