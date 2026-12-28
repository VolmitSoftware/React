import 'dart:async';

import '../model/plugin_api_pack.dart';
import '../model/server_revisions.dart';
import '../service/client_interfaces.dart';
import 'live_controller.dart';

/// Plugin API packs of one server. Refetches when the server bumps `packs`
/// (an install, a removal or a hotload of the packs folder).
class PluginApiPacksController extends LiveController {
  final IPluginApiPackClient _client;

  PluginApiCatalog? _catalog;

  PluginApiPacksController(
    IPluginApiPackClient client, {
    super.serverId,
    super.revisions,
    super.refetchDelay,
  }) : _client = client,
       super(kind: RevisionKind.packs);

  PluginApiCatalog? get catalog => _catalog;

  @override
  Future<void> fetch() async {
    final PluginApiCatalog fresh = await _client.pluginApiPacks();
    if (!disposed) _catalog = fresh;
  }

  Future<PluginApiValidationResult> validate(String content) async {
    ensureOpen();
    return _client.validatePluginApiPack(content);
  }

  Future<PluginApiPack> install(String id, String content) async {
    ensureOpen();
    final PluginApiPack pack = await _client.installPluginApiPack(id, content);
    unawaited(load());
    return pack;
  }

  Future<void> remove(String id) async {
    ensureOpen();
    final PluginApiCatalog next = await _client.removePluginApiPack(id);
    if (disposed) return;
    _catalog = next;
    notify();
  }
}
