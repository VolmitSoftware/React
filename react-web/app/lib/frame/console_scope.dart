import 'package:arcane_ui/arcane_ui.dart';

import '../console.dart';

/// Brings the console to the widgets. It never tells them of a change.
class ConsoleScope extends InheritedWidget {
  const ConsoleScope({required this.console, required super.child, super.key});

  final ReactConsole console;

  static ReactConsole of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<ConsoleScope>()!.console;

  @override
  bool updateShouldNotify(ConsoleScope oldWidget) =>
      !identical(console, oldWidget.console);
}
