import 'dart:async';
import 'dart:convert';

import 'access.dart';
import 'arguments.dart';
import 'surface.dart';

const int messageLimit = 32 * 1024 * 1024;
const Duration callTime = Duration(minutes: 3);

/// One call of a tool, with arguments that fit its definition.
final class ToolCall {
  ToolCall._(this.tool, this.arguments, this._may);

  /// Without the prefix of the editor.
  final String tool;
  final Json arguments;
  final Refusal? Function() _may;
  final Completer<Never> _stop = Completer<Never>();

  String? text(String name) => arguments[name] as String?;
  int? whole(String name) => (arguments[name] as num?)?.toInt();
  num? number(String name) => arguments[name] as num?;
  bool flag(String name) => arguments[name] == true;
  List<Object?> list(String name) =>
      arguments[name] as List<Object?>? ?? const <Object?>[];

  /// Ends the call when it was cancelled or its grant is gone. Stands before every change that
  /// comes after an `await`.
  void check() {
    if (_stop.isCompleted) throw Refusal.late;
    if (_may() case final Refusal refusal) throw refusal;
  }

  void _cancel() {
    if (!_stop.isCompleted) _stop.completeError(Refusal.late, StackTrace.empty);
  }
}

typedef ToolAnswer = Future<Json> Function(ToolCall call);

/// Takes the calls of the program: checks them, lets one edit in at a time, and ends late ones.
final class ToolDesk {
  ToolDesk({
    required this.surface,
    required this.answer,
    required this.access,
    required this.typing,
    this.fault,
    this.limit = messageLimit,
  });

  final McpSurface surface;
  final ToolAnswer answer;
  final Access Function() access;
  final bool Function() typing;
  final void Function(Object error, StackTrace trace)? fault;
  final int limit;

  final Map<int, ToolCall> _open = <int, ToolCall>{};
  Future<void> _edits = Future<void>.value();

  void cancel(int id) => _open[id]?._cancel();

  void cancelAll() {
    for (final ToolCall call in _open.values) {
      call._cancel();
    }
  }

  /// `data` or `error` of the answer to the program.
  Future<Json> take(int id, String name, Json arguments) async {
    try {
      final McpTool? tool = surface.toolOf(name);
      if (tool == null) throw const Refusal('Unknown tool.');
      if (faultOf(tool.arguments, arguments) case final String wrong) {
        throw Refusal(wrong);
      }
      final ToolCall call = ToolCall._(
        tool.name,
        arguments,
        () => _missing(tool, arguments),
      )..check();
      _open[id] = call;
      final Timer end = Timer(callTime, call._cancel);
      try {
        final Json data = await Future.any(<Future<Json>>[
          call._stop.future,
          _run(tool, call),
        ]);
        _checkSize(data);
        return <String, Object?>{'data': data};
      } finally {
        end.cancel();
        _open.remove(id);
      }
    } on Refusal catch (refusal) {
      return <String, Object?>{'error': refusal.message};
    } on Object catch (error, trace) {
      fault?.call(error, trace);
      return const <String, Object?>{
        'error': 'The page failed at this call. Check the current revision before retrying.',
      };
    }
  }

  Refusal? _missing(McpTool tool, Json arguments) {
    final bool changes = tool.needsEdit(arguments);
    return switch (access()) {
      Access.off => Refusal.off,
      Access.read when changes => Refusal.readOnly,
      _ => changes && typing() ? Refusal.busy : null,
    };
  }

  Future<Json> _run(McpTool tool, ToolCall call) {
    if (!tool.edits) return answer(call);
    final Future<void> before = _edits;
    final Future<Json> run = before.then((_) {
      call.check();
      return answer(call);
    });
    // The next edit waits for this one or for its end by time, and always for the ones before it.
    final Future<void> end = Future.any(<Future<void>>[
      run.then<void>((_) {}, onError: (_) {}),
      call._stop.future.then<void>((_) {}, onError: (_) {}),
    ]);
    _edits = before.then((_) => end);
    return run;
  }

  void _checkSize(Json data) {
    final String text = jsonEncode(data);
    // A character has at most 3 bytes per code unit, so most answers need no second look.
    if (text.length * 3 > limit && utf8.encode(text).length > limit) {
      throw Refusal(
        'The answer has more than ${limit ~/ (1024 * 1024)} MiB. Ask for less.',
      );
    }
  }
}
