// The fake fleet's sampling profiler and snapshots: a call tree that grows
// with the samples a running profiler would have taken, attributed to
// dozens of plugins (React among them), and frozen snapshots kept per
// server, newest first.
import 'dart:math' as math;

import 'plugin_fixtures.dart';
import 'server_profile.dart';

part 'profiler_stacks.dart';

const String _minecraft = 'minecraft';
const String _java = 'java';

/// One frame with sample counts, as the routes send it.
final class FakeFrame {
  FakeFrame(this.method, this.owner, this.self, this.children);

  final String method;
  final String owner;
  final int self;
  final List<FakeFrame> children;
  late final int total = children.fold(
    self,
    (int sum, FakeFrame child) => sum + child.total,
  );
}

final class FakeProfiler {
  FakeProfiler(this.profile);

  final FakeServerProfile profile;

  bool running = false;
  int intervalMs = 10;
  String threads = 'server';
  int maxSeconds = 600;
  DateTime? startedAt;
  DateTime? stopsAt;

  /// Samples taken by earlier runs since the last reset.
  int _banked = 0;
  int _bankedMs = 0;

  /// Stops a run whose time is up, as the server's auto-stop does.
  void _settle(DateTime now) {
    final DateTime? stops = stopsAt;
    if (running && stops != null && !now.isBefore(stops)) _stop(stops);
  }

  int _threadCount() => threads == 'all' ? _threadNames.length : 1;

  int _runMs(DateTime now) {
    final DateTime? started = startedAt;
    if (!running || started == null) return 0;
    return now.difference(started).inMilliseconds.clamp(0, maxSeconds * 1000);
  }

  int samples(DateTime now) {
    _settle(now);
    return _banked + _runMs(now) ~/ intervalMs * _threadCount();
  }

  int durationMs(DateTime now) {
    _settle(now);
    return _bankedMs + _runMs(now);
  }

  void _stop(DateTime at) {
    if (!running) return;
    _banked += _runMs(at) ~/ intervalMs * _threadCount();
    _bankedMs += _runMs(at);
    running = false;
    stopsAt = null;
  }

  Map<String, Object?> status(DateTime now) => <String, Object?>{
    'running': running && (stopsAt == null || now.isBefore(stopsAt!)),
    'intervalMs': intervalMs,
    'threads': threads,
    'startedAt': startedAt?.millisecondsSinceEpoch,
    'stopsAt': running ? stopsAt?.millisecondsSinceEpoch : null,
    'samples': samples(now),
    'durationMs': durationMs(now),
  };

  /// `POST /profiler`. Null when the body is not a command.
  Map<String, Object?>? apply(Map<String, Object?> body, DateTime now) {
    _settle(now);
    switch (body['action']) {
      case 'start':
        final Object? interval = body['intervalMs'];
        final Object? seconds = body['maxSeconds'];
        final Object? which = body['threads'];
        if (interval != null && interval is! int ||
            seconds != null && seconds is! int ||
            which != null && which != 'server' && which != 'all') {
          return null;
        }
        _stop(now);
        _banked = 0;
        _bankedMs = 0;
        intervalMs = ((interval as int?) ?? 10).clamp(1, 1000);
        maxSeconds = ((seconds as int?) ?? 600).clamp(1, 3600);
        threads = (which as String?) ?? 'server';
        running = true;
        startedAt = now;
        stopsAt = now.add(Duration(seconds: maxSeconds));
      case 'stop':
        _stop(now);
      case 'reset':
        _banked = 0;
        _bankedMs = 0;
        if (running) {
          startedAt = now;
          stopsAt = now.add(Duration(seconds: maxSeconds));
        } else {
          startedAt = null;
        }
      default:
        return null;
    }
    return status(now);
  }

  /// The tree scaled to [samples]; without [idle] the samples parked in
  /// an idle leaf (park, wait, sleep, epoll) are dropped.
  List<FakeFrame> frames(int samples, {bool idle = false}) {
    if (samples <= 0) return const <FakeFrame>[];
    final List<_Shape> shapes = _shapes(samples);
    final List<_Shape> sampled = threads == 'all'
        ? shapes
        : shapes.sublist(0, 1);
    double weight(_Shape shape) => shape.children.fold(
      shape.weight,
      (double sum, _Shape child) => sum + weight(child),
    );
    final double whole = sampled.fold(
      0,
      (double sum, _Shape shape) => sum + weight(shape),
    );
    FakeFrame scale(_Shape shape) => FakeFrame(
      shape.method,
      shape.owner,
      (shape.weight / whole * samples).round(),
      <FakeFrame>[
        for (final _Shape child in shape.children)
          if (weight(child) / whole * samples >= 0.5) scale(child),
      ],
    );
    final List<FakeFrame> scaled = <FakeFrame>[
      for (final _Shape shape in sampled) scale(shape),
    ];
    return idle
        ? scaled
        : <FakeFrame>[for (final FakeFrame root in scaled) ?_busy(root)];
  }

  static final Map<String, String> _names = <String, String>{
    _minecraft: 'Minecraft',
    _java: 'Java',
    for (final FakeOwnerSpec owner in fakeOwnerSpecs) owner.id: owner.name,
  };

  static int _sum(List<FakeFrame> roots) =>
      roots.fold(0, (int sum, FakeFrame root) => sum + root.total);

  static bool _isPlugin(String owner) => owner != _minecraft && owner != _java;

  Map<String, Object?> owners(DateTime now, {bool idle = false}) {
    final List<FakeFrame> roots = frames(samples(now), idle: idle);
    final int total = _sum(roots);
    final Map<String, int> byOwner = <String, int>{};
    final Map<String, Map<String, int>> methods = <String, Map<String, int>>{};
    void walk(FakeFrame frame, String? plugin, String? pluginMethod) {
      final bool own = _isPlugin(frame.owner);
      final String? innermost = own ? frame.owner : plugin;
      final String? method = own ? frame.method : pluginMethod;
      if (frame.self > 0) {
        final String owner = innermost ?? _minecraft;
        byOwner[owner] = (byOwner[owner] ?? 0) + frame.self;
        final String key = method ?? frame.method;
        final Map<String, int> counts = methods.putIfAbsent(
          owner,
          () => <String, int>{},
        );
        counts[key] = (counts[key] ?? 0) + frame.self;
      }
      for (final FakeFrame child in frame.children) {
        walk(child, innermost, method);
      }
    }

    for (final FakeFrame root in roots) {
      walk(root, null, null);
    }
    final List<MapEntry<String, int>> ranked = byOwner.entries.toList()
      ..sort(
        (MapEntry<String, int> a, MapEntry<String, int> b) => b.value - a.value,
      );
    return <String, Object?>{
      'samples': total,
      'owners': <Map<String, Object?>>[
        for (final MapEntry<String, int> entry in ranked)
          <String, Object?>{
            'id': entry.key,
            'name': _names[entry.key] ?? entry.key,
            'samples': entry.value,
            'percent': total == 0 ? 0.0 : entry.value * 100 / total,
            'top': <Map<String, Object?>>[
              for (final MapEntry<String, int> method
                  in (methods[entry.key]!.entries.toList()..sort(
                        (MapEntry<String, int> a, MapEntry<String, int> b) =>
                            b.value - a.value,
                      ))
                      .take(3))
                <String, Object?>{
                  'method': method.key,
                  'samples': method.value,
                },
            ],
          },
      ],
    };
  }

  Map<String, Object?> hot(
    DateTime now, {
    String? owner,
    int limit = 50,
    bool idle = false,
  }) {
    final List<FakeFrame> roots = frames(samples(now), idle: idle);
    final int total = _sum(roots);
    final Map<String, (String, int, int)> byMethod =
        <String, (String, int, int)>{};
    void walk(FakeFrame frame, Set<String> above) {
      if (owner == null || frame.owner == owner) {
        final (String, int, int) seen =
            byMethod[frame.method] ?? (frame.owner, 0, 0);
        byMethod[frame.method] = (
          frame.owner,
          seen.$2 + frame.self,
          seen.$3 + (above.contains(frame.method) ? 0 : frame.total),
        );
      }
      final Set<String> next = <String>{...above, frame.method};
      for (final FakeFrame child in frame.children) {
        walk(child, next);
      }
    }

    for (final FakeFrame root in roots) {
      for (final FakeFrame child in root.children) {
        walk(child, <String>{});
      }
    }
    final List<MapEntry<String, (String, int, int)>> ranked =
        byMethod.entries.toList()..sort((
          MapEntry<String, (String, int, int)> a,
          MapEntry<String, (String, int, int)> b,
        ) {
          final int bySelf = b.value.$2 - a.value.$2;
          return bySelf != 0 ? bySelf : b.value.$3 - a.value.$3;
        });
    return <String, Object?>{
      'samples': total,
      'methods': <Map<String, Object?>>[
        for (final MapEntry<String, (String, int, int)> entry in ranked.take(
          limit.clamp(1, 500),
        ))
          <String, Object?>{
            'method': entry.key,
            'owner': entry.value.$1,
            'ownerName': _names[entry.value.$1] ?? entry.value.$1,
            'self': entry.value.$2,
            'total': entry.value.$3,
            'selfPercent': total == 0 ? 0.0 : entry.value.$2 * 100 / total,
            'totalPercent': total == 0 ? 0.0 : entry.value.$3 * 100 / total,
          },
      ],
    };
  }

  /// [frame] kept where it holds [owner]'s frames: an owned frame whole,
  /// an ancestor with only the children that lead to one.
  static FakeFrame? _prune(FakeFrame frame, String owner) {
    if (frame.owner == owner) return frame;
    final List<FakeFrame> kept = <FakeFrame>[
      for (final FakeFrame child in frame.children) ?_prune(child, owner),
    ];
    return kept.isEmpty ? null : FakeFrame(frame.method, frame.owner, 0, kept);
  }

  Map<String, Object?> tree(
    DateTime now, {
    String? owner,
    String? thread,
    double minPercent = 0.5,
    int maxDepth = 64,
    bool group = true,
    bool collapse = true,
    bool idle = false,
  }) {
    final List<FakeFrame> roots = frames(samples(now), idle: idle);
    final int total = _sum(roots);
    final double floor = total * minPercent.clamp(0, 100) / 100;
    Map<String, Object?> encode(FakeFrame frame, int depth) {
      final List<FakeFrame> shown = <FakeFrame>[];
      int folded = 0;
      for (final FakeFrame child in frame.children) {
        if (child.total < floor) {
          folded += child.total;
        } else {
          shown.add(child);
        }
      }
      shown.sort((FakeFrame a, FakeFrame b) => b.total - a.total);
      final bool deeper = depth + 1 < maxDepth.clamp(1, 256);
      return <String, Object?>{
        'method': frame.method,
        'owner': frame.owner,
        'ownerName': _names[frame.owner] ?? frame.owner,
        'total': frame.total,
        'self': frame.self,
        'children': !deeper
            ? const <Map<String, Object?>>[]
            : <Map<String, Object?>>[
                for (final FakeFrame child in shown) encode(child, depth + 1),
                if (folded > 0)
                  <String, Object?>{
                    'method': '(other)',
                    'owner': '',
                    'ownerName': '',
                    'total': folded,
                    'self': folded,
                    'children': const <Map<String, Object?>>[],
                  },
              ],
      };
    }

    final List<FakeFrame> grouped = group ? groupThreads(roots) : roots;
    List<FakeFrame> named = <FakeFrame>[
      for (final FakeFrame root in grouped)
        if (thread == null || root.method == thread) root,
    ];
    if (named.isEmpty && thread != null) {
      named = <FakeFrame>[
        for (final FakeFrame root in roots)
          if (root.method == thread) root,
      ];
    }
    final List<FakeFrame> kept = <FakeFrame>[
      for (final FakeFrame root in named)
        if (owner == null) root else ?_prune(root, owner),
    ]..sort((FakeFrame a, FakeFrame b) => b.total - a.total);
    return <String, Object?>{
      'samples': total,
      'roots': <Map<String, Object?>>[
        for (final FakeFrame root in kept)
          if (collapse) collapsePlumbing(encode(root, 0)) else encode(root, 0),
      ],
    };
  }

  static const List<String> _idleLeaves = <String>[
    'java.util.concurrent.locks.LockSupport.park',
    'jdk.internal.misc.Unsafe.park',
    'sun.misc.Unsafe.park',
    'java.lang.Object.wait',
    'java.lang.Thread.sleep',
    'java.util.concurrent.ForkJoinPool.awaitWork',
    'io.netty.channel.epoll.Native.epollWait',
  ];

  /// Whether a leaf in [method] is a thread waiting for work.
  static bool isIdleFrame(String method) =>
      _idleLeaves.any((String idle) => method.startsWith(idle));

  /// [frame] without the samples parked in an idle frame; null when
  /// nothing else is left.
  static FakeFrame? _busy(FakeFrame frame) {
    final List<FakeFrame> children = <FakeFrame>[
      for (final FakeFrame child in frame.children) ?_busy(child),
    ];
    final int self = isIdleFrame(frame.method) ? 0 : frame.self;
    if (self == 0 && children.isEmpty) return null;
    return FakeFrame(frame.method, frame.owner, self, children);
  }

  static final RegExp _numbered = RegExp(r'^(.*?)[\s#_-]*\d+$');

  /// The name [thread] shares with its numbered siblings, or null.
  static String? threadGroupOf(String thread) {
    final RegExpMatch? match = _numbered.firstMatch(thread);
    final String base = match?.group(1)?.trim() ?? '';
    return base.isEmpty ? null : base;
  }

  /// [roots] with numbered threads of one name merged into one root,
  /// "Worker-Main (12)", their frames summed by method.
  static List<FakeFrame> groupThreads(List<FakeFrame> roots) {
    final Map<String, List<FakeFrame>> byGroup = <String, List<FakeFrame>>{};
    for (final FakeFrame root in roots) {
      final String key = threadGroupOf(root.method) ?? root.method;
      byGroup.putIfAbsent(key, () => <FakeFrame>[]).add(root);
    }
    return <FakeFrame>[
      for (final MapEntry<String, List<FakeFrame>> entry in byGroup.entries)
        if (entry.value.length < 2)
          entry.value.single
        else
          _merge('${entry.key} (${entry.value.length})', entry.value),
    ];
  }

  static FakeFrame _merge(String method, List<FakeFrame> frames) {
    final Map<String, List<FakeFrame>> byMethod = <String, List<FakeFrame>>{};
    int self = 0;
    for (final FakeFrame frame in frames) {
      self += frame.self;
      for (final FakeFrame child in frame.children) {
        byMethod.putIfAbsent(child.method, () => <FakeFrame>[]).add(child);
      }
    }
    return FakeFrame(method, frames.first.owner, self, <FakeFrame>[
      for (final MapEntry<String, List<FakeFrame>> entry in byMethod.entries)
        entry.value.length == 1
            ? entry.value.single
            : _merge(entry.key, entry.value),
    ]);
  }

  static const List<String> _plumbingClasses = <String>[
    'ForkJoin',
    'CompletableFuture',
    'ProcessorMailbox',
  ];

  /// Whether [node] is JDK or scheduler glue a chain of can fold into one
  /// row: a JDK frame, a ForkJoin, CompletableFuture or ProcessorMailbox
  /// frame, or a lambda; never a plugin's own frame.
  static bool isPlumbing(Map<String, Object?> node) {
    final String owner = node['owner'] as String? ?? '';
    if (owner != _java && owner != _minecraft) return false;
    final String method = node['method']! as String;
    if (method.startsWith('(')) return false;
    if (method.startsWith('java.') ||
        method.startsWith('jdk.') ||
        method.startsWith('sun.') ||
        method.contains(r'lambda$')) {
      return true;
    }
    final int dot = method.lastIndexOf('.');
    final String type = dot < 0 ? method : method.substring(0, dot);
    final String simple = type.substring(type.lastIndexOf('.') + 1);
    return _plumbingClasses.any(simple.startsWith);
  }

  static List<Map<String, Object?>> _childrenOf(Map<String, Object?> node) =>
      (node['children'] as List<Object?>? ?? const <Object?>[])
          .cast<Map<String, Object?>>();

  /// [node] with every chain of two or more plumbing frames, each with one
  /// child, folded into one "(N frames)" node that lists them top-down.
  static Map<String, Object?> collapsePlumbing(Map<String, Object?> node) =>
      <String, Object?>{
        ...node,
        'children': <Map<String, Object?>>[
          for (final Map<String, Object?> child in _childrenOf(node))
            _collapseChain(child),
        ],
      };

  static Map<String, Object?> _collapseChain(Map<String, Object?> start) {
    final List<Map<String, Object?>> chain = <Map<String, Object?>>[];
    Map<String, Object?> node = start;
    while (isPlumbing(node) && _childrenOf(node).length == 1) {
      chain.add(node);
      node = _childrenOf(node).single;
    }
    if (chain.length < 2) return collapsePlumbing(start);
    final List<Map<String, Object?>> rest = _childrenOf(chain.last);
    return <String, Object?>{
      'method': '(${chain.length} frames)',
      'owner': _java,
      'ownerName': _names[_java],
      'total': chain.first['total'],
      'self': chain.fold<int>(
        0,
        (int sum, Map<String, Object?> frame) => sum + (frame['self']! as int),
      ),
      'collapsed': <String>[
        for (final Map<String, Object?> frame in chain)
          frame['method']! as String,
      ],
      'children': <Map<String, Object?>>[
        for (final Map<String, Object?> child in rest) _collapseChain(child),
      ],
    };
  }

  Map<String, Object?> threadList(DateTime now, {bool idle = false}) {
    final List<FakeFrame> roots = frames(samples(now), idle: idle);
    final int total = _sum(roots);
    final Map<String, String> states = <String, String>{
      for (final (String name, String state) in _threadNames) name: state,
    };
    roots.sort((FakeFrame a, FakeFrame b) => b.total - a.total);
    return <String, Object?>{
      'threads': <Map<String, Object?>>[
        for (final FakeFrame root in roots)
          <String, Object?>{
            'name': root.method,
            'state': states[root.method] ?? 'RUNNABLE',
            'samples': root.total,
            'percent': total == 0 ? 0.0 : root.total * 100 / total,
          },
      ],
    };
  }

  /// The profile a snapshot freezes: the live routes' shapes under one
  /// object.
  Map<String, Object?> freeze(DateTime now, {bool idle = false}) =>
      <String, Object?>{
        'profiler': status(now),
        'owners': owners(now, idle: idle),
        'hot': hot(now, idle: idle),
        'tree': tree(now, minPercent: 0.1, idle: idle),
        'threads': threadList(now, idle: idle),
      };
}

/// "1,234".
String fakeCount(int value) => value.toString().replaceAllMapped(
  RegExp(r'\B(?=(\d{3})+(?!\d))'),
  (Match match) => ',',
);
