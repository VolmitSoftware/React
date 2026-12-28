import 'package:arcane_ui/arcane_ui.dart';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import 'part_theme.dart';

/// A switch that says its two states in the language of the page.
class OnOff extends StatelessWidget {
  const OnOff({
    required this.label,
    required this.value,
    required this.onChanged,
    this.id,
    this.describedBy,
    this.marksOff = false,
    super.key,
  });

  /// Its name for a screen reader. What a person sees stands beside it.
  final String label;
  final bool value;

  /// Null while it cannot be used.
  final ValueChanged<bool>? onChanged;
  final String? id;
  final String? describedBy;

  /// Among many others, most of which are on.
  final bool marksOff;

  @override
  Widget build(BuildContext context) {
    final ToggleSwitch toggle = ToggleSwitch(
      id: id,
      value: value,
      label: '',
      ariaLabel: label,
      describedBy: describedBy,
      color: marksOff ? ColorVariant.secondary : ColorVariant.primary,
      states: (
        reactorText(SharedText.switchOn),
        reactorText(SharedText.switchOff),
      ),
      onChanged: onChanged,
    );
    return marksOff ? PartTheme(PartLook.marksOff, child: toggle) : toggle;
  }
}
