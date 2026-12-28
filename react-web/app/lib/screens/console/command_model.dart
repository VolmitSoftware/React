import '../../localization/error_text.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../service/client_interfaces.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';

/// The command that a person writes, and those they have sent in this visit.
final class CommandModel extends Notifier {
  CommandModel(this.server);

  static const int _kept = 100;

  final ServerSession server;
  final List<String> _sent = <String>[];
  String _text = '';
  String? _problem;
  bool _sending = false;

  /// Which of the sent ones stands in the field.
  int? _at;
  String _draft = '';

  String get text => _text;
  bool get sending => _sending;

  /// Why the last one did not run.
  String? get problem => _problem;

  void write(String text) {
    if (text == _text) return;
    _text = text;
    _at = null;
    _problem = null;
    notifyListeners();
  }

  /// Puts the command before in the field, or the one after with 1. Past the
  /// last one waits what was being written. False when there is none.
  bool walk(int by) {
    final int to = (_at ?? _sent.length) + by;
    if (to < 0 || to > _sent.length) return false;
    if (_at == null) _draft = _text;
    _at = to == _sent.length ? null : to;
    _text = _at == null ? _draft : _sent[to];
    _problem = null;
    notifyListeners();
    return true;
  }

  Future<void> send() async {
    final String written = _text;
    final String command = _plain(written);
    if (command.isEmpty || _sending) return;
    _sending = true;
    _problem = null;
    notifyListeners();
    String? problem;
    try {
      final bool taken = await server
          .clientAs<IConsoleClient>()!
          .executeConsole(command);
      if (!taken) problem = reactorText(OperateText.consoleRejected);
    } on Object catch (error) {
      problem = fullReactorError(error);
    }
    if (disposed) return;
    _sending = false;
    _problem = problem;
    if (problem == null) {
      if (_sent.isEmpty || _sent.last != command) _sent.add(command);
      if (_sent.length > _kept) _sent.removeAt(0);
      _at = null;
      _draft = '';
      if (_text == written) _text = '';
    }
    notifyListeners();
  }

  /// The console takes commands without the slash that players write.
  static String _plain(String text) {
    final String command = text.trim();
    return command.startsWith('/') ? command.substring(1).trim() : command;
  }
}
