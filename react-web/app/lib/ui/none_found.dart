import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';

/// Takes the place of a list whose search or filter leaves nothing. It stands
/// where the list would begin, in every place.
class NoneFound extends StatelessWidget {
  const NoneFound(
    this.query, {
    this.title,
    required this.searchId,
    required this.clear,
    super.key,
  });

  /// Empty where a choice hides the rows and no text.
  final String query;

  /// Instead of "Nothing contains “{text}”".
  final String? title;

  /// The field or the choice that hides the rows.
  final String searchId;
  final void Function() clear;

  static const BoxStyle _place = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    width: Length.full,
    shrink: 0,
    padding: Insets.only(top: Length.px(40)),
  );

  @override
  Widget build(BuildContext context) {
    final PageWindow window = PageWindow.of(context);
    final String text = query.trim();
    return StyledBox(
      styles: const <BoxStyle>[_place],
      children: <Widget>[
        WorkEmpty(
          icon: ArcaneIcon.search,
          title:
              title ??
              reactorText(SharedText.searchNothing, <String, Object?>{
                'text': text,
              }),
          actions: <Widget>[
            Button.outline(
              label: reactorText(
                text.isEmpty ? SharedText.commonShowAll : SharedText.frameClear,
              ),
              onPressed: () {
                clear();
                // The button goes away with what it clears.
                window.focus(searchId);
              },
            ),
          ],
        ),
      ],
    );
  }
}

/// Takes the place of what the role of the person does not show.
class NotAllowed extends StatelessWidget {
  const NotAllowed(this.title, {super.key});

  final String title;

  @override
  Widget build(BuildContext context) =>
      WorkEmpty(icon: ArcaneIcon.lock, title: title);
}
