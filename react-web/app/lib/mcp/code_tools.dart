/// What runs on a server and what it costs: plugins, profile and log.
library;

import 'dart:math';

import 'package:mcp_link/mcp_link.dart';

import '../console.dart';
import '../model/call_tree.dart';
import '../model/log_level.dart';
import '../model/log_line.dart';
import '../model/owner_cost.dart';
import '../model/owner_info.dart';
import '../model/profiler.dart';
import '../model/sampler_sample.dart';
import '../model/snapshot.dart';
import '../service/client_interfaces.dart';
import '../state/grants.dart';
import '../state/server_session.dart';
import 'servers.dart';

final class CodeTools {
  CodeTools(this._console);

  final ReactConsole _console;

  Future<List<OwnerInfo>> ownersOf(ServerSession server) async {
    await noProxy(server, 'list of plugins');
    able<IOwnerClient>(server, 'a list of plugins');
    await loaded(server.owners);
    return server.owners.owners ?? const <OwnerInfo>[];
  }

  Future<Json> plugins(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final List<OwnerInfo> owners = await ownersOf(server);
    final OwnerCostBreakdown? split = await _split(server);
    final Map<String, OwnerCostEntry> costs = <String, OwnerCostEntry>{
      for (final OwnerCostEntry entry
          in split?.owners ?? const <OwnerCostEntry>[])
        entry.id: entry,
    };
    final Map<String, String> kinds = <String, String>{
      for (final OwnerCostKind kind in split?.kinds ?? const <OwnerCostKind>[])
        kind.kind: kind.label,
    };
    final Map<String, SamplerSample> samples =
        _console.live.server(server.serverId)?.snapshot?.byId ??
        const <String, SamplerSample>{};
    final List<({double cost, Json entry})> all =
        <({double cost, Json entry})>[
          for (final OwnerCost each in ownerCosts(owners, samples))
            _plugin(each, costs[each.owner.id], kinds),
        ]..sort(
          (({double cost, Json entry}) a, ({double cost, Json entry}) b) =>
              b.cost.compareTo(a.cost),
        );
    final String? id = call.text('id');
    final List<Json> shown = <Json>[
      for (final ({double cost, Json entry}) each in all)
        if (id == null || each.entry['id'] == id) each.entry,
    ];
    if (id != null && shown.isEmpty) {
      throw Refusal('There is no plugin $id on ${server.label}.');
    }
    return <String, Object?>{
      'server': serverJson(server),
      if (split != null) 'msPerSecond': rounded(split.totalMsPerSecond),
      ...paged(shown, call.arguments),
    };
  }

  /// Null on a server from before this split.
  static Future<OwnerCostBreakdown?> _split(ServerSession server) async {
    try {
      final OwnerCostBreakdown split = await able<IOwnerClient>(
        server,
        'costs',
      ).ownerCostBreakdown();
      return split.owners.isEmpty ? null : split;
    } on Object {
      return null;
    }
  }

  static ({double cost, Json entry}) _plugin(
    OwnerCost live,
    OwnerCostEntry? split,
    Map<String, String> kinds,
  ) {
    final OwnerInfo owner = live.owner;
    final double? cost = split?.msPerSecond ?? live.msPerSecond;
    return (
      cost: cost ?? -1,
      entry: <String, Object?>{
        'id': owner.id,
        'name': owner.name,
        'version': owner.version,
        if (!owner.enabled) 'enabled': false,
        'includedIn': ?owner.includedIn,
        if (cost != null) 'msPerSecond': rounded(cost),
        if (cost != null)
          'percent': rounded((split?.share ?? live.share) * 100),
        if (split != null && split.kinds.isNotEmpty)
          'work': <String, Object?>{
            for (final MapEntry<String, double> kind in split.kinds.entries)
              kinds[kind.key] ?? kind.key: rounded(kind.value),
          },
      },
    );
  }

  Future<Json> profile(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    final String view = call.text('view') ?? 'plugins';
    if (view == 'saved') {
      final List<SnapshotMeta> saved = await asked(
        able<ISnapshotClient>(server, 'snapshots').snapshots,
      );
      return <String, Object?>{
        'server': serverJson(server),
        'snapshots': <Json>[
          for (final SnapshotMeta each in saved)
            <String, Object?>{
              'id': each.id,
              'kind': each.kind?.wire,
              'name': each.label,
              'at': stampOf(each.createdAt),
              'summary': each.summary,
            },
        ],
      };
    }
    final ProfileData data = switch (call.text('snapshot')) {
      final String id => await _saved(server, id),
      null => await _running(server, view, call),
    };
    final String? plugin = call.text('plugin');
    final num least = call.number('leastPercent') ?? 1;
    final int depth = call.whole('depth') ?? 24;
    return <String, Object?>{
      'server': serverJson(server),
      'snapshot': ?call.text('snapshot'),
      'running': data.status.running,
      'samples': data.status.samples,
      'seconds': rounded(data.status.durationMs / 1000),
      if (data.status.samples == 0)
        'note':
            'The profiler has no samples. The person starts it in Profiler.',
      ...switch (view) {
        'methods' => <String, Object?>{
          'methods': <Json>[
            for (final ProfilerHotMethod each
                in data.hot.methods
                    .where(
                      (ProfilerHotMethod each) =>
                          plugin == null || each.owner == plugin,
                    )
                    .take(call.whole('limit') ?? 50))
              <String, Object?>{
                'method': each.method,
                'plugin': each.owner,
                'selfPercent': rounded(each.selfPercent),
                'totalPercent': rounded(each.totalPercent),
              },
          ],
        },
        'tree' => <String, Object?>{
          'threads': _tree(
            data.tree,
            // A running profiler has answered for this thread alone.
            thread: call.text('snapshot') == null ? null : call.text('thread'),
            plugin: plugin,
            least: least.toDouble(),
            depth: depth,
          ),
        },
        'threads' => <String, Object?>{
          'threads': <Json>[
            for (final ProfilerThread each in data.threads)
              <String, Object?>{
                'name': each.name,
                if (each.state.isNotEmpty) 'state': each.state,
                'percent': rounded(each.percent),
              },
          ],
        },
        _ => <String, Object?>{
          'plugins': <Json>[
            for (final ProfilerOwner each in data.owners.owners)
              <String, Object?>{
                'id': each.id,
                'name': each.name,
                'percent': rounded(each.percent),
                'hottest': <String>[
                  for (final ProfilerMethodCount method in each.top)
                    method.method,
                ],
              },
          ],
        },
      },
    };
  }

  static Future<ProfileData> _saved(ServerSession server, String id) async {
    final SnapshotDetail detail = await asked(
      () => able<ISnapshotClient>(server, 'snapshots').snapshot(id),
    );
    if (detail.profile case final ProfileData profile) return profile;
    throw Refusal(
      '$id holds no profile. The person opens it in Profiler, Snapshots.',
    );
  }

  /// Only what [view] needs: each part is a request of its own.
  static Future<ProfileData> _running(
    ServerSession server,
    String view,
    ToolCall call,
  ) async {
    final IProfilerClient client = able<IProfilerClient>(server, 'a profiler');
    final String? plugin = call.text('plugin');
    final ProfilerStatus status = await asked(client.profiler);
    return ProfileData(
      status: status,
      owners: view == 'plugins'
          ? await asked(client.profilerOwners)
          : ProfilerOwners.empty,
      hot: view == 'methods'
          ? await asked(
              () => client.profilerHot(
                owner: plugin,
                limit: call.whole('limit') ?? 50,
              ),
            )
          : ProfilerHot.empty,
      tree: view == 'tree'
          ? await asked(
              () => client.profilerTree(
                owner: plugin,
                thread: call.text('thread'),
                minPercent: (call.number('leastPercent') ?? 1).toDouble(),
                maxDepth: call.whole('depth') ?? 24,
              ),
            )
          : ProfilerTree.empty,
      threads: view == 'threads'
          ? await asked(client.profilerThreads)
          : const <ProfilerThread>[],
    );
  }

  /// A server cuts the tree itself, a saved one is whole.
  static List<Json> _tree(
    ProfilerTree tree, {
    required String? thread,
    required String? plugin,
    required double least,
    required int depth,
  }) {
    final List<ProfilerNode> roots = readableRoots(tree);
    final int all = max(
      tree.samples,
      roots.fold(0, (int sum, ProfilerNode root) => sum + root.total),
    );
    if (all == 0) return const <Json>[];
    bool leads(ProfilerNode node) =>
        plugin == null || node.owner == plugin || node.children.any(leads);
    Json frame(ProfilerNode node, int left, String above, bool inside) {
      final bool within = inside || node.owner == plugin;
      final List<ProfilerNode> below = <ProfilerNode>[
        for (final ProfilerNode child in node.children)
          if (child.total * 100 / all >= least && (within || leads(child)))
            child,
      ];
      return <String, Object?>{
        'method': node.method,
        if (node.owner.isNotEmpty && node.owner != above) 'plugin': node.owner,
        'percent': rounded(node.total * 100 / all),
        if (node.self > 0) 'selfPercent': rounded(node.self * 100 / all),
        if (below.isNotEmpty && left > 1)
          'calls': <Json>[
            for (final ProfilerNode child in below)
              frame(child, left - 1, node.owner, within),
          ],
      };
    }

    return <Json>[
      for (final ProfilerNode root in roots)
        if ((thread == null || root.method == thread) && leads(root))
          frame(root, depth, '', plugin == null),
    ];
  }

  /// Pairing codes and the ids of pairings, which the console prints.
  static final RegExp _codes = RegExp(
    r'RCT3\.[A-Za-z0-9_.\-]+|\btok_[A-Za-z0-9]+(\.[A-Za-z0-9_\-]+)?',
  );

  Future<Json> log(ToolCall call) async {
    final ServerSession server = serverFor(_console, call.text('server'));
    needs(server, Need.readLog);
    final int limit = call.whole('limit') ?? 200;
    final int? after = call.whole('after');
    final List<LogLine> lines = switch (server.clientAs<ILogLineClient>()) {
      final ILogLineClient client => await asked(
        () => client.logLines(limit: limit, after: after),
      ),
      null => <LogLine>[
        for (final String line in await asked(
          () => able<ILogClient>(server, 'its log').logs(limit: limit),
        ))
          LogLine(line),
      ],
    };
    final String? query = call.text('query')?.toLowerCase();
    final int least = switch (call.text('level')) {
      'warn' => LogLevel.warn.index,
      'error' => LogLevel.error.index,
      _ => 0,
    };
    final List<Json> found = <Json>[];
    // A stack trace belongs to the line above it.
    LogLevel level = LogLevel.info;
    for (final LogLine line in lines) {
      level = logLevelOf(line.text) ?? level;
      if (after != null && (line.seq ?? after + 1) <= after) continue;
      final int rank = level == LogLevel.debug ? 0 : level.index;
      if (rank < least) continue;
      final String text = line.text.replaceAll(_codes, '[hidden]');
      if (query != null && !text.toLowerCase().contains(query)) continue;
      found.add(<String, Object?>{
        'line': ?line.seq,
        'level': level.name,
        'text': text,
      });
    }
    return <String, Object?>{
      'server': serverJson(server),
      'lines': found,
      'read': lines.length,
      'last': ?lines.lastOrNull?.seq,
    };
  }
}
