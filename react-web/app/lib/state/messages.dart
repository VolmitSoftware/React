/// What the page says about something the person has just done, and the
/// questions it asks before. Both in one place, so that a test reads them.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/error_text.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import 'notifier.dart';
import 'undo.dart';

final class MessageAction {
  const MessageAction(this.label, this.run);

  final String label;
  final void Function() run;
}

/// Asked only before something that Undo cannot take back.
final class Question {
  const Question(
    this.title, {
    required this.action,
    this.line,
    this.danger = false,
  });

  final String title;

  /// One sentence, when the title does not say it all.
  final String? line;

  /// The word on the button.
  final String action;

  /// Something is lost.
  final bool danger;
}

/// Builds a dialog and gets what closes it.
typedef LayerBuilder = Widget Function(void Function() close);

/// [name] as a message holds it, in which a long one leaves room for the rest.
String shortName(String name) {
  const int most = 36;
  final String line = name.replaceAll(RegExp(r'\s+'), ' ');
  return line.length <= most
      ? line
      : '${String.fromCharCodes(line.runes.take(most - 1)).trimRight()}…';
}

class Messages {
  Messages() {
    toasts.addListener(_dropGone);
  }

  static const Duration _plain = Duration(seconds: 4);
  static const Duration _undoable = Duration(seconds: 10);
  static const Duration _failure = Duration(seconds: 8);

  /// Told when the button of a message was pressed, which goes with it.
  void Function()? onAction;

  final ToastManager toasts = ToastManager();
  final WorkQuestions questions = WorkQuestions();

  /// The dialog of a place that is open. One at a time.
  final Layer layer = Layer();

  /// What follows when the message with that id goes without its Undo.
  final Map<String, void Function()> _whenGone = <String, void Function()>{};

  void _dropGone() {
    if (_whenGone.isEmpty) return;
    final Set<String> shown = <String>{
      for (final ToastData toast in toasts.toasts) toast.id,
    };
    for (final String id in _whenGone.keys.toList()) {
      if (!shown.contains(id)) _whenGone.remove(id)?.call();
    }
  }

  /// Says that something worked, and in a [note] what did not. A message with
  /// the same [id] goes first.
  void done(
    String id,
    String text, {
    String? note,
    Undo? undo,
    MessageAction? action,
  }) {
    final MessageAction? offered = undo == null
        ? action
        : MessageAction(reactorText(SharedText.frameUndo), undo.run);
    _show(
      id,
      text,
      description: note,
      variant: ToastVariant.success,
      stays: offered == null ? _plain : _undoable,
      action: offered,
    );
    if (undo?.whenGone case final void Function() follows) {
      _whenGone[id] = follows;
    }
  }

  /// Says that something did not work, and why: an [error] of a server, or a
  /// [reason] in words. [retry] only when a second try does no harm.
  void failed(
    String id,
    String text, {
    Object? error,
    String? reason,
    MessageAction? retry,
  }) => _show(
    id,
    text,
    description: reason ?? (error == null ? null : fullReactorError(error)),
    variant: ToastVariant.error,
    stays: _failure,
    action: retry,
  );

  void _show(
    String id,
    String text, {
    required ToastVariant variant,
    required Duration stays,
    String? description,
    MessageAction? action,
  }) {
    toasts.dismiss(id);
    toasts.show(
      ToastData(
        id: id,
        message: description == null ? text : '',
        title: description == null ? null : text,
        description: description,
        variant: variant,
        duration: stays.inMilliseconds,
        action: action == null
            ? null
            : ToastAction(
                label: action.label,
                onPressed: () {
                  _whenGone.remove(id);
                  toasts.dismiss(id);
                  onAction?.call();
                  action.run();
                },
              ),
      ),
    );
  }

  /// True when the person agreed.
  Future<bool> ask(Question question) async =>
      await questions.ask(
        WorkQuestion(
          question.title,
          text: question.line,
          main: question.action,
          cancel: reactorText(SharedText.commonCancel),
          destructive: question.danger,
        ),
      ) ==
      WorkAnswer.main;

  void dispose() {
    _whenGone.clear();
    toasts.dispose();
    layer.dispose();
  }
}

/// Holds the dialog that a place has opened.
class Layer extends Notifier {
  LayerBuilder? _builder;

  LayerBuilder? get builder => _builder;

  void open(LayerBuilder builder) {
    _builder = builder;
    notifyListeners();
  }

  void close() {
    if (_builder == null || disposed) return;
    _builder = null;
    notifyListeners();
  }
}
