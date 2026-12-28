/// Everything on one server that can be set, under one kind of address. It
/// stages values and gives edits up; it has no way to send them.
library;

import 'package:mcp_link/mcp_link.dart';

import '../localization/error_text.dart';
import '../model/config_tree.dart';
import '../model/control_item.dart';
import '../model/knob.dart';
import '../model/plugin_api_pack.dart';
import '../model/server_revisions.dart';
import '../model/world_settings.dart';
import '../routes/place.dart';
import '../screens/packs/pack_text.dart';
import '../service/client_interfaces.dart';
import '../state/control_list_controller.dart';
import '../state/edits.dart';
import '../state/grants.dart';
import '../state/server_session.dart';
import 'servers.dart';

/// One value of a page of settings.
final class Setting {
  const Setting({
    required this.key,
    required this.label,
    required this.type,
    required this.value,
    required this.server,
    this.about = '',
    this.options = const <String>[],
    this.changed = false,
    this.moved = false,
    this.error,
  });

  final String key;
  final String label;
  final KnobType type;

  /// What the page shows, and what the server has.
  final Object? value;
  final Object? server;
  final String about;
  final List<String> options;

  /// Whether an unsaved change stands over the value of the server.
  final bool changed;

  /// The server has changed it since the edit began.
  final bool moved;

  /// Why the last try to save it failed.
  final Object? error;

  static final RegExp _secret = RegExp(
    r'(secret|password|passwd|token|credential|(^|[._-])(api|private)?_?key)$',
    caseSensitive: false,
  );

  bool get secret => _secret.hasMatch(key.split('.').last);

  bool get editable =>
      !secret &&
      server is! Iterable<Object?> &&
      server is! Map<Object?, Object?>;

  Json toJson() => <String, Object?>{
    'key': key,
    'name': label,
    'type': type.wire,
    if (secret) 'secret': true else 'value': value,
    if (options.isNotEmpty) 'options': options,
    if (!editable && !secret) 'editable': false,
    if (changed) 'server': server,
    if (moved) 'changedOnServer': true,
    if (error case final Object error) 'notSaved': fullReactorError(error),
    if (about.trim().isNotEmpty) 'about': about.trim(),
  };

  Json get schema => <String, Object?>{
    'title': label,
    ...switch (type) {
      KnobType.boolType => const <String, Object?>{'type': 'boolean'},
      KnobType.intType => const <String, Object?>{'type': 'integer'},
      KnobType.doubleType => const <String, Object?>{'type': 'number'},
      KnobType.stringType => const <String, Object?>{'type': 'string'},
      KnobType.enumType => <String, Object?>{'type': 'string', 'enum': options},
    },
    if (about.trim().isNotEmpty) 'description': about.trim(),
    if (!editable) 'readOnly': true,
  };

  /// [given] as this setting takes it, or a refusal that says what fits.
  Object read(Object? given, String at) {
    if (secret) throw Refusal('$at is a secret. The person sets it.');
    if (!editable) throw Refusal('$at is a list. The person edits the file.');
    return switch (type) {
      KnobType.boolType when given is bool => given,
      KnobType.intType
          when given is num &&
              given.isFinite &&
              given == given.truncateToDouble() =>
        given.toInt(),
      KnobType.doubleType when given is num && given.isFinite => given,
      KnobType.enumType when options.contains(given) => given!,
      KnobType.stringType when given is String => given,
      _ => throw Refusal(switch (type) {
        KnobType.boolType => '$at is true or false.',
        KnobType.intType => '$at is a whole number.',
        KnobType.doubleType => '$at is a number.',
        KnobType.stringType => '$at is a text.',
        KnobType.enumType => '$at is one of ${options.join(', ')}.',
      }),
    };
  }
}

/// A feature, a tweak, a world, a section of the configuration or an API pack.
final class SettingsPage {
  const SettingsPage({
    required this.path,
    required this.name,
    required this.settings,
    this.about = '',
    this.facts = const <String, Object?>{},
  });

  final String path;
  final String name;
  final String about;
  final Json facts;
  final List<Setting> settings;

  int get changes => settings.where((Setting each) => each.changed).length;

  Setting setting(String key) =>
      settings.where((Setting each) => each.key == key).firstOrNull ??
      (throw Refusal(
        key == 'enabled'
            ? 'The person switches $name in Tuning. A switch takes effect at '
                  'once.'
            : 'There is no setting $key at $path. It has '
                  '${settings.map((Setting each) => each.key).join(', ')}.',
      ));

  Json get entry => <String, Object?>{
    'path': path,
    'name': name,
    ...facts,
    if (about.trim().isNotEmpty) 'about': shortened(about),
    'settings': settings.length,
    if (changes > 0) 'unsaved': changes,
  };

  Json toJson() => <String, Object?>{
    ...entry,
    if (about.trim().isNotEmpty) 'about': about.trim(),
    'settings': <Json>[for (final Setting each in settings) each.toJson()],
  };
}

final class SettingsBook {
  const SettingsBook(this.session);

  /// The key of the text of a pack.
  static const String text = 'text';

  static const String _config = 'config/';
  static const String _packs = 'packs/';

  final ServerSession session;

  static String kindOf(String path) => path.split('/').first;

  static Need needOf(String path) => switch (kindOf(path)) {
    'config' || 'packs' => Need.administer,
    _ => Need.operate,
  };

  /// Every page of [kind], read from the server when nobody has done so yet.
  Future<List<SettingsPage>> pages(String kind) async {
    await noProxy(session, 'settings');
    switch (kind) {
      case 'features' || 'tweaks':
        able<IControlClient>(session, 'features');
        await loaded(_list(kind));
      case 'worlds':
        able<IControlClient>(session, 'worlds');
        await loaded(session.worlds);
      case 'config':
        able<IConfigClient>(session, 'its configuration');
        await loaded(session.config);
      case 'packs':
        able<IPluginApiPackClient>(session, 'API packs');
        needs(session, Need.administer);
        await loaded(session.packs);
      default:
        throw Refusal(
          '$kind is no kind of settings. Take a path from react_list.',
        );
    }
    return known(kind);
  }

  Future<SettingsPage> page(String path) async {
    final List<SettingsPage> all = await pages(kindOf(path));
    return all.where((SettingsPage each) => each.path == path).firstOrNull ??
        (throw Refusal(
          'There is nothing at $path on ${session.label}. Take a path from '
          'react_list.',
        ));
  }

  /// What was read already.
  List<SettingsPage> known(String kind) => switch (kind) {
    'features' || 'tweaks' => <SettingsPage>[
      for (final ControlItem item in _list(kind).items) _control(kind, item),
    ],
    'worlds' => <SettingsPage>[
      for (final WorldSettings world in session.worlds.worlds) _world(world),
    ],
    'config' => <SettingsPage>[
      for (final ConfigSection section in session.config.tree.sections)
        _section(section),
    ],
    'packs' => <SettingsPage>[
      for (final PluginApiPack pack in _installed) _pack(pack),
      for (final String id in session.drafts.ids)
        if (id != PacksPlace.newPack &&
            _installed.every((PluginApiPack pack) => pack.id != id))
          _gonePack(id),
      _newPack(),
    ],
    _ => const <SettingsPage>[],
  };

  List<PluginApiPack> get _installed =>
      session.packs.catalog?.packs ?? const <PluginApiPack>[];

  /// The pages with unsaved changes. Nothing is read for it.
  List<SettingsPage> get changed => <SettingsPage>[
    for (final RevisionKind kind in const <RevisionKind>[
      RevisionKind.features,
      RevisionKind.tweaks,
      RevisionKind.worlds,
      RevisionKind.config,
    ])
      if (session.edits.countOf(kind) > 0)
        ...known(kind.name).where((SettingsPage page) => page.changes > 0),
    if (session.drafts.count > 0)
      ...known('packs').where((SettingsPage page) => page.changes > 0),
  ];

  ControlListController _list(String kind) =>
      kind == 'tweaks' ? session.tweaks : session.features;

  SettingsPage _control(String kind, ControlItem item) {
    final ControlListController list = _list(kind);
    return SettingsPage(
      path: '$kind/${item.id}',
      name: item.name,
      about: item.description,
      facts: <String, Object?>{
        'category': item.category,
        'enabled': item.enabled,
      },
      settings: <Setting>[
        for (final Knob knob in item.knobs)
          _knob(
            knob,
            value: knob.value,
            server: list.serverValue(item.id, knob.key),
            edit: list.editOf(item.id, knob.key),
          ),
      ],
    );
  }

  SettingsPage _section(ConfigSection section) => SettingsPage(
    path: '$_config${section.name}',
    name: section.name,
    settings: <Setting>[
      for (final Knob knob in section.nodes)
        _knob(
          knob,
          value: session.config.valueOf(knob.key),
          server: knob.value,
          edit: session.config.editOf(knob.key),
        ),
    ],
  );

  static Setting _knob(
    Knob knob, {
    required Object? value,
    required Object? server,
    required StagedEdit? edit,
  }) => Setting(
    key: knob.key,
    label: knob.label,
    type: knob.type,
    value: _plain(value),
    server: _plain(server),
    about: knob.doc,
    options: knob.options,
    changed: edit != null,
    moved: edit?.moved ?? false,
    error: edit?.error,
  );

  /// 35 and not 35.0, as a field of the page writes it.
  static Object? _plain(Object? value) =>
      value is double &&
          value == value.truncateToDouble() &&
          value.abs() < 1 << 53
      ? value.toInt()
      : value;

  SettingsPage _world(WorldSettings world) => SettingsPage(
    path: 'worlds/${world.name}',
    name: world.name,
    about:
        'Milliseconds of tick time that the world may take. release has to be '
        'below budget, and budget below panic.',
    facts: <String, Object?>{'state': world.pressureMode.name},
    settings: <Setting>[
      for (final WorldLimit limit in WorldLimit.values)
        Setting(
          key: limit.name,
          label: limit.name,
          type: KnobType.doubleType,
          value: rounded(limit.of(world)),
          server: rounded(
            session.worlds.serverValue(world.name, limit) ?? limit.of(world),
          ),
          about: switch (limit) {
            WorldLimit.budget => 'Above it React holds work back.',
            WorldLimit.panic => 'Above it React does so at once.',
            WorldLimit.release => 'Below it the world is normal again.',
          },
          changed: session.worlds.editOf(world.name, limit) != null,
          moved: session.worlds.editOf(world.name, limit)?.moved ?? false,
          error: session.worlds.editOf(world.name, limit)?.error,
        ),
    ],
  );

  SettingsPage _pack(PluginApiPack pack) => SettingsPage(
    path: '$_packs${pack.id}',
    name: pack.name.isEmpty ? pack.id : pack.name,
    facts: <String, Object?>{
      'state': pack.state,
      if (pack.detail.isNotEmpty) 'detail': pack.detail,
      'plugin': pack.targetPlugin,
      'metrics': pack.metrics.length,
    },
    settings: <Setting>[_text(pack.id, pack.rawContent)],
  );

  /// Somebody has removed the pack while its text was being edited.
  SettingsPage _gonePack(String id) => SettingsPage(
    path: '$_packs$id',
    name: id,
    facts: const <String, Object?>{'state': 'NOT_INSTALLED'},
    settings: <Setting>[_text(id, '')],
  );

  SettingsPage _newPack() => SettingsPage(
    path: '$_packs${PacksPlace.newPack}',
    name: 'New pack',
    about:
        'The text shows every field once. The person installs the pack under '
        'the id that it gives itself.',
    settings: <Setting>[_text(PacksPlace.newPack, packTemplate)],
  );

  Setting _text(String pack, String saved) => Setting(
    key: text,
    label: 'Text',
    type: KnobType.stringType,
    value: session.drafts.textOf(pack) ?? saved,
    server: saved,
    about: 'The whole pack in TOML.',
    changed: session.drafts.has(pack),
    error: session.drafts.errorOf(pack),
  );

  /// Puts [value] into the unsaved changes. The value of the server is none.
  void stage(String path, String key, Object value) {
    final String id = path.substring(path.indexOf('/') + 1);
    switch (kindOf(path)) {
      case 'features' || 'tweaks':
        _list(kindOf(path)).stageKnob(id, key, value);
      case 'worlds':
        session.worlds.stage(
          id,
          WorldLimit.values.byName(key),
          (value as num).toDouble(),
        );
      case 'config':
        session.config.edit(key, value);
      case 'packs':
        session.drafts.write(
          id,
          value as String,
          saved: '${_setting(path, key)?.server ?? ''}',
        );
    }
  }

  /// Gives an unsaved change up.
  void unstage(String path, String key) {
    final String id = path.substring(path.indexOf('/') + 1);
    switch (kindOf(path)) {
      case 'features' || 'tweaks':
        _list(kindOf(path)).unstageKnob(id, key);
      case 'worlds':
        session.worlds.unstage(id, WorldLimit.values.byName(key));
      case 'config':
        session.config.unstage(key);
      case 'packs':
        session.drafts.drop(id);
    }
  }

  Setting? _setting(String path, String key) =>
      known(kindOf(path))
          .where((SettingsPage each) => each.path == path)
          .firstOrNull
          ?.settings
          .where((Setting each) => each.key == key)
          .firstOrNull;
}
