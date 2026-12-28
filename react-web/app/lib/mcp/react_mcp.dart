/// What a program on this computer may see and prepare.
library;

import 'dart:async';
import 'dart:convert';

import 'package:mcp_link/mcp_link.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../state/server_session.dart';
import 'code_tools.dart';
import 'place_tools.dart';
import 'settings_tools.dart';
import 'surface.dart';
import 'watch_tools.dart';

/// The access is off after every start, and goes off when the paired servers
/// change.
final class ReactMcp {
  ReactMcp(this._console) {
    _servers = _paired;
    _console.fleet.addListener(_onServers);
  }

  final ReactConsole _console;
  late final SettingsTools _settings = SettingsTools(_console);
  late final WatchTools _watch = WatchTools(_console);
  late final CodeTools _code = CodeTools(_console);
  late final PlaceTools _places = PlaceTools(_console, _watch, _code);
  late final McpLink link = McpLink(
    surface: reactSurface,
    answer: _answer,
    host: _console.host.link,
    fault: Zone.current.handleUncaughtError,
  );
  late Set<String> _servers;

  /// Without the servers that a proxy has brought: they come and go by
  /// themselves.
  Set<String> get _paired => <String>{
    for (final ServerSession server in _console.fleet.sessions)
      if (!server.credential.networkMember) server.key,
  };

  void _onServers() {
    final Set<String> now = _paired;
    if (now.length == _servers.length && now.containsAll(_servers)) return;
    _servers = now;
    _settings.forget();
    if (link.access != Access.off) link.choose(Access.off);
  }

  Future<Json> _answer(ToolCall call) async => switch (call.tool) {
    'project' => await _places.project(_settings.revision, link.access),
    'health' => await _watch.health(call),
    'metrics' => await _watch.metrics(call),
    'map' => await _watch.map(call),
    'plugins' => await _code.plugins(call),
    'profile' => await _code.profile(call),
    'log' => await _code.log(call),
    'catalog' => await _places.catalog(call),
    'search' => await _places.search(call),
    'views' => _places.views,
    'open' => await _places.open(call, () => _settings.revision),
    'list' => await _settings.list(call),
    'read' => await _settings.read(call),
    'schema' => await _settings.schema(call),
    'validate' => await _settings.validate(call),
    'edit' => await _settings.edit(call),
    'undo' => _settings.undo(call),
    'redo' => _settings.redo(call),
    _ => throw const Refusal('Unknown tool.'),
  };

  /// Saves the program with the key of this browser in it.
  Future<void> download() async {
    final String template;
    try {
      template = await _console.host.files.text(reactSurface.file);
    } on Object catch (error) {
      _console.messages.failed(
        'file',
        reactorText(SharedText.toastFileFailed, <String, Object?>{
          'name': reactSurface.file,
        }),
        error: error,
      );
      return;
    }
    await _console.saveFile(
      reactSurface.file,
      'text/javascript',
      utf8.encode(link.fileFrom(template)),
    );
  }

  void copy(String command) => _console.copy(command).ignore();

  void dispose() {
    _console.fleet.removeListener(_onServers);
    link.dispose();
  }
}
