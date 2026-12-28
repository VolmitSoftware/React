import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_locale.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../model/knob.dart';
import '../../ui/on_off.dart';
import '../../ui/reading.dart';

/// The control for one value of a setting or of an action, by its kind.
class KnobField extends StatelessWidget {
  const KnobField({
    required this.label,
    required this.type,
    required this.value,
    required this.onChanged,
    this.options = const <String>[],
    this.id,
    this.enabled = true,
    this.required = true,
    this.onProblem,
    this.describedBy,
    super.key,
  });

  final String label;
  final KnobType type;
  final Object? value;
  final List<String> options;
  final String? id;
  final bool enabled;

  /// Whether an empty number is a mistake.
  final bool required;
  final ValueChanged<Object?> onChanged;

  /// Hears why the text in the field is no value, and null once it is one.
  final ValueChanged<String?>? onProblem;

  /// The id of what says more about it.
  final String? describedBy;

  static const BoxStyle _start = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    minHeight: Length.px(WorkSize.row),
  );
  static final BoxStyle _fixed = const BoxStyle(fontSize: Length.rem(.75))
      .under(oneLine);

  @override
  Widget build(BuildContext context) {
    final Object? value = this.value;
    if (value is Iterable<Object?> || value is Map<Object?, Object?>) {
      // A list in the file is no text that could be sent back.
      return StyledBox.text(
        '$value',
        title: '$value',
        styles: <BoxStyle>[_fixed],
      );
    }
    return switch (type) {
      KnobType.boolType => StyledBox(
        styles: const <BoxStyle>[_start],
        children: <Widget>[
          OnOff(
            id: id,
            label: label,
            value: value == true,
            describedBy: describedBy,
            onChanged: enabled ? onChanged : null,
          ),
        ],
      ),
      KnobType.enumType => _select('${value ?? ''}'),
      // The field itself takes no description, so the box around it has it.
      KnobType.intType || KnobType.doubleType => StyledBox(
        semantics: describedBy == null
            ? const BoxSemantics()
            : BoxSemantics(
                role: BoxRole.group,
                label: label,
                describedBy: describedBy,
              ),
        children: <Widget>[
          WorkNumber(
            id: id,
            label: label,
            value: _number(value),
            whole: type == KnobType.intType,
            required: required,
            live: true,
            disabled: !enabled,
            words: numberWords(whole: type == KnobType.intType),
            onProblem: onProblem,
            onChanged: (double? next) => onChanged(
              type == KnobType.intType ? next?.toInt() : _shortest(next),
            ),
          ),
        ],
      ),
      KnobType.stringType => WorkText(
        id: id,
        label: label,
        value: '${value ?? ''}',
        disabled: !enabled,
        semantics: BoxSemantics(describedBy: describedBy),
        onChanged: onChanged,
      ),
    };
  }

  Widget _select(String chosen) => ArcaneSelect(
    id: id,
    ariaLabel: label,
    value: chosen,
    disabled: !enabled,
    describedBy: describedBy,
    onChanged: onChanged,
    options: <ArcaneSelectOption>[
      for (final String option in <String>{
        ...options,
        if (chosen.isNotEmpty) chosen,
      })
        ArcaneSelectOption(label: optionWords(option), value: option),
    ],
  );

  static double? _number(Object? value) => switch (value) {
    final num number => number.toDouble(),
    null => null,
    _ => double.tryParse('$value'),
  };

  /// 35 and not 35.0, as the server writes it.
  static num? _shortest(double? value) =>
      value != null &&
          value == value.truncateToDouble() &&
          value.abs() < 1 << 53
      ? value.toInt()
      : value;
}

/// What a [WorkNumber] says about a text that is no value for it.
WorkNumberWords numberWords({required bool whole}) =>
    (WorkNumberFault fault, String? min, String? _) => switch (fault) {
      WorkNumberFault.range => reactorText(
        OperateText.numberLeast,
        <String, Object?>{'value': min ?? '0'},
      ),
      _ => reactorText(whole ? OperateText.numberWhole : OperateText.numberAny),
    };

final RegExp _constant = RegExp(r'^[A-Z][A-Z0-9]*(_[A-Z0-9]+)*$');

/// A value of an enumeration in words: "Oldest first" for `OLDEST_FIRST`, a
/// language by its own name. Anything else stays as the server writes it.
String optionWords(String option) {
  for (final ReactorLocaleDefinition language in reactorLocales) {
    if (language.code == option) return language.nativeName;
  }
  if (option.length < 4 || !_constant.hasMatch(option)) return option;
  final String words = option.replaceAll('_', ' ').toLowerCase();
  return words[0].toUpperCase() + words.substring(1);
}

/// [value] as a row says it, such as after "Changed on server to".
String knobWords(KnobType type, Object? value) => switch (value) {
  true => reactorText(OperateText.settingOn),
  false => reactorText(OperateText.settingOff),
  null => reactorText(OperateText.settingNone),
  _ when type == KnobType.enumType => optionWords('$value'),
  final double number => WorkNumber.write(number),
  '' => reactorText(OperateText.settingNone),
  _ => '$value',
};
