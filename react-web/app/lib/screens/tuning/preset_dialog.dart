import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../frame/place_view.dart';
import '../../localization/error_text.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/control_item.dart';
import '../../state/grants.dart';
import '../../ui/ui.dart';
import 'tuning_model.dart';

/// The presets of the plugin by their names there.
enum Preset {
  off,
  light,
  balanced,
  high;

  String get words => reactorText(switch (this) {
    off => OperateText.configEditorPresetOff,
    light => OperateText.configEditorPresetLight,
    balanced => OperateText.configEditorPresetBalanced,
    high => OperateText.configEditorPresetHigh,
  });

  /// Whether it switches its features on.
  bool get on => this != off;
}

/// Says what a preset changes, because the server cannot take it back: it
/// does not know which one was on before.
class PresetDialog extends StatefulWidget {
  const PresetDialog(
    this.model,
    this.preset, {
    required this.onClose,
    super.key,
  });

  final TuningModel model;
  final Preset preset;
  final VoidCallback onClose;

  @override
  State<PresetDialog> createState() => _PresetDialogState();
}

class _PresetDialogState extends State<PresetDialog> {
  bool _sends = false;
  Object? _error;

  Future<void> _apply() async {
    if (_sends) return;
    setState(() {
      _sends = true;
      _error = null;
    });
    final Object? error = await widget.model.apply(
      widget.preset.name,
      widget.preset.words,
    );
    if (!mounted) return;
    if (error == null) {
      widget.onClose();
      return;
    }
    setState(() {
      _sends = false;
      _error = error;
    });
  }

  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.baseline,
    columnGap: Length.px(12),
    padding: Insets.symmetric(vertical: Length.px(4)),
  );
  static const BoxStyle _name = BoxStyle(grow: 1, minWidth: Length.zero);
  static const BoxStyle _change = BoxStyle(
    shrink: 0,
    maxWidth: Length.percent(60),
    textAlign: TextAlign.end,
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final List<ControlItem> changes = <ControlItem>[
      for (final ControlItem item in widget.model.presetFeatures)
        if (item.enabled != widget.preset.on) item,
    ];
    final String? nothingToDo = changes.isEmpty
        ? reactorText(OperateText.presetNothing)
        : null;
    final Map<String, Object?> name = <String, Object?>{
      'preset': widget.preset.words,
    };
    return ArcaneDialog(
      isOpen: true,
      alert: true,
      maxWidth: 480,
      title: reactorText(OperateText.presetAsk, <String, Object?>{
        ...name,
        'server': widget.model.server.label,
      }),
      onClose: widget.onClose,
      showCloseButton: false,
      actions: <Widget>[
        Button.outline(
          label: reactorText(SharedText.commonCancel),
          onPressed: widget.onClose,
        ),
        GrantBuilder(
          server: widget.model.server,
          need: Need.administer,
          builder: (BuildContext context, Grant grant) => ActionButton(
            HeaderAction(
              reactorText(OperateText.presetApply, name),
              busy: _sends,
              reason: switch (grant) {
                Refused(:final String reason) => reason,
                // One that switches on also sets the view distance.
                Allowed() => widget.preset.on ? null : nothingToDo,
              },
              onPressed: _apply,
            ),
            main: true,
          ),
        ),
      ],
      child: StyledBox(
        styles: const <BoxStyle>[BoxStyle(width: Length.full)],
        children: <Widget>[
          if (nothingToDo != null)
            StyledBox.text(nothingToDo)
          else
            StyledBox(
              semantics: BoxSemantics(
                role: BoxRole.list,
                label: reactorText(SharedText.searchFeatures),
              ),
              children: <Widget>[
                for (final ControlItem item in changes)
                  StyledBox(
                    semantics: const BoxSemantics(role: BoxRole.listItem),
                    styles: const <BoxStyle>[_row],
                    children: <Widget>[
                      StyledBox.text(
                        item.name,
                        styles: const <BoxStyle>[_name],
                      ),
                      StyledBox.text(
                        reactorText(
                          widget.preset.on
                              ? OperateText.presetTurnsOn
                              : OperateText.presetTurnsOff,
                        ),
                        styles: const <BoxStyle>[_change],
                      ),
                    ],
                  ),
              ],
            ),
          if (widget.preset.on)
            StyledBox.text(
              reactorText(OperateText.presetDistance, name),
              styles: const <BoxStyle>[
                BoxStyle(
                  display: BoxDisplay.block,
                  padding: Insets.only(top: Length.px(10)),
                ),
              ],
            ),
          if (_error case final Object error)
            StyledBox.text(
              fullReactorError(error),
              semantics: const BoxSemantics(role: BoxRole.alert),
              styles: <BoxStyle>[
                BoxStyle(
                  display: BoxDisplay.block,
                  color: c.problem,
                  padding: const Insets.only(top: Length.px(10)),
                ),
              ],
            ),
        ],
      ),
    );
  }
}
