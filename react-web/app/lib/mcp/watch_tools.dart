/// What the page knows about how a server is doing.
library;

import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';

import 'package:arcane_ui/workbench.dart' show WorkTone;
import 'package:mcp_link/mcp_link.dart';

import '../console.dart';
import '../localization/error_text.dart';
import '../model/heatmap.dart';
import '../model/incident_status.dart';
import '../model/metric_catalog.dart';
import '../model/metric_history.dart';
import '../model/network_info.dart';
import '../model/range_history.dart';
import '../model/reading.dart';
import '../model/sampler_sample.dart';
import '../model/server_snapshot.dart';
import '../model/world_settings.dart';
import '../plot/palette.dart';
import '../screens/map/map_model.dart' show mapName;
import '../service/client_interfaces.dart';
import '../state/problem_desk.dart';
import '../state/server_live.dart';
import '../state/server_session.dart';
import '../state/standing.dart';
import 'servers.dart';

final class WatchTools {
  WatchTools(this._console);

  static const String _firstMap = 'entity-pressure-heatmap';
  static const int _mostSeries = 6;
  static const int _mostPages = 64;

  /// A server knows few resolutions and takes the next coarser one, so it is
  /// asked for as many points as for a chart.
  static const int _asksFor = 1200;
  static const int _hottest = 10;

  final ReactConsole _console;

  Standing? standingOf(ServerSession server) =>
      switch (_console.live.server(server.serverId)) {
        final FleetServerLive live => Standing.of(
          live,
          _console.alerts.worstOf(server.serverId),
        ),
        null => null,
      };

  /// The last values of [server], or a refusal while there are none.
  ServerSnapshot snapshotOf(ServerSession server) {
    final FleetServerLive? live = _console.live.server(server.serverId);
    if (live?.snapshot case final ServerSnapshot snapshot) return snapshot;
    throw Refusal(
      '${server.label} has sent no values yet: '
      '${standingOf(server)?.text ?? 'no connection'}. Try again in a moment.',
    );
  }

  Future<Json> health(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final ProblemDesk desk = _console.problemsOf(server);
    await desk.incidents?.now();
    if (call.text('problem') case final String id) {
      final Problem? found =
          problemIn(desk.open, id) ?? problemIn(desk.earlier, id);
      if (found == null) {
        throw Refusal(
          'There is no problem $id on ${server.label}. Take an id from '
          'react_health.',
        );
      }
      return <String, Object?>{
        'server': serverJson(server),
        'problem': <String, Object?>{
          ..._problem(found),
          if (found.incident case final Incident incident) ...<String, Object?>{
            'done': <Json>[
              for (final IncidentAction action in incident.actions)
                action.toJson(),
            ],
            'events': <Json>[
              for (final IncidentRecord event in incident.events)
                event.toJson(),
            ],
          },
        },
      };
    }
    final FleetServerLive? live = _console.live.server(server.serverId);
    final IncidentStatus? status = desk.incidents?.value;
    return <String, Object?>{
      'server': serverJson(server),
      'state': standingOf(server)?.name,
      if (live?.lastSeen case final DateTime at) 'valuesFrom': stampOf(at),
      if (status != null && status.scoreAvailable) 'score': _score(status),
      if (desk.incidents?.error case final Object error)
        'incidentsNotRead': fullReactorError(error),
      'problems': <Json>[
        for (final Problem problem in desk.open) _problem(problem),
      ],
      'earlier': <Json>[
        for (final Problem problem in desk.earlier.take(50)) _problem(problem),
      ],
      ...await _behind(server),
    };
  }

  static Json _score(IncidentStatus status) => <String, Object?>{
    'value': rounded(status.score),
    'state': status.state,
    'from': <Json>[
      for (final IncidentContributor part in status.contributors)
        if (part.available)
          <String, Object?>{
            'id': part.id,
            'name': part.label,
            'reading': part.display,
            'points': rounded(part.scorePoints),
          },
    ],
  };

  Json _problem(Problem problem) => <String, Object?>{
    'id': problem.id,
    'title': problem.title,
    'severity': problem.tone == WorkTone.problem ? 'critical' : 'warning',
    'since': stampOf(problem.since.at),
    if (!problem.since.exact) 'sinceAtLeast': true,
    if (problem.acknowledged) 'acknowledged': true,
    if (problem.endedAt case final DateTime at) 'ended': stampOf(at),
    if (problem.alert != null) ...<String, Object?>{
      'metric': problem.alert!.metricId,
      'reading': _console.alerts.valueText(problem.alert!),
      'limit': rounded(problem.alert!.threshold),
    },
    if (problem.incident case final Incident incident)
      if (incident.start.cause.isNotEmpty) 'cause': incident.start.cause,
    if (problem.place case final IncidentLocation place)
      'place': <String, Object?>{
        'world': place.world,
        'x': place.x,
        'y': place.y,
        'z': place.z,
      },
  };

  /// The servers behind a proxy, without their addresses.
  Future<Json> _behind(ServerSession server) async {
    await server.identity.load();
    final INetworkClient? client = server.clientAs<INetworkClient>();
    if (!server.identity.proxy || client == null) {
      return const <String, Object?>{};
    }
    final NetworkInfo network = await asked(client.network);
    return <String, Object?>{
      'behind': <Json>[
        for (final NetworkServer each in network.servers)
          <String, Object?>{
            'name': each.name,
            'state': each.status.name,
            'players': each.players,
            'react': each.react,
            'pingMs': ?each.pingMs,
            if (each.tps case final double tps) 'tps': rounded(tps),
            if (each.mspt case final double mspt) 'tickMs': rounded(mspt),
            'platform': ?each.platform,
            'version': ?each.version,
          },
      ],
    };
  }

  String _nameOf(ServerSession server, String id, SamplerSample? sample) =>
      metricRow(id).name(sample, modded: server.identity.modded);

  /// Every metric that has a value now, by group and name.
  List<Json> metricNames(ServerSession server) => <Json>[
    for (final SamplerSample sample in snapshotOf(server).byId.values)
      if (sample.available)
        <String, Object?>{
          'id': sample.id,
          'name': _nameOf(server, sample.id, sample),
          'group': metricGroupOf(sample.id).name,
          'unit': chartUnitOf(sample, <double>[sample.value]).text,
        },
  ];

  Future<Json> metrics(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final ServerSnapshot snapshot = snapshotOf(server);
    final List<String> ids = call.list('ids').cast<String>().toSet().toList();
    final ChartRange? range = switch (call.text('range')) {
      final String id => ChartRange.byId(id),
      null => null,
    };
    if (range == null) {
      final String? group = call.text('group');
      return <String, Object?>{
        'server': serverJson(server),
        'at': stampOf(snapshot.at),
        'metrics': <Json>[
          for (final SamplerSample sample
              in ids.isEmpty
                  ? snapshot.byId.values
                  : ids.map((String id) => _sampleOf(server, snapshot, id)))
            if (sample.available &&
                (group == null || metricGroupOf(sample.id).name == group))
              _value(server, sample),
        ],
      };
    }
    if (ids.isEmpty || ids.length > _mostSeries) {
      throw const Refusal(
        'range needs 1 to $_mostSeries ids. Take them from react_catalog.',
      );
    }
    final List<Json> series = <Json>[];
    for (final String id in ids) {
      series.add(
        await _series(
          server,
          snapshot,
          _sampleOf(server, snapshot, id),
          range,
          call.whole('points') ?? 120,
        ),
      );
    }
    return <String, Object?>{
      'server': serverJson(server),
      'range': range.id,
      'point': '[time in ms, average, lowest, highest]',
      'series': series,
    };
  }

  static SamplerSample _sampleOf(
    ServerSession server,
    ServerSnapshot snapshot,
    String id,
  ) =>
      snapshot.sampler(id) ??
      (throw Refusal(
        '${server.label} has no value for $id. Take ids from react_catalog.',
      ));

  Json _value(ServerSession server, SamplerSample sample) {
    final ChartUnit unit = chartUnitOf(sample, <double>[sample.value]);
    final Reading reading = readingOf(sample, _console.alerts.limits);
    return <String, Object?>{
      'id': sample.id,
      'name': _nameOf(server, sample.id, sample),
      'group': metricGroupOf(sample.id).name,
      'value': rounded(sample.value / unit.per),
      if (unit.text.isNotEmpty) 'unit': unit.text,
      if (reading.level.name != 'unknown') 'state': reading.level.name,
    };
  }

  Future<Json> _series(
    ServerSession server,
    ServerSnapshot snapshot,
    SamplerSample sample,
    ChartRange range,
    int most,
  ) async {
    final List<_Point> points = _thinned(
      range.stored
          ? await _stored(server, sample.id, range, snapshot.at)
          : _live(snapshot, sample),
      most,
    );
    final ChartUnit unit = chartUnitOf(sample, <double>[
      for (final _Point point in points) point.high,
    ]);
    num shown(double value) => rounded(value / unit.per);
    return <String, Object?>{
      'id': sample.id,
      'name': _nameOf(server, sample.id, sample),
      if (unit.text.isNotEmpty) 'unit': unit.text,
      if (points.isNotEmpty) ...<String, Object?>{
        'lowest': shown(points.map((_Point each) => each.low).reduce(min)),
        'highest': shown(points.map((_Point each) => each.high).reduce(max)),
      },
      'points': <List<num>>[
        for (final _Point point in points)
          <num>[
            point.at,
            shown(point.average),
            shown(point.low),
            shown(point.high),
          ],
      ],
    };
  }

  /// The values of the last minutes, which end with this snapshot.
  static List<_Point> _live(ServerSnapshot snapshot, SamplerSample sample) {
    final int count = min(snapshot.times.length, sample.history.length);
    return <_Point>[
      for (int back = count; back > 0; back -= 1)
        _Point.one(
          snapshot.times[snapshot.times.length - back].toInt(),
          sample.history[sample.history.length - back],
        ),
    ];
  }

  Future<List<_Point>> _stored(
    ServerSession server,
    String id,
    ChartRange range,
    DateTime now,
  ) async {
    final IHistoryClient client = able<IHistoryClient>(server, 'stored values');
    final DateTime to = now.add(const Duration(milliseconds: 1));
    final DateTime from = range == ChartRange.all
        ? await _firstAt(client, id, to)
        : to.subtract(range.span);
    final List<_Point> points = <_Point>[];
    String? cursor;
    int pages = 0;
    do {
      final MetricHistoryPage page = await asked(
        () => client.historyPage(
          ids: cursor == null ? <String>[id] : null,
          from: cursor == null ? from : null,
          to: cursor == null ? to : null,
          maxPoints: _asksFor,
          pageSize: 256,
          cursor: cursor,
        ),
      );
      for (final MetricHistorySeries series in page.series) {
        for (final MetricHistoryPoint point in series.points) {
          points.add(
            _Point(
              point.at.millisecondsSinceEpoch,
              point.average,
              point.minimum,
              point.maximum,
            ),
          );
        }
      }
      cursor = page.nextCursor;
      pages += 1;
    } while (cursor != null && pages < _mostPages);
    return points..sort((_Point a, _Point b) => a.at.compareTo(b.at));
  }

  static Future<DateTime> _firstAt(
    IHistoryClient client,
    String id,
    DateTime to,
  ) async {
    for (final MetricHistoryDescriptor each in await asked(
      client.historyCatalog,
    )) {
      if (each.id == id && each.hasSamples) return each.firstAt;
    }
    return to.subtract(ChartRange.month.span);
  }

  /// Joins neighbours until at most [most] are left. No peak is lost.
  static List<_Point> _thinned(List<_Point> points, int most) {
    if (points.length <= most) return points;
    final int size = (points.length / most).ceil();
    return <_Point>[
      for (int at = 0; at < points.length; at += size)
        _Point.over(points.sublist(at, min(at + size, points.length))),
    ];
  }

  /// The maps of [server] with the names that the page uses.
  Future<List<Json>> mapNames(ServerSession server) async => <Json>[
    for (final HeatmapSummary map in await _maps(server))
      <String, Object?>{'id': map.id, 'name': mapName(map.id, map.label)},
  ];

  Future<List<HeatmapSummary>> _maps(ServerSession server) async {
    await noProxy(server, 'maps');
    return asked(able<IHeatmapClient>(server, 'maps').heatmaps);
  }

  /// The world that [wanted] names, else the first one.
  Future<WorldSettings> worldOf(ServerSession server, String? wanted) async {
    await noProxy(server, 'worlds');
    able<IControlClient>(server, 'worlds');
    await loaded(server.worlds);
    final List<WorldSettings> worlds = server.worlds.worlds;
    final WorldSettings? found = wanted == null
        ? worlds.firstOrNull
        : worlds
              .where(
                (WorldSettings each) =>
                    each.name == wanted || each.key == wanted,
              )
              .firstOrNull;
    if (found != null) return found;
    throw Refusal(
      'There is no world ${wanted ?? ''} on ${server.label}. It has '
      '${worlds.map((WorldSettings each) => each.name).join(', ')}.',
    );
  }

  /// The map that [wanted] names, else the one of the entities.
  Future<HeatmapSummary> mapOf(ServerSession server, String? wanted) async {
    final List<HeatmapSummary> maps = await _maps(server);
    for (final HeatmapSummary map in maps) {
      if (map.id == (wanted ?? _firstMap)) return map;
    }
    if (wanted == null && maps.isNotEmpty) return maps.first;
    throw Refusal(
      'There is no map ${wanted ?? ''} on ${server.label}. Take an id from '
      'react_catalog.',
    );
  }

  Future<Json> map(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final HeatmapSummary map = await mapOf(server, call.text('map'));
    final WorldSettings world = await worldOf(server, call.text('world'));
    final int? x = call.whole('x');
    final int? z = call.whole('z');
    if ((x == null) != (z == null)) throw const Refusal('x and z go together.');
    final HeatmapGrid grid = await asked(
      () => able<IHeatmapClient>(server, 'maps').heatmap(
        map.id,
        world: world.key,
        centerChunkX: x == null ? null : (x / 16).floor(),
        centerChunkZ: z == null ? null : (z / 16).floor(),
        radius: call.whole('radius') ?? 16,
      ),
    );
    final String name = mapName(map.id, map.label);
    final HeatmapScale? scale = HeatmapScale.of(grid);
    final Uint8List? picture = call.arguments['picture'] == false
        ? null
        : await _console.host.mapPicture(
            grid,
            _console.look.dark ? MapPalette.dark : MapPalette.light,
            '$name, ${world.name}',
          );
    final List<HeatmapCell> hottest = grid.cells.toList()
      ..sort((HeatmapCell a, HeatmapCell b) => b.score.compareTo(a.score));
    return <String, Object?>{
      'server': serverJson(server),
      'map': <String, Object?>{'id': map.id, 'name': name},
      'world': world.name,
      'at': stampOf(grid.capturedAt),
      'from': <String, Object?>{
        'x': grid.originChunkX * 16,
        'z': grid.originChunkZ * 16,
      },
      'to': <String, Object?>{
        'x': grid.maximumChunkX * 16 + 15,
        'z': grid.maximumChunkZ * 16 + 15,
      },
      'cellChunks': grid.cellSizeChunks,
      'cells': grid.cells.length,
      if (_console.live.server(server.serverId)?.snapshot?.byId[map.id]
          case final SamplerSample sample when sample.suffix.isNotEmpty)
        'unit': sample.suffix,
      if (scale != null) 'lowest': rounded(scale.low),
      if (scale != null) 'highest': rounded(scale.high),
      'hottest': <Json>[
        for (final HeatmapCell cell in hottest.take(_hottest))
          if (cell.score > 0)
            <String, Object?>{
              'x': cell.minimumBlockX,
              'z': cell.minimumBlockZ,
              'toX': cell.maximumBlockX,
              'toZ': cell.maximumBlockZ,
              'score': rounded(cell.score),
              'average': rounded(cell.averageScore),
              'samples': cell.samples,
            },
      ],
      if (picture != null) 'png': base64Encode(picture),
    };
  }
}

final class _Point {
  const _Point(this.at, this.average, this.low, this.high);

  const _Point.one(int at, double value) : this(at, value, value, value);

  /// The time of the first of [points].
  factory _Point.over(List<_Point> points) => _Point(
    points.first.at,
    points.fold(0.0, (double sum, _Point each) => sum + each.average) /
        points.length,
    points.map((_Point each) => each.low).reduce(min),
    points.map((_Point each) => each.high).reduce(max),
  );

  final int at;
  final double average;
  final double low;
  final double high;
}
