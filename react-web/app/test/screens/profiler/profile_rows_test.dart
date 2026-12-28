import 'package:react_web/model/call_tree.dart';
import 'package:react_web/model/profiler.dart';
import 'package:react_web/screens/profiler/profile_source.dart';
import 'package:react_web/screens/profiler/profile_words.dart';
import 'package:react_web/screens/profiler/tree_rows.dart';
import 'package:test/test.dart';

ProfilerNode node(
  String method,
  int total, {
  int self = 0,
  List<ProfilerNode> children = const <ProfilerNode>[],
  List<String> collapsed = const <String>[],
}) => ProfilerNode(
  method: method,
  owner: 'Iris',
  ownerName: 'Iris',
  total: total,
  self: self,
  children: children,
  collapsed: collapsed,
);

const String tick = 'art.arcane.iris.Engine.tick';
const String noise = 'art.arcane.iris.Noise.sample';

/// [noise] stands in two places, busier in the second one.
final List<ProfilerNode> roots = <ProfilerNode>[
  node(
    'Server thread',
    100,
    children: <ProfilerNode>[
      node(tick, 30, children: <ProfilerNode>[node(noise, 10, self: 10)]),
      node(
        '(2 frames)',
        60,
        collapsed: const <String>['java.lang.Thread.run', 'java.lang.Run.go'],
        children: <ProfilerNode>[node(noise, 60, self: 60)],
      ),
    ],
  ),
];

ProfileData profile({
  List<ProfilerHotMethod> hot = const <ProfilerHotMethod>[],
}) => ProfileData(
  status: ProfilerStatus.idle,
  owners: ProfilerOwners.empty,
  hot: ProfilerHot(100, hot),
  tree: ProfilerTree(100, roots),
  threads: const <ProfilerThread>[],
);

void main() {
  group('the way to a method', () {
    test('leads to its busiest place', () {
      final List<String> way = hottestWay(roots, noise)!;
      expect(way, hasLength(3));
      expect(way[1], contains('(2 frames)'));
      expect(way.last, endsWith(noise));
    });

    test('is none for a method that the tree has not', () {
      expect(hottestWay(roots, 'a.B.c'), isNull);
    });
  });

  group('the share of a method', () {
    test('comes from the list of methods', () {
      final ({double self, double total}) share = methodShare(
        profile(
          hot: const <ProfilerHotMethod>[
            ProfilerHotMethod(
              method: noise,
              owner: 'Iris',
              ownerName: 'Iris',
              self: 70,
              total: 71,
              selfPercent: 70,
              totalPercent: 71,
            ),
          ],
        ),
        noise,
      );
      expect((share.self, share.total), (70, 71));
    });

    test('comes from the tree for one that is not in the list', () {
      final ({double self, double total}) share = methodShare(profile(), noise);
      expect((share.self, share.total), (70, 70));
    });

    test('counts a method that calls itself once', () {
      final ProfileData own = ProfileData(
        status: ProfilerStatus.idle,
        owners: ProfilerOwners.empty,
        hot: ProfilerHot.empty,
        tree: ProfilerTree(100, <ProfilerNode>[
          node(
            'main',
            100,
            children: <ProfilerNode>[
              node(
                tick,
                40,
                self: 10,
                children: <ProfilerNode>[node(tick, 30, self: 30)],
              ),
            ],
          ),
        ]),
        threads: const <ProfilerThread>[],
      );
      final ({double self, double total}) share = methodShare(own, tick);
      expect((share.self, share.total), (40, 40));
    });
  });

  group('the rows of the tree', () {
    List<TreeRow> rowsOf(
      TreeRows rows, {
      required Set<String> open,
      Set<String> unfolded = const <String>{},
      String query = '',
    }) => rows.of(
      roots,
      samples: 100,
      open: open,
      unfolded: unfolded,
      query: query,
    );

    final String thread = callTreeKey('', roots.first);
    final String folded = callTreeKey(thread, roots.first.children.last);

    test('a folded row lists its frames under it and over its children', () {
      final List<TreeRow> rows = rowsOf(
        TreeRows(),
        open: <String>{thread, folded},
        unfolded: <String>{folded},
      );
      final int at = rows.indexWhere((TreeRow row) => row.folds);
      expect(rows[at].isMethod, isFalse);
      expect(
        rows.skip(at + 1).take(2).map((TreeRow row) => row.frame),
        <String>['java.lang.Thread.run', 'java.lang.Run.go'],
      );
      expect(rows[at + 1].depth, rows[at].depth + 1);
      expect(rows[at + 1].open, isNull);
      expect(rows[at + 3].call.node.method, noise);
    });

    test('a row keeps its id while others open over it', () {
      final TreeRows rows = TreeRows();
      final String before = rowsOf(
        rows,
        open: <String>{thread},
      ).firstWhere((TreeRow row) => row.call.node.method == tick).id;
      final String after = rowsOf(
        rows,
        open: <String>{thread, folded},
      ).firstWhere((TreeRow row) => row.call.node.method == tick).id;
      expect(after, before);
    });

    test('are made once for the same state', () {
      final TreeRows rows = TreeRows();
      final Set<String> open = <String>{thread};
      expect(rowsOf(rows, open: open), same(rowsOf(rows, open: open)));
    });

    test('a filter shows the way to each hit', () {
      final List<TreeRow> rows = rowsOf(
        TreeRows(),
        open: const <String>{},
        query: 'engine',
      );
      expect(rows.map((TreeRow row) => row.call.node.method), <String>[
        'Server thread',
        tick,
      ]);
      expect(rows.last.call.match, isTrue);
    });
  });

  test('says how long the sampler has run', () {
    expect(runText(42900), '42 s');
    expect(runText(312000), '5 min 12 s');
    expect(runText(3720000), '1 h 2 min');
  });

  test('names a frame without its package, and what a row folds', () {
    expect(nodeName(node(noise, 1)), 'Noise.sample');
    expect(nodeName(node(ProfilerNode.otherMethod, 1)), 'Other');
    expect(nodeName(roots.first.children.last), '(2 frames)');
    expect(samplesText(1), '1 sample');
    expect(samplesText(4210), '4,210 samples');
  });
}
