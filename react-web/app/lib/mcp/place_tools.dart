/// The servers and the page itself: what there is, what shows, and showing
/// something else.
library;

import 'dart:async';

import 'package:mcp_link/mcp_link.dart';

import '../console.dart';
import '../frame/go_to.dart';
import '../frame/stage.dart';
import '../model/action_descriptor.dart';
import '../model/owner_info.dart';
import '../model/snapshot.dart';
import '../model/world_settings.dart';
import '../routes/place.dart';
import '../service/client_interfaces.dart';
import '../state/grants.dart';
import '../state/problem_desk.dart';
import '../state/server_live.dart';
import '../state/server_session.dart';
import 'code_tools.dart';
import 'servers.dart';
import 'settings_book.dart';
import 'surface.dart';
import 'watch_tools.dart';

final class PlaceTools {
  PlaceTools(this._console, this._watch, this._code);

  final ReactConsole _console;
  final WatchTools _watch;
  final CodeTools _code;

  /// How long the names of the software may hold the first answer up.
  static const Duration _patience = Duration(seconds: 2);

  Future<Json> project(String revision, Access access) async {
    final List<ServerSession> servers = _console.fleet.sessions;
    await Future.wait(<Future<void>>[
      for (final ServerSession server in servers) server.identity.load(),
    ]).timeout(_patience, onTimeout: () => const <void>[]);
    return <String, Object?>{
      'revision': revision,
      'access': access.name,
      if (_console.host.samples) 'sampleData': true,
      'servers': <Json>[
        for (final ServerSession server in servers) _server(server, servers),
      ],
      'view': shown,
    };
  }

  Json _server(ServerSession server, List<ServerSession> all) {
    final FleetServerLive? live = _console.live.server(server.serverId);
    server.identity.loadVersion();
    return <String, Object?>{
      ...serverJson(server),
      'state': _watch.standingOf(server)?.name,
      if (server.identity.software.isNotEmpty)
        'software': server.identity.software,
      if (server.identity.proxy) 'proxy': true,
      if (server.credential.networkOf case final String proxy)
        'behind': all
            .where((ServerSession each) => each.serverId == proxy)
            .firstOrNull
            ?.label,
      'role': ?roleOf(server)?.role,
      'problems': _console.alerts.of(server.serverId).length,
      if (_console.pending.countOf(server.serverId) case final int count
          when count > 0)
        'unsaved': count,
      if (live?.lastSeen case final DateTime at) 'valuesFrom': stampOf(at),
    };
  }

  /// The view on screen and what is picked in it.
  Json get shown {
    final Place place = _console.stage.shown.place;
    return <String, Object?>{
      'name': switch (place) {
        ServersPlace() => 'servers',
        AlertsPlace() => 'alerts',
        SettingsPlace() => 'settings',
        StartPlace() || PairPlace() => 'pairing',
        SnapshotsPlace() || SnapshotPlace() => 'snapshots',
        PacksPlace() => 'packs',
        NowPlace() => 'now',
        MetricsPlace() => 'metrics',
        MapPlace() => 'map',
        ProfilerPlace() => 'profiler',
        ConsolePlace() => 'console',
        PluginsPlace() => 'plugins',
        TuningPlace() => 'tuning',
        UnknownPlace() => null,
      },
      if (_console.stage.server case final ServerSession server)
        'server': serverJson(server),
      ...switch (place) {
        NowPlace(:final String? problem) => <String, Object?>{
          'problem': ?problem,
        },
        ServersPlace(:final String? compare) => <String, Object?>{
          'metric': ?compare,
        },
        MetricsPlace(:final String? metric) => <String, Object?>{
          'metric': ?metric,
        },
        MapPlace() => <String, Object?>{
          'map': ?place.map,
          'world': ?place.world,
          'x': ?place.x,
          'z': ?place.z,
          'radius': ?place.radius,
        },
        ProfilerPlace(:final String? owner) ||
        PluginsPlace(
          :final String? owner,
        ) => <String, Object?>{'plugin': ?owner},
        SnapshotPlace(:final String snapshot) => <String, Object?>{
          'snapshot': snapshot,
        },
        PacksPlace(:final String pack) => <String, Object?>{
          'path': 'packs/$pack',
        },
        TuningPlace() => <String, Object?>{
          'tab': place.tab.name,
          'query': ?place.query,
        },
        _ => const <String, Object?>{},
      },
      if (_console.stage.shown is ShownProblem) 'showsNothing': true,
    };
  }

  static const Map<String, ({String about, Set<String> picks})> _views =
      <String, ({String about, Set<String> picks})>{
        'servers': (
          about: 'All servers, with metric compared by it.',
          picks: <String>{'metric'},
        ),
        'alerts': (
          about: 'Open and acknowledged alerts of all servers.',
          picks: <String>{},
        ),
        'settings': (
          about: 'Theme, language and the limits of the alerts.',
          picks: <String>{},
        ),
        'now': (
          about: 'What is wrong with a server, and its vital values.',
          picks: <String>{'problem'},
        ),
        'metrics': (
          about: 'Charts and values by group.',
          picks: <String>{'metric'},
        ),
        'map': (
          about: 'A map of a world by chunk.',
          picks: <String>{'map', 'world', 'x', 'z', 'radius'},
        ),
        'profiler': (
          about: 'The running profile. The person starts and stops it here.',
          picks: <String>{'plugin'},
        ),
        'snapshots': (
          about: 'Saved profiles and maps.',
          picks: <String>{'snapshot'},
        ),
        'console': (about: 'Actions, commands and the log.', picks: <String>{}),
        'plugins': (
          about: 'Plugins or mods with their cost.',
          picks: <String>{'plugin'},
        ),
        'packs': (
          about: 'API packs, which add metrics of other plugins.',
          picks: <String>{'path'},
        ),
        'tuning': (
          about:
              'Features, tweaks, worlds and the configuration. The person '
              'saves unsaved changes here.',
          picks: <String>{'path'},
        ),
      };

  static const Set<String> _notOnProxy = <String>{
    'map',
    'plugins',
    'packs',
    'tuning',
  };

  Json get views => <String, Object?>{
    'shown': shown,
    'views': <Json>[
      for (final String name in viewNames)
        <String, Object?>{
          'name': name,
          'about': _views[name]!.about,
          'picks': _views[name]!.picks.toList(),
          if (_notOnProxy.contains(name)) 'notOnProxy': true,
        },
    ],
  };

  Future<Json> open(ToolCall call, String Function() revision) async {
    final String view = call.text('view')!;
    final Set<String> picks = _views[view]!.picks;
    for (final String given in call.arguments.keys) {
      if (given == 'view' || given == 'server' || picks.contains(given)) {
        continue;
      }
      throw Refusal(
        '$view does not take $given. '
        '${picks.isEmpty ? 'It takes nothing more.' : 'It takes ${picks.join(', ')}.'}',
      );
    }
    final Place place = await _placeOf(view, call);
    call.check();
    if (_console.messages.layer.builder != null) throw Refusal.busy;
    openPlace(_console, place);
    // The page looks at its address after this turn.
    await null;
    return <String, Object?>{'revision': revision(), 'view': shown};
  }

  Future<Place> _placeOf(String view, ToolCall call) async {
    switch (view) {
      case 'servers':
        return ServersPlace(compare: call.text('metric'));
      case 'alerts':
        return const AlertsPlace();
      case 'settings':
        return const SettingsPlace();
    }
    final ServerSession server = serverFor(_console, call.text('server'));
    final String id = server.serverId;
    if (_notOnProxy.contains(view)) await noProxy(server, view);
    switch (view) {
      case 'metrics':
        final String? metric = call.text('metric');
        if (metric != null && _watch.snapshotOf(server).byId[metric] == null) {
          throw Refusal(
            '${server.label} has no metric $metric. Take an id from '
            'react_catalog.',
          );
        }
        return MetricsPlace(id, metric: metric);
      case 'map':
        final int? x = call.whole('x');
        final int? z = call.whole('z');
        if ((x == null) != (z == null)) {
          throw const Refusal('x and z go together.');
        }
        return MapPlace(
          id,
          map: call.text('map') == null
              ? null
              : (await _watch.mapOf(server, call.text('map'))).id,
          world: call.text('world') == null
              ? null
              : (await _watch.worldOf(server, call.text('world'))).key,
          x: x,
          z: z,
          radius: call.whole('radius'),
        );
      case 'profiler':
        return ProfilerPlace(id, owner: call.text('plugin'));
      case 'snapshots':
        final String? snapshot = call.text('snapshot');
        if (snapshot == null) return SnapshotsPlace(id);
        final List<SnapshotMeta> saved = await asked(
          able<ISnapshotClient>(server, 'snapshots').snapshots,
        );
        if (saved.every((SnapshotMeta each) => each.id != snapshot)) {
          throw Refusal(
            'There is no snapshot $snapshot on ${server.label}. Take an id '
            'from react_profile with view saved.',
          );
        }
        return SnapshotPlace(id, snapshot);
      case 'console':
        return ConsolePlace(id);
      case 'plugins':
        final String? plugin = call.text('plugin');
        if (plugin != null &&
            (await _code.ownersOf(server))
                .every((OwnerInfo each) => each.id != plugin)) {
          throw Refusal(
            'There is no plugin $plugin on ${server.label}. Take an id from '
            'react_plugins.',
          );
        }
        return PluginsPlace(id, owner: plugin);
      case 'packs' || 'tuning':
        final String? path = call.text('path');
        if (path != null) return _settingsPlace(server, view, path);
        return view == 'packs' ? PacksPlace(id) : TuningPlace(id);
      default:
        final String? problem = call.text('problem');
        final ProblemDesk desk = _console.problemsOf(server);
        if (problem != null) {
          await desk.incidents?.now();
          if (problemIn(desk.open, problem) == null &&
              problemIn(desk.earlier, problem) == null) {
            throw Refusal(
              'There is no problem $problem on ${server.label}. Take an id '
              'from react_health.',
            );
          }
        }
        return NowPlace(id, problem: problem);
    }
  }

  static Future<Place> _settingsPlace(
    ServerSession server,
    String view,
    String path,
  ) async {
    final SettingsPage page = await SettingsBook(server).page(path);
    final String kind = SettingsBook.kindOf(path);
    if ((kind == 'packs') != (view == 'packs')) {
      throw Refusal(
        '$path is in ${kind == 'packs' ? 'packs' : 'tuning'}, not in $view.',
      );
    }
    final String id = server.serverId;
    return switch (kind) {
      'packs' => PacksPlace(id, pack: path.substring('packs/'.length)),
      'worlds' => TuningPlace(id, tab: TuningTab.worlds),
      'config' => TuningPlace(id, tab: TuningTab.config),
      _ => TuningPlace(
        id,
        kind: kind == 'tweaks' ? kind : null,
        query: page.name,
      ),
    };
  }

  Future<Json> catalog(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final List<Json> entries = switch (call.text('kind')) {
      'metrics' => _watch.metricNames(server),
      'maps' => await _watch.mapNames(server),
      'worlds' => await _worlds(server),
      _ => await _actions(server),
    };
    return <String, Object?>{
      'server': serverJson(server),
      ...paged(entries, call.arguments),
    };
  }

  Future<List<Json>> _worlds(ServerSession server) async {
    await _watch.worldOf(server, null);
    return <Json>[
      for (final WorldSettings world in server.worlds.worlds)
        <String, Object?>{
          'name': world.name,
          'key': world.key,
          'state': world.pressureMode.name,
        },
    ];
  }

  static Future<List<Json>> _actions(ServerSession server) async {
    able<IActionClient>(server, 'actions');
    await loaded(server.actions);
    return <Json>[
      for (final ActionDescriptor action in server.actions.actions)
        <String, Object?>{
          'id': action.id,
          'name': action.name,
          if (action.description.isNotEmpty) 'about': action.description,
          if (action.destructive) 'destructive': true,
          if (action.params.isNotEmpty)
            'asksFor': <String>[
              for (final ActionParam param in action.params) param.label,
            ],
        },
    ];
  }

  /// Settings, metrics and plugins with every word of the query.
  Future<Json> search(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final List<String> words = call
        .text('query')!
        .toLowerCase()
        .split(RegExp(r'\s+'))
        .where((String word) => word.isNotEmpty)
        .toList();
    if (words.isEmpty) throw const Refusal('query needs a word.');
    bool fits(List<String> texts) {
      final String all = texts.join(' ').toLowerCase();
      return words.every(all.contains);
    }

    final List<Json> found = <Json>[];
    final Map<String, String> leftOut = <String, String>{};
    Future<void> look(String kind, Future<void> Function() read) async {
      try {
        await read();
      } on Refusal catch (refusal) {
        leftOut[kind] = refusal.message;
      }
    }

    for (final String kind in settingKinds) {
      await look(kind, () async {
        for (final SettingsPage page in await SettingsBook(
          server,
        ).pages(kind)) {
          if (fits(<String>[page.path, page.name, page.about])) {
            found.add(<String, Object?>{'kind': kind, ...page.entry});
          }
          for (final Setting setting in page.settings) {
            if (setting.key == SettingsBook.text) continue;
            // The name of the page helps to find a setting and is not enough.
            if (!fits(<String>[
                  page.name,
                  setting.key,
                  setting.label,
                  setting.about,
                ]) ||
                fits(<String>[page.name])) {
              continue;
            }
            found.add(<String, Object?>{
              'kind': 'setting',
              'path': page.path,
              'key': setting.key,
              'name': setting.label,
              if (!setting.secret) 'value': setting.value,
              if (setting.about.isNotEmpty) 'about': shortened(setting.about),
            });
          }
        }
      });
    }
    await look('metrics', () async {
      found.addAll(<Json>[
        for (final Json metric in _watch.metricNames(server))
          if (fits(<String>['${metric['id']}', '${metric['name']}']))
            <String, Object?>{'kind': 'metric', ...metric},
      ]);
    });
    await look('plugins', () async {
      found.addAll(<Json>[
        for (final OwnerInfo owner in await _code.ownersOf(server))
          if (fits(<String>[owner.id, owner.name]))
            <String, Object?>{
              'kind': 'plugin',
              'id': owner.id,
              'name': owner.name,
              'version': owner.version,
            },
      ]);
    });
    return <String, Object?>{
      'server': serverJson(server),
      ...paged(found, call.arguments),
      if (leftOut.isNotEmpty) 'notSearched': leftOut,
    };
  }
}
