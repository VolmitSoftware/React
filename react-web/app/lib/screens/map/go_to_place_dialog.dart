import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/units.dart';
import 'map_model.dart';
import 'map_viewport.dart';

/// Takes a place by its numbers, in blocks or in chunks.
class GoToPlaceDialog extends StatefulWidget {
  const GoToPlaceDialog(this.model, {required this.onClose, super.key});

  final MapModel model;
  final VoidCallback onClose;

  @override
  State<GoToPlaceDialog> createState() => _GoToPlaceDialogState();
}

enum _Field { x, z, radius }

class _GoToPlaceDialogState extends State<GoToPlaceDialog> {
  bool _chunks = false;
  late final Map<_Field, double?> _values;
  final Map<_Field, String> _problems = <_Field, String>{};

  static const BoxStyle _form = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(10),
  );

  @override
  void initState() {
    final MapViewport? view = widget.model.plane.view;
    _values = <_Field, double?>{
      _Field.x: ((view?.x ?? 0) * 16).floorToDouble(),
      _Field.z: ((view?.z ?? 0) * 16).floorToDouble(),
      _Field.radius: (view?.radius ?? 8).roundToDouble(),
    };
  }

  bool get _ready =>
      _problems.isEmpty &&
      _Field.values.every((_Field field) => _values[field] != null);

  void _count(bool chunks) => setState(() {
    if (chunks == _chunks) return;
    _chunks = chunks;
    for (final _Field field in const <_Field>[_Field.x, _Field.z]) {
      final double? value = _values[field];
      if (value == null) continue;
      _values[field] = chunks ? (value / 16).floorToDouble() : value * 16;
    }
  });

  void _go() {
    if (!_ready) return;
    int chunk(_Field field) =>
        _chunks ? _values[field]!.toInt() : (_values[field]! / 16).floor();
    widget.model.show((
      x: chunk(_Field.x),
      z: chunk(_Field.z),
    ), radius: _values[_Field.radius]!.toInt());
    widget.onClose();
  }

  @override
  Widget build(BuildContext context) {
    final int reach = _chunks ? mapReach : mapReach * 16;
    return ArcaneDialog(
      isOpen: true,
      title: reactorText(CodeText.mapGoToPlace),
      closeLabel: reactorText(SharedText.frameClose),
      maxWidth: 380,
      onClose: widget.onClose,
      actions: <Widget>[
        Button.outline(
          label: reactorText(SharedText.commonCancel),
          onPressed: widget.onClose,
        ),
        Button(
          label: reactorText(SharedText.frameShow),
          disabled: !_ready,
          onPressed: _ready ? _go : null,
        ),
      ],
      child: StyledBox(
        styles: const <BoxStyle>[_form],
        onKey: (KeyPress press) {
          if (press.key != BoxKey.enter || !_ready) return false;
          _go();
          return true;
        },
        children: <Widget>[
          WorkProperties(
            children: <Widget>[
              WorkProperty(
                label: reactorText(CodeText.mapCountIn),
                controlId: 'go-unit',
                control: WorkChoice<bool>(
                  id: 'go-unit',
                  value: _chunks,
                  options: <WorkOption<bool>>[
                    WorkOption<bool>(false, reactorText(CodeText.mapBlocks)),
                    WorkOption<bool>(
                      true,
                      reactorText(SharedText.commonChunks),
                    ),
                  ],
                  onChanged: _count,
                ),
              ),
              _number(_Field.x, 'X', -reach, reach),
              _number(_Field.z, 'Z', -reach, reach),
              _number(
                _Field.radius,
                reactorText(CodeText.mapRadius),
                1,
                mapReach,
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _number(_Field field, String label, int least, int most) {
    final String id = 'go-${field.name}';
    return WorkProperty(
      label: label,
      controlId: id,
      problem: _problems[field],
      control: WorkNumber(
        // The field reads its value again when the numbers count otherwise.
        key: ValueKey<(bool, _Field)>((_chunks, field)),
        id: id,
        value: _values[field],
        min: least.toDouble(),
        max: most.toDouble(),
        whole: true,
        required: true,
        autofocus: field == _Field.x,
        words: (WorkNumberFault _, String? _, String? _) =>
            reactorText(CodeText.mapWholeNumber, <String, Object?>{
              'min': groupThousands(least),
              'max': groupThousands(most),
            }),
        onProblem: (String? problem) => setState(() {
          problem == null
              ? _problems.remove(field)
              : _problems[field] = problem;
        }),
        onChanged: (double? value) => setState(() => _values[field] = value),
      ),
    );
  }
}
