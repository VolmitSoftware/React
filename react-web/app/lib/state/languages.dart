import '../host/react_host.dart';
import '../localization/catalogs.dart';
import '../localization/reactor_locale.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import 'messages.dart';
import 'notifier.dart';

/// The language of the page. The old one stays until the texts of another
/// are there.
final class Languages extends Notifier {
  Languages(this._host, this._messages)
    : _manager = ReactorLocaleManager(
        initialLocale: reactorEnglishLocale,
        loader: ReactorCatalogs(
          files: _host.files,
          requests: _host.requests,
        ).load,
        storage: _host.kept,
      );

  final ReactHost _host;
  final Messages _messages;
  final ReactorLocaleManager _manager;
  String? _loading;

  ReactorLocaleDefinition get current =>
      reactorLocaleDefinition(_manager.locale);

  /// The code of the language whose texts are on their way.
  String? get loading => _loading;

  /// Before the first draw: the language kept from the last visit, else one
  /// that the browser asks for. English when its texts do not arrive.
  Future<void> start() async {
    await _manager.switchTo(_wanted);
  }

  String get _wanted => resolveInitialReactorLocale(
    storage: _host.kept,
    browserLocales: _host.languages,
    configuredLocale: configuredReactorLocale,
  );

  /// False when the texts did not arrive, which it has told the person then.
  Future<bool> choose(String code) async {
    if (code == current.code && _loading == null) return true;
    _loading = code;
    notifyListeners();
    final ReactorLocaleSwitchResult result = await _manager.switchTo(code);
    if (disposed || result.superseded) return false;
    _loading = null;
    notifyListeners();
    if (!result.applied) {
      _messages.failed(
        'language',
        reactorText(SharedText.languageLoadFailed, <String, Object?>{
          'language': reactorLocaleDefinition(code).nativeName,
        }),
      );
    }
    return result.applied;
  }

  /// Takes over what another tab has chosen.
  void reload() {
    final String wanted = _wanted;
    if (wanted != current.code) choose(wanted).ignore();
  }
}
