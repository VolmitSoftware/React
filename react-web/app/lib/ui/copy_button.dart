import 'package:arcane_ui/arcane_ui.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';

/// Copies [text], and says so in a toast.
class CopyButton extends StatelessWidget {
  const CopyButton(this.text, {this.name, super.key});

  final String text;

  /// What the text is, such as "Address". Without it the text names itself.
  final String? name;

  @override
  Widget build(BuildContext context) => IconButton(
    icon: ArcaneIcon.copy(size: IconSize.sm),
    size: ButtonSize.iconSm,
    tooltip: reactorText(SharedText.frameCopy, <String, Object?>{
      'text': name ?? text,
    }),
    onPressed: () => ReactConsole.of(context).copy(text, name: name),
  );
}
