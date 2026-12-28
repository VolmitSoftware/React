import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../ui/ui.dart';

/// A setting in words that saves on Enter and when the person leaves it.
/// Escape puts the saved text back.
class SavedField extends StatefulWidget {
  const SavedField({
    required this.id,
    required this.label,
    required this.value,
    required this.onSave,
    this.check,
    this.tip,
    super.key,
  });

  final String id;
  final String label;
  final String value;
  final ValueChanged<String> onSave;

  /// Why a text cannot be saved. It stays in the field then.
  final String? Function(String text)? check;

  /// See [FieldLine.tip].
  final String? tip;

  @override
  State<SavedField> createState() => _SavedFieldState();
}

class _SavedFieldState extends State<SavedField> {
  String? _draft;
  String? _problem;
  bool _focused = false;

  String get _tip => '${widget.id}-tip';

  @override
  void didUpdateWidget(SavedField oldWidget) {
    // Undo, or another tab. Neither takes a text from under the typing.
    if (oldWidget.value != widget.value && !_focused) _reset();
  }

  void _reset() {
    _draft = null;
    _problem = null;
  }

  void _save() {
    final String? draft = _draft;
    if (draft == null) return;
    final String? problem = widget.check?.call(draft);
    if (problem != null) {
      setState(() => _problem = problem);
      return;
    }
    setState(_reset);
    if (draft != widget.value) widget.onSave(draft);
  }

  bool _onKey(KeyPress press) {
    if (press.key != BoxKey.escape || _draft == null) return false;
    setState(_reset);
    return true;
  }

  @override
  Widget build(BuildContext context) => WorkProperty(
    label: widget.label,
    controlId: widget.id,
    problem: _problem,
    control: FieldLine(
      tip: widget.tip,
      tipId: _tip,
      child: WorkText(
        id: widget.id,
        value: _draft ?? widget.value,
        semantics: BoxSemantics(
          describedBy: (widget.tip ?? '').isEmpty ? null : _tip,
        ),
        onChanged: (String text) => setState(() {
          _draft = text;
          _problem = null;
        }),
        onSubmitted: (String _) => _save(),
        onFocus: (bool focused) {
          _focused = focused;
          if (!focused) _save();
        },
        onKey: _onKey,
      ),
    ),
  );
}
