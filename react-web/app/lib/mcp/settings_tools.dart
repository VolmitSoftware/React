/// Reads settings and prepares changes of them. The person saves.
library;

import 'dart:convert';

import 'package:crypto/crypto.dart';
import 'package:mcp_link/mcp_link.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/plugin_api_pack.dart';
import '../model/world_settings.dart';
import '../state/grants.dart';
import '../state/messages.dart';
import '../state/server_session.dart';
import '../state/undo.dart';
import 'servers.dart';
import 'settings_book.dart';
import 'surface.dart';

/// Unsaved values of one server, null where there was none.
typedef _Values = ({
  String server,
  Map<({String path, String key}), Object?> values,
});

final class SettingsTools {
  SettingsTools(this._console);

  static const Refusal _stale = Refusal(
    'Stale revision. Read the project again.',
  );
  static const Refusal _noStep = Refusal('No matching edit for this revision.');
  static const Refusal _saving = Refusal(
    'The page is saving changes. Try again in a moment.',
  );

  /// The message about the last edit.
  static const String _said = 'program edit';

  final ReactConsole _console;
  final EditSteps<_Values> _steps = EditSteps<_Values>();

  void forget() => _steps.clear();

  /// Names the unsaved changes of all servers: the same changes have the same
  /// revision, whoever made them.
  String get revision {
    final List<Object?> all = <Object?>[
      for (final ServerSession server in _console.fleet.sessions)
        for (final SettingsPage page in SettingsBook(server).changed)
          for (final Setting setting in page.settings)
            if (setting.changed)
              <Object?>[server.key, page.path, setting.key, setting.value],
    ];
    return '${sha256.convert(utf8.encode(jsonEncode(all)))}'.substring(0, 16);
  }

  Future<Json> list(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final List<SettingsPage> pages = await SettingsBook(server)
        .pages(call.text('kind')!);
    return <String, Object?>{
      'revision': revision,
      'server': serverJson(server),
      ...paged(<Json>[
        for (final SettingsPage page in pages) page.entry,
      ], call.arguments),
    };
  }

  Future<Json> read(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final SettingsPage page = await SettingsBook(server)
        .page(call.text('path')!);
    return <String, Object?>{
      'revision': revision,
      'server': serverJson(server),
      ...page.toJson(),
    };
  }

  Future<Json> schema(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final SettingsPage page = await SettingsBook(server)
        .page(call.text('path')!);
    return <String, Object?>{
      'path': page.path,
      'server': serverJson(server),
      'schema': <String, Object?>{
        r'$schema': 'https://json-schema.org/draft/2020-12/schema',
        'title': page.name,
        if (page.about.isNotEmpty) 'description': page.about,
        'type': 'object',
        'properties': <String, Object?>{
          for (final Setting setting in page.settings)
            setting.key: setting.schema,
        },
        'additionalProperties': false,
      },
    };
  }

  Future<Json> validate(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final List<SettingsPage> pages = SettingsBook(server).changed;
    final List<Json> changes = <Json>[];
    int wrong = 0;
    for (final SettingsPage page in pages) {
      final String? fault = switch (SettingsBook.kindOf(page.path)) {
        'worlds' => _contradiction(server, page, const <String, Object?>{}),
        _ => null,
      };
      if (fault != null) wrong += 1;
      for (final Setting setting in page.settings) {
        if (!setting.changed) continue;
        final PluginApiValidationResult? answer =
            SettingsBook.kindOf(page.path) == 'packs'
            ? await asked(() => server.packs.validate('${setting.value}'))
            : null;
        if (answer?.valid == false) wrong += 1;
        changes.add(<String, Object?>{
          'path': page.path,
          ...setting.toJson(),
          'problem': ?fault,
          if (answer != null) ...<String, Object?>{
            'valid': answer.valid,
            'message': answer.message,
            if (answer.valid) 'id': answer.id,
            if (answer.valid) 'metrics': answer.metricCount,
          },
        });
      }
    }
    final Grant grant = _maySave(server);
    return <String, Object?>{
      'revision': revision,
      'server': serverJson(server),
      'changes': changes,
      'problems': wrong,
      'personCanSave': changes.isNotEmpty && wrong == 0 && grant is Allowed,
      if (grant case Refused(:final String reason)) 'reason': reason,
    };
  }

  Grant _maySave(ServerSession server) => server.drafts.count > 0
      ? grantFor(server, Need.administer)
      : _console.maySave(server);

  Future<Json> edit(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final SettingsBook book = SettingsBook(server);
    final List<Json> wanted = <Json>[
      for (final Object? each in call.list('changes')) each! as Json,
    ];
    final Map<String, SettingsPage> pages = <String, SettingsPage>{};
    for (final Json change in wanted) {
      final String path = change['path']! as String;
      needs(server, SettingsBook.needOf(path));
      pages[path] ??= await book.page(path);
    }
    call.check();
    if (server.edits.saving) throw _saving;
    final String from = revision;
    if (call.text('revision') != from) throw _stale;

    final Map<({String path, String key}), Object?> before =
        <({String path, String key}), Object?>{};
    final Map<({String path, String key}), Object?> after =
        <({String path, String key}), Object?>{};
    final List<Json> report = <Json>[];
    for (final Json change in wanted) {
      final String path = change['path']! as String;
      final Setting setting = pages[path]!.setting(change['key']! as String);
      final ({String path, String key}) at = (path: path, key: setting.key);
      final String name = '$path ${setting.key}';
      if (before.containsKey(at)) throw Refusal('$name stands twice.');
      final bool resets = change['reset'] == true;
      if (resets == change.containsKey('value')) {
        throw Refusal('$name needs either value or reset.');
      }
      final Object? next = resets ? null : setting.read(change['value'], name);
      if (SettingsBook.kindOf(path) == 'worlds' && next is num && next < 0) {
        throw Refusal('$name is 0 or more.');
      }
      before[at] = setting.changed ? setting.value : null;
      // The value of the server is no change of it.
      after[at] = next == setting.server ? null : next;
      report.add(<String, Object?>{
        'path': path,
        'key': setting.key,
        'before': setting.value,
        'after': after[at] ?? setting.server,
        'server': setting.server,
      });
    }
    for (final SettingsPage page in pages.values) {
      if (SettingsBook.kindOf(page.path) != 'worlds') continue;
      final String? fault = _contradiction(server, page, <String, Object?>{
        for (final Setting setting in page.settings)
          if (after.containsKey((path: page.path, key: setting.key)))
            setting.key:
                after[(path: page.path, key: setting.key)] ?? setting.server,
      });
      if (fault != null) throw Refusal(fault);
    }
    if (!call.flag('dryRun')) _stage(server, before, after, from);
    return <String, Object?>{
      'revision': revision,
      'server': serverJson(server),
      if (call.flag('dryRun')) 'dryRun': true,
      'changes': report,
      'unsaved': _console.pending.countOf(server.serverId),
    };
  }

  void _stage(
    ServerSession server,
    Map<({String path, String key}), Object?> before,
    Map<({String path, String key}), Object?> after,
    String from,
  ) {
    _put(server, after);
    final String to = revision;
    if (to == from) return;
    _steps.add(
      (server: server.key, values: before),
      (server: server.key, values: after),
      from: from,
      to: to,
    );
    _tell(server, before, after, to);
  }

  /// What is wrong with the limits of the world of [page] once [next] stands
  /// over them.
  static String? _contradiction(
    ServerSession server,
    SettingsPage page,
    Json next,
  ) {
    final WorldSettings world = server.worlds.worlds.firstWhere(
      (WorldSettings each) => each.name == page.name,
    );
    double limit(WorldLimit each) =>
        (next[each.name] as num?)?.toDouble() ?? each.of(world);
    final LimitFault? fault = world
        .copyWith(
          budgetMs: limit(WorldLimit.budget),
          panicMs: limit(WorldLimit.panic),
          releaseMs: limit(WorldLimit.release),
        )
        .fault;
    return switch (fault) {
      null => null,
      (limit: WorldLimit.panic, :final double budget) =>
        '${page.path} panic has to be above budget, ${rounded(budget)} ms.',
      (:final double budget, limit: _) =>
        '${page.path} release has to be below budget, ${rounded(budget)} ms.',
    };
  }

  static void _put(
    ServerSession server,
    Map<({String path, String key}), Object?> values,
  ) {
    final SettingsBook book = SettingsBook(server);
    values.forEach((({String path, String key}) at, Object? value) {
      value == null
          ? book.unstage(at.path, at.key)
          : book.stage(at.path, at.key, value);
    });
  }

  /// The person sees what a program has prepared, and can take it back.
  void _tell(
    ServerSession server,
    Map<({String path, String key}), Object?> before,
    Map<({String path, String key}), Object?> after,
    String to,
  ) {
    final String name = shortName(server.label);
    _console.messages.done(
      _said,
      after.length == 1
          ? reactorText(SharedText.toastOneByProgram, <String, Object?>{
              'server': name,
            })
          : reactorText(SharedText.toastByProgram, <String, Object?>{
              'count': after.length,
              'server': name,
            }),
      undo: Undo(() => _takeBack(server, before, after, to)),
    );
  }

  /// Leaves alone what somebody has changed since.
  void _takeBack(
    ServerSession server,
    Map<({String path, String key}), Object?> before,
    Map<({String path, String key}), Object?> after,
    String to,
  ) {
    if (server.disposed) return;
    if (revision == to && _steps.back(to) != null) return _put(server, before);
    final Map<({String path, String key}), Object?> now =
        <({String path, String key}), Object?>{
          for (final SettingsPage page in SettingsBook(server).changed)
            for (final Setting setting in page.settings)
              if (setting.changed)
                (path: page.path, key: setting.key): setting.value,
        };
    _put(server, <({String path, String key}), Object?>{
      for (final ({String path, String key}) at in after.keys)
        if (now[at] == after[at]) at: before[at],
    });
  }

  Json undo(ToolCall call) {
    _ready(call);
    final _Values step = _steps.back(call.text('revision')!) ?? (throw _noStep);
    final Json answer = _again(step);
    _console.messages.toasts.dismiss(_said);
    return answer;
  }

  Json redo(ToolCall call) {
    _ready(call);
    return _again(_steps.forth(call.text('revision')!) ?? (throw _noStep));
  }

  void _ready(ToolCall call) {
    if (_console.fleet.sessions.any(
      (ServerSession each) => each.edits.saving,
    )) {
      throw _saving;
    }
    if (call.text('revision') != revision) throw _stale;
  }

  Json _again(_Values step) {
    final ServerSession server = _console.fleet.sessions.firstWhere(
      (ServerSession each) => each.key == step.server,
      orElse: () => throw _noStep,
    );
    _put(server, step.values);
    final Map<String, SettingsPage> pages = <String, SettingsPage>{
      for (final String kind in settingKinds)
        if (step.values.keys.any(
          (({String path, String key}) at) =>
              SettingsBook.kindOf(at.path) == kind,
        ))
          for (final SettingsPage page in SettingsBook(server).known(kind))
            page.path: page,
    };
    return <String, Object?>{
      'revision': revision,
      'server': serverJson(server),
      'changes': <Json>[
        for (final ({String path, String key}) at in step.values.keys)
          <String, Object?>{
            'path': at.path,
            'key': at.key,
            'after': pages[at.path]?.setting(at.key).value,
          },
      ],
      'unsaved': _console.pending.countOf(server.serverId),
    };
  }
}
