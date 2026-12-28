import '../model/plugin_api_pack.dart';
import '../routes/place.dart';
import '../service/react_exceptions.dart';
import 'edits.dart';
import 'notifier.dart';
import 'plugin_api_packs_controller.dart';
import 'undo.dart';

final RegExp _idLine = RegExp(
  r'''^\s*id\s*=\s*["']([^"'\n]+)["']''',
  multiLine: true,
);

/// The id that the text of a pack gives itself. Null when it gives none.
String? packIdIn(String text) => _idLine.firstMatch(text)?.group(1);

/// The unsaved texts of the API packs of one server, each under the id of its
/// pack or [PacksPlace.newPack]. They stay until they are saved or dropped,
/// whatever place shows.
final class PackDrafts extends Notifier {
  PackDrafts(this._serverId, this._packs);

  final String _serverId;
  final PluginApiPacksController Function() _packs;
  final Map<String, String> _texts = <String, String>{};
  final Map<String, Object> _errors = <String, Object>{};

  /// The packs with an unsaved text.
  Iterable<String> get ids => _texts.keys;

  String? textOf(String pack) => _texts[pack];

  /// Why the last try to save it failed.
  Object? errorOf(String pack) => _errors[pack];

  bool has(String pack) => _texts.containsKey(pack);

  /// Keeps [text] while it differs from [saved], the text on the server or
  /// the template.
  void write(String pack, String text, {required String saved}) {
    _errors.remove(pack);
    if (text == saved) {
      if (_texts.remove(pack) == null) return;
    } else {
      _texts[pack] = text;
    }
    notifyListeners();
  }

  Undo drop(String pack) {
    _errors.remove(pack);
    final String? text = _texts.remove(pack);
    if (text != null) notifyListeners();
    return Undo(() {
      if (disposed || text == null || has(pack)) return;
      _texts[pack] = text;
      notifyListeners();
    });
  }

  int get count => _texts.length;

  /// Installs the text of one pack. One whose id belongs to another pack is
  /// refused unless [replaces]: a person has to say so.
  Future<SaveResult> save(String pack, {bool replaces = false}) async {
    final String? text = _texts[pack];
    if (text == null) return SaveResult.nothing;
    final PluginApiPacksController packs = _packs();
    try {
      final PluginApiValidationResult check = await packs.validate(text);
      if (!check.valid) throw ReactBadRequest(check.message);
      final bool taken =
          check.id != pack &&
          (packs.catalog?.packs.any((PluginApiPack p) => p.id == check.id) ??
              false);
      if (taken && !replaces) throw PackTaken(check.id);
      await packs.install(check.id, text);
      if (_texts[pack] == text) _texts.remove(pack);
      _errors.remove(pack);
      return const SaveResult(saved: 1, failed: 0);
    } on Object catch (error) {
      _errors[pack] = error;
      return SaveResult(saved: 0, failed: 1, error: error);
    } finally {
      if (!disposed) notifyListeners();
    }
  }

  /// Gives the texts to [next] and keeps none.
  void moveTo(PackDrafts next) {
    if (_texts.isEmpty) return;
    for (final MapEntry<String, String> text in _texts.entries) {
      next._texts.putIfAbsent(text.key, () => text.value);
    }
    _texts.clear();
    _errors.clear();
    next.notifyListeners();
  }

  /// Where a person finds the first of them.
  Place get place => PacksPlace(_serverId, pack: _texts.keys.firstOrNull);
}
