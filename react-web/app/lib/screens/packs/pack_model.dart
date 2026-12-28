import 'dart:convert';

import 'package:arcane_ui/arcane_ui.dart' show CaretControl;

import '../../console.dart';
import '../../frame/place_view.dart';
import '../../host/react_host.dart';
import '../../localization/error_text.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/plugin_api_pack.dart';
import '../../routes/place.dart';
import '../../service/react_exceptions.dart';
import '../../state/grants.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/pack_drafts.dart';
import '../../state/edits.dart';
import '../../state/plugin_api_packs_controller.dart';
import '../../state/server_session.dart';
import '../../state/undo.dart';
import '../../ui/ui.dart';
import 'pack_text.dart';
import 'packs_model.dart';

/// What the main button does with the text.
enum PackGoal { install, save, second, replace }

/// What the server says about a text.
typedef PackVerdict = ({bool valid, String words});

/// The text of one API pack, or of a new one.
final class PackModel extends PlaceModel {
  PackModel(this.console, this.server);

  static const String fieldId = 'pack-text';

  final ReactConsole console;
  final ServerSession server;
  final CaretControl caret = CaretControl();

  bool _shown = false;
  bool _hears = false;
  String _pack = PacksPlace.newPack;
  bool _checks = false;
  bool _saves = false;

  /// The answer to the last check, for the text that it was about.
  String? _checked;
  PackVerdict? _verdict;

  /// The draft as it was last seen, and the one that somebody saved from
  /// elsewhere. The pack it became is found by its text.
  String? _draft;
  String? _sent;

  PackDrafts get _drafts => server.drafts;
  PluginApiPacksController get packs => server.packs;

  bool get isNew => _pack == PacksPlace.newPack;
  bool get refused => !roleAllows(roleOf(server), Need.administer);
  Grant get grant => grantFor(server, Need.administer);
  bool get checking => _checks;
  bool get saving => _saves;

  /// The name in the address.
  String get id => _pack;

  PluginApiPack? get pack => isNew ? null : _known(_pack);

  PluginApiPack? _known(String id) => packs.catalog?.packs
      .where((PluginApiPack pack) => pack.id == id)
      .firstOrNull;

  /// Neither the server nor this visit has it.
  bool get unknown =>
      !isNew && packs.hasValue && pack == null && !_drafts.has(_pack);

  /// Nothing can show before the server has sent the text.
  bool get waits => !isNew && !packs.hasValue && !_drafts.has(_pack);

  String get _saved => isNew ? packTemplate : pack?.rawContent ?? '';
  String get text => _drafts.textOf(_pack) ?? _saved;
  bool get changed => _drafts.has(_pack);

  String get title => isNew
      ? reactorText(OperateText.pluginApiNew)
      : switch (pack) {
          final PluginApiPack pack when pack.name.isNotEmpty => pack.name,
          _ => _pack,
        };

  /// The id that the text gives itself.
  String? get idInText => packIdIn(text);

  PackGoal get goal {
    final String? id = idInText;
    if (id != null && id != _pack && _known(id) != null) {
      return PackGoal.replace;
    }
    if (pack == null) return PackGoal.install;
    return id == null || id == _pack ? PackGoal.save : PackGoal.second;
  }

  /// What was found wrong or right with the text as it stands.
  PackVerdict? get verdict => switch (_drafts.errorOf(_pack)) {
    // Its own words name the reason, the sentence around them does not.
    ReactBadRequest(:final String message) => (valid: false, words: message),
    final Object error => (valid: false, words: fullReactorError(error)),
    null => _checked == text ? _verdict : null,
  };

  ({int line, int? column})? get problemPlace => switch (verdict) {
    (valid: false, words: final String words) => packProblemPlace(text, words),
    _ => null,
  };

  @override
  void open(PacksPlace place) {
    if (!_shown) {
      _shown = true;
      _drafts.addListener(_lookAtDraft);
      console.roles.addListener(_listen);
      console.live.watch(server.serverId).addListener(_listen);
    }
    final String next = place.pack ?? PacksPlace.newPack;
    if (next != _pack) {
      _pack = next;
      _checked = null;
      _sent = null;
    }
    _draft = _drafts.textOf(_pack);
    _listen();
    _tell();
  }

  @override
  void close() {
    if (!_shown) return;
    _shown = false;
    _drafts.removeListener(_lookAtDraft);
    console.roles.removeListener(_listen);
    console.live.watch(server.serverId).removeListener(_listen);
    if (_hears) packs.removeListener(_lookAtPacks);
    _hears = false;
  }

  void _listen() {
    if (_hears || refused) return;
    _hears = true;
    packs.addListener(_lookAtPacks);
    _tell();
  }

  void _lookAtDraft() {
    final String? now = _drafts.textOf(_pack);
    if (now != null) {
      _sent = null;
    } else if (_draft != null && !_saves) {
      _sent = _draft;
    }
    _draft = now;
    _tell();
  }

  void _lookAtPacks() {
    final String? sent = _sent;
    if (sent != null) {
      final PluginApiPack? became = switch (packIdIn(sent)) {
        final String id when id != _pack => _known(id),
        _ => null,
      };
      if (became != null && became.rawContent.trim() == sent.trim()) {
        _sent = null;
        _goTo(became.id);
        return;
      }
    }
    _tell();
  }

  void _tell() {
    if (disposed) return;
    notifyListeners();
  }

  void _goTo(String id) =>
      console.route.change(PacksPlace(server.serverId, pack: id));

  void write(String next) => _drafts.write(_pack, next, saved: _saved);

  /// Gives up what was typed here, and offers to take that back.
  void discard() {
    if (_saves || !changed) return;
    final Undo undo = _drafts.drop(_pack);
    _sent = null;
    console.messages.done(
      'pack ${server.serverId} $_pack',
      reactorText(SharedText.toastOneDiscarded),
      undo: undo,
    );
  }

  /// Asks the server about the text without saving it.
  Future<void> check() async {
    if (_checks || grant is! Allowed) return;
    final String text = this.text;
    _checks = true;
    _tell();
    PackVerdict verdict;
    try {
      final PluginApiValidationResult result = await packs.validate(text);
      verdict = (
        valid: result.valid,
        words: result.valid ? _valid(result.metricCount) : result.message,
      );
    } on Object catch (error) {
      verdict = (valid: false, words: fullReactorError(error));
    }
    _checks = false;
    _checked = text;
    _verdict = verdict;
    _tell();
    _showProblem();
  }

  static String _valid(int metrics) =>
      countedText(metrics, OperateText.packValidOne, OperateText.packValidMany);

  void _showProblem() {
    if (problemPlace case (:final int line, column: _)) caret.goTo(line);
  }

  /// Installs the text under the id that it gives itself.
  Future<void> save() async {
    if (_saves || !changed || grant is! Allowed) return;
    final PackGoal goal = this.goal;
    final String at = _pack;
    final String sent = text;
    final String id = packIdIn(sent) ?? at;
    if (goal == PackGoal.replace && !await _mayReplace(id)) return;
    _saves = true;
    _tell();
    final SaveResult result = await _drafts.save(
      at,
      replaces: goal == PackGoal.replace,
    );
    if (result.failed == 0) await packs.load();
    _saves = false;
    if (disposed) return;
    final Map<String, Object?> name = <String, Object?>{'pack': shortName(id)};
    final String message = 'pack ${server.serverId} $id';
    if (result.failed > 0) {
      _tell();
      if (_shown && at == _pack) {
        _showProblem();
      } else {
        console.messages.failed(
          message,
          reactorText(OperateText.packNotSaved, name),
          error: result.error,
        );
      }
      return;
    }
    console.messages.done(
      message,
      reactorText(
        goal == PackGoal.save || goal == PackGoal.replace
            ? OperateText.packSaved
            : OperateText.packInstalled,
        name,
      ),
    );
    if (!_shown || at != _pack) return;
    if (id != at) _goTo(id);
    if (_known(id) case final PluginApiPack pack) {
      _checked = pack.rawContent;
      _verdict = (valid: true, words: _valid(pack.metrics.length));
    }
    _tell();
  }

  Future<bool> _mayReplace(String id) => console.messages.ask(
    Question(
      reactorText(OperateText.packReplaceAsk, <String, Object?>{
        'pack': shortName(id),
        'server': shortName(server.label),
      }),
      action: reactorText(OperateText.packReplace, <String, Object?>{
        'pack': shortName(id),
      }),
      danger: true,
    ),
  );

  /// Puts the text of a file into the field.
  Future<void> openFile() async {
    try {
      final PickedText? file = await console.host.pickText(const <String>[
        '.toml',
        'text/plain',
      ]);
      if (file == null || disposed) return;
      write(file.text.replaceAll('\r\n', '\n'));
    } on Object {
      console.messages.failed(
        'pack file',
        reactorText(OperateText.packFileUnread),
      );
    }
  }

  void saveCopy() {
    final String name = switch (pack?.fileName) {
      final String file when file.isNotEmpty => file,
      _ => '${idInText ?? 'pack'}.toml',
    };
    console.saveFile(name, 'application/toml', utf8.encode(text)).ignore();
  }

  Future<void> delete() async {
    final String at = _pack;
    if (!await deletePack(console, server, at)) return;
    if (_shown && at == _pack) {
      console.route.change(PacksPlace(server.serverId));
    }
  }

  @override
  List<Watchable> get watches => grantSources(console, server);

  @override
  Object? get headerState => (
    _pack,
    title,
    goal,
    idInText,
    changed,
    _checks,
    _saves,
    pack != null,
    unknown || waits || refused,
    switch (grant) {
      Allowed() => null,
      Refused(:final String reason) => reason,
    },
  );

  @override
  void dispose() {
    close();
    super.dispose();
  }
}
