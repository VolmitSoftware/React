import 'dart:async';

import '../model/environment_info.dart';
import '../model/identity_info.dart';
import '../service/client_interfaces.dart';
import 'notifier.dart';

/// What a server runs. Until it answers, and on a server that does not say,
/// add-ons are plugins.
class ServerIdentity extends Notifier {
  ServerIdentity(this._client);

  final IReactClient _client;
  IdentityInfo? _info;
  String _version = '';
  Future<void>? _asked;
  bool _askedVersion = false;

  IdentityInfo? get info => _info;

  /// True on Fabric, Forge and NeoForge, where React says "mod".
  bool get modded => _info?.modded ?? false;

  /// True on a Velocity or BungeeCord proxy.
  bool get proxy => _info?.proxy ?? false;

  /// "Paper 26.4.1", or empty while the server has not said it.
  String get software => <String>[
    if (_info?.loader case final String loader when loader.isNotEmpty) loader,
    if (_version.isNotEmpty) _version,
  ].join(' ');

  /// Asks the server once; one that did not answer is asked again by the
  /// next call.
  Future<void> load() async {
    if (!disposed) await (_asked ??= _load());
  }

  Future<void> _load() async {
    try {
      final IdentityInfo info = await _client.identity();
      if (disposed) return;
      _info = info;
      notifyListeners();
    } on Object {
      _asked = null;
    }
  }

  static final RegExp _minecraft = RegExp(r'MC: ([0-9][^\s)]*)');

  /// Asks for the version too, which only the host facts name.
  void loadVersion() {
    final IReactClient client = _client;
    if (_askedVersion || disposed || client is! IEnvironmentClient) return;
    _askedVersion = true;
    unawaited(_loadVersion(client as IEnvironmentClient));
  }

  Future<void> _loadVersion(IEnvironmentClient client) async {
    try {
      final EnvironmentInfo host = await client.environment();
      if (disposed) return;
      final Map<String, Object?> server =
          host.sections['server'] ?? const <String, Object?>{};
      final Object? named = server['minecraft'] ?? server['version'];
      if (named is! String) return;
      _version = _minecraft.firstMatch(named)?.group(1) ?? named;
      notifyListeners();
    } on Object {
      _askedVersion = false;
    }
  }
}
