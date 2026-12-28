import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/error_text.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/action_descriptor.dart';
import '../../model/knob.dart';
import '../../state/grants.dart';
import '../../state/server_session.dart';
import '../../ui/action_button.dart';
import '../../ui/gate.dart';
import '../tuning/knob_field.dart';

/// Asks what an action needs to know. `ReactConsole.runAction` opens it.
class RunDialog extends StatefulWidget {
  const RunDialog(
    this.server,
    this.action, {
    required this.onClose,
    this.values = const <String, Object?>{},
    super.key,
  });

  final ServerSession server;
  final ActionDescriptor action;

  /// What the fields start with, for "Run again".
  final Map<String, Object?> values;
  final VoidCallback onClose;

  @override
  State<RunDialog> createState() => _RunDialogState();
}

class _RunDialogState extends State<RunDialog> {
  late final Map<String, Object?> _values = <String, Object?>{
    for (final ActionParam param in widget.action.params)
      param.key: widget.values.containsKey(param.key)
          ? widget.values[param.key]
          : param.defaultValue ??
                (param.type == KnobType.boolType ? false : null),
  };
  final Map<String, String> _wrong = <String, String>{};
  bool _sends = false;
  Object? _error;

  ActionDescriptor get _action => widget.action;

  bool _misses(ActionParam param) =>
      param.required && '${_values[param.key] ?? ''}'.trim().isEmpty;

  bool get _ready => _wrong.isEmpty && !_action.params.any(_misses);

  Future<void> _run() async {
    if (_sends || !_ready) return;
    setState(() {
      _sends = true;
      _error = null;
    });
    final Object? error = await ReactConsole.of(context).runs.run(
      widget.server,
      _action,
      // What was left empty is the server's to choose.
      values: <String, Object?>{
        for (final MapEntry<String, Object?> value in _values.entries)
          if (value.value != null) value.key: value.value,
      },
      quiet: true,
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

  static const BoxStyle _body = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(12),
  );
  static const BoxStyle _line = BoxStyle(margin: Insets.zero, leading: 1.45);

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final Map<String, Object?> names = <String, Object?>{
      'action': _action.name,
      'server': widget.server.label,
    };
    final String does = firstSentence(whatItDoes(_action.description));
    return ArcaneDialog(
      isOpen: true,
      maxWidth: 480,
      title: reactorText(
        _action.destructive
            ? OperateText.actionsConfirmRun
            : OperateText.runTitle,
        names,
      ),
      onClose: widget.onClose,
      closeLabel: reactorText(SharedText.frameClose),
      actions: <Widget>[
        Button.outline(
          label: reactorText(SharedText.commonCancel),
          onPressed: widget.onClose,
        ),
        GrantBuilder(
          server: widget.server,
          need: needOf(_action),
          builder: (BuildContext context, Grant grant) => ActionButton(
            HeaderAction(
              reactorText(SharedText.consoleRun),
              busy: _sends,
              danger: _action.destructive,
              reason: switch (grant) {
                Refused(:final String reason) => reason,
                Allowed() => null,
              },
              onPressed: _ready ? _run : null,
            ),
            main: true,
          ),
        ),
      ],
      child: StyledBox(
        styles: const <BoxStyle>[_body],
        children: <Widget>[
          if (does.isNotEmpty)
            StyledBox.text(
              does,
              tag: BoxTag.p,
              styles: <BoxStyle>[
                _line,
                BoxStyle(color: c.muted),
              ],
            ),
          if (_action.params.isNotEmpty)
            WorkProperties(
              children: <Widget>[
                for (final ActionParam param in _action.params) _field(param),
              ],
            ),
          if (_error case final Object error)
            StyledBox(
              semantics: const BoxSemantics(role: BoxRole.alert),
              styles: const <BoxStyle>[_line],
              children: <Widget>[
                StyledBox.text(
                  localizedReactorError(error),
                  tag: BoxTag.p,
                  styles: <BoxStyle>[
                    _line,
                    BoxStyle(color: c.problem),
                  ],
                ),
                if (serverWords(error) case final String words)
                  StyledBox.text(
                    words,
                    tag: BoxTag.p,
                    styles: <BoxStyle>[
                      _line,
                      BoxStyle(color: c.muted),
                    ],
                  ),
              ],
            ),
        ],
      ),
    );
  }

  Widget _field(ActionParam param) {
    final String id = 'run-${param.key}';
    return WorkProperty(
      key: ValueKey<String>(param.key),
      label: param.label,
      controlId: id,
      problem: _wrong[param.key],
      note: _misses(param) ? reactorText(OperateText.runRequired) : null,
      control: KnobField(
        id: id,
        label: param.label,
        type: param.type,
        options: param.options,
        value: _values[param.key],
        enabled: !_sends,
        required: false,
        onChanged: (Object? value) =>
            setState(() => _values[param.key] = value),
        onProblem: (String? problem) => setState(
          () => problem == null
              ? _wrong.remove(param.key)
              : _wrong[param.key] = problem,
        ),
      ),
    );
  }
}
