import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/plugin_api_pack.dart';
import '../../routes/place.dart';
import '../../service/react_exceptions.dart';
import '../../state/grants.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/plugin_api_packs_controller.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'pack_words.dart';

/// A pack of the server, or a file in its folder that it could not read.
final class PackRow {
  const PackRow.pack(PluginApiPack this.pack) : error = null;
  const PackRow.broken(PluginApiValidationError this.error) : pack = null;

  final PluginApiPack? pack;
  final PluginApiValidationError? error;

  String get key => switch (pack) {
    final PluginApiPack pack => pack.id,
    null => 'file ${error!.fileName}',
  };
  String get name => switch (pack) {
    final PluginApiPack pack => pack.name.isEmpty ? pack.id : pack.name,
    null => error!.fileName,
  };
  String get state => pack?.state ?? 'INVALID';
}

/// The API packs of a server.
final class PacksModel extends PlaceModel {
  PacksModel(this.console, this.server);

  final ReactConsole console;
  final ServerSession server;

  bool _shown = false;
  bool _hears = false;
  final Set<String> _open = <String>{};
  int _version = 0;

  PluginApiPacksController get packs => server.packs;

  /// Another number after each change of which packs show their metrics.
  int get version => _version;

  /// Null where the role may not read them. Without a role that the server
  /// has named, it is asked and decides.
  bool get refused => !roleAllows(roleOf(server), Need.administer) || _forbade;

  bool get _forbade =>
      _hears && !packs.hasValue && packs.error is ReactForbidden;

  Grant get grant => grantFor(server, Need.administer);

  /// Those with a problem first, then by name.
  List<PackRow> get rows {
    final PluginApiCatalog? catalog = _hears ? packs.catalog : null;
    if (catalog == null) return const <PackRow>[];
    int rank(PackRow row) => isTrouble(packTone(row.state)) ? 0 : 1;
    return <PackRow>[
      for (final PluginApiValidationError error in catalog.errors)
        PackRow.broken(error),
      for (final PluginApiPack pack in catalog.packs) PackRow.pack(pack),
    ]..sort((PackRow a, PackRow b) {
      final int by = rank(a).compareTo(rank(b));
      return by != 0
          ? by
          : a.name.toLowerCase().compareTo(b.name.toLowerCase());
    });
  }

  bool isOpen(PackRow row) => _open.contains(row.key);

  void setOpen(PackRow row, bool open) {
    open ? _open.add(row.key) : _open.remove(row.key);
    _tell();
  }

  @override
  void open(PacksPlace place) {
    if (!_shown) {
      _shown = true;
      console.roles.addListener(_listen);
      console.live.watch(server.serverId).addListener(_listen);
    }
    _listen();
    _tell();
  }

  @override
  void close() {
    if (!_shown) return;
    _shown = false;
    console.roles.removeListener(_listen);
    console.live.watch(server.serverId).removeListener(_listen);
    if (_hears) packs.removeListener(_tell);
    _hears = false;
  }

  /// A server is not asked for what the role may not read.
  void _listen() {
    if (_hears || !roleAllows(roleOf(server), Need.administer)) return;
    _hears = true;
    packs.addListener(_tell);
    _tell();
  }

  void _tell() {
    if (disposed) return;
    _version++;
    notifyListeners();
  }

  void openNew() =>
      console.route.go(PacksPlace(server.serverId, pack: PacksPlace.newPack));

  void copyFolder() => console
      .copy(
        serverFolder(packs.catalog?.folder ?? ''),
        name: reactorText(OperateText.pluginApiFolder),
      )
      .ignore();

  Future<void> delete(PluginApiPack pack) =>
      deletePack(console, server, pack.id);

  StaleMark? get stale => switch ((packs.hasValue, packs.error, packs.readAt)) {
    (true, final Object error, final DateTime at) when _hears => StaleMark(
      readAt: at,
      error: error,
      retry: () => packs.load().ignore(),
    ),
    _ => null,
  };

  @override
  List<Watchable> get watches => <Watchable>[
    server.drafts,
    server.identity,
    ...grantSources(console, server),
  ];

  @override
  Object? get headerState => (
    refused,
    _hears && packs.hasValue,
    rows.length,
    packTrouble(server),
    server.drafts.count,
    server.identity.modded,
    stale?.readAt,
    packs.loading,
    switch (grant) {
      Allowed() => null,
      Refused(:final String reason) => reason,
    },
  );
}

/// Asks, and deletes the pack [id]. True once it is gone.
Future<bool> deletePack(
  ReactConsole console,
  ServerSession server,
  String id,
) async {
  final Map<String, Object?> pack = <String, Object?>{'pack': shortName(id)};
  final bool sure = await console.messages.ask(
    Question(
      reactorText(OperateText.pluginApiConfirmDeleteTitle, <String, Object?>{
        ...pack,
        'server': shortName(server.label),
      }),
      action: reactorText(OperateText.pluginApiDelete),
      danger: true,
    ),
  );
  return sure && await _delete(console, server, id);
}

/// Says what came of it.
Future<bool> _delete(
  ReactConsole console,
  ServerSession server,
  String id,
) async {
  final Map<String, Object?> pack = <String, Object?>{'pack': shortName(id)};
  final String message = 'pack ${server.serverId} $id';
  final String failed = reactorText(OperateText.packNotDeleted, pack);
  if (grantFor(server, Need.administer) case Refused(:final String reason)) {
    console.messages.failed(message, failed, reason: reason);
    return false;
  }
  try {
    await server.packs.remove(id);
  } on Object catch (error) {
    console.messages.failed(
      message,
      failed,
      error: error,
      retry: MessageAction(
        reactorText(SharedText.frameTryAgain),
        () => _delete(console, server, id).ignore(),
      ),
    );
    return false;
  }
  server.drafts.drop(id);
  console.messages.done(message, reactorText(OperateText.packDeleted, pack));
  return true;
}
