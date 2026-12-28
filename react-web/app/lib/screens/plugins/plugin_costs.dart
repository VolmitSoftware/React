import 'dart:math' as math;

import 'package:clock/clock.dart';

import '../../console.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/owner_cost.dart';
import '../../model/owner_info.dart';
import '../../model/server_snapshot.dart';
import '../../plot/share_bar.dart';
import '../../plot/share_layout.dart';
import '../../service/client_interfaces.dart';
import '../../service/react_exceptions.dart';
import '../../state/notifier.dart';
import '../../state/owner_cost_controller.dart';
import '../../state/server_session.dart';

/// A kind of work with its colour, the same in every row.
typedef KindColor = ({String id, String label, int color});

/// What one plugin costs.
typedef PluginCost = ({
  double msPerSecond,
  double share,
  Map<String, double> kinds,
});

/// What the plugins of one server cost, from the server's own split by kind
/// of work, or on an older server from the live values.
final class PluginCosts extends Notifier {
  PluginCosts(this._console, this._server);

  final ReactConsole _console;
  final ServerSession _server;

  OwnerCostController? _asked;
  bool _hears = false;
  Map<String, PluginCost> _costs = const <String, PluginCost>{};
  double _total = 0;
  double _highest = 0;
  bool _known = false;
  bool _split = false;
  OwnerCostBreakdown? _seen;
  DateTime? _readAt;

  /// Answers in this visit in which nothing had a cost yet.
  int _blank = 0;

  /// The kinds in the order in which they got their colours.
  final List<String> _colored = <String>[];
  Map<String, String> _labels = const <String, String>{};

  static const int _colors = kShareColors - 1;

  double get total => _total;

  /// Whether there is any cost to show.
  bool get known => _known;

  /// Whether the costs are split by kind.
  bool get split => _split;

  /// The server has started to measure, and its first window is not over.
  bool get measuring =>
      !_known && _asked?.error == null && _blank < 3 && _server.supportsCost;

  /// Null while the last try to read them went well.
  Object? get error => _split && !_tooOld ? _asked?.error : null;
  DateTime? get readAt => _readAt;
  Future<void> now() async => _asked?.load();

  bool get _tooOld => _asked?.error is ReactNotFound;

  PluginCost? of(OwnerInfo owner) =>
      owner.includedIn == null ? _costs[owner.id] : null;

  /// The kinds that have a colour, and those that have none as one.
  List<KindColor> get legend => <KindColor>[
    for (final (int index, String kind) in _colored.indexed)
      (id: kind, label: _labels[kind] ?? kind, color: index),
    if (_labels.length > _colored.length) _rest,
  ];

  static KindColor get _rest => (
    id: SharePart.other,
    label: reactorText(SharedText.chartOther),
    color: _colors,
  );

  int colorOf(String kind) {
    final int index = _colored.indexOf(kind);
    return index < 0 ? _colors : index;
  }

  String labelOf(String kind) => _labels[kind] ?? kind;

  /// The cost of [owner] by kind. The costliest plugin fills the bar, so that
  /// all rows have one scale.
  List<SharePart> partsOf(OwnerInfo owner) {
    final PluginCost? cost = of(owner);
    if (cost == null || _highest <= 0) return const <SharePart>[];
    if (cost.kinds.isEmpty) {
      return <SharePart>[
        if (cost.msPerSecond > 0)
          SharePart(
            id: SharePart.other,
            label: owner.name,
            share: cost.msPerSecond / _highest,
            color: _colors,
          ),
      ];
    }
    double rest = 0;
    final List<SharePart> parts = <SharePart>[];
    for (final String kind in _colored) {
      final double value = cost.kinds[kind] ?? 0;
      if (value <= 0) continue;
      parts.add(
        SharePart(
          id: kind,
          label: labelOf(kind),
          share: value / _highest,
          color: colorOf(kind),
        ),
      );
    }
    for (final MapEntry<String, double> kind in cost.kinds.entries) {
      if (!_colored.contains(kind.key)) rest += kind.value;
    }
    if (rest > 0) {
      parts.add(
        SharePart(
          id: SharePart.other,
          label: _rest.label,
          share: rest / _highest,
          color: _colors,
        ),
      );
    }
    return parts;
  }

  void open() {
    if (_hears) return;
    _hears = true;
    final IOwnerClient? client = _server.clientAs<IOwnerClient>();
    if (client != null) {
      (_asked ??= OwnerCostController(client)).addListener(_look);
    }
    _console.live.watch(_server.serverId).addListener(_live);
    _server.owners.addListener(_live);
    _look();
  }

  void close() {
    if (!_hears) return;
    _hears = false;
    _asked?.removeListener(_look);
    _console.live.watch(_server.serverId).removeListener(_live);
    _server.owners.removeListener(_live);
  }

  /// The live values matter only where the server does not split its costs.
  void _live() {
    if (!_split) _look();
  }

  void _look() {
    final OwnerCostBreakdown? data = _asked?.data;
    if (data != null) {
      if (!identical(data, _seen)) {
        _seen = data;
        _readAt = clock.now();
        _take(data);
      }
    } else if (_asked?.error != null) {
      _takeLive();
    }
    if (!disposed) notifyListeners();
  }

  void _take(OwnerCostBreakdown data) {
    _split = true;
    _total = data.totalMsPerSecond;
    _costs = <String, PluginCost>{
      for (final OwnerCostEntry owner in data.owners)
        owner.id: (
          msPerSecond: owner.msPerSecond,
          share: owner.share,
          kinds: owner.kinds,
        ),
    };
    _highest = _most();
    if (_highest <= 0) _blank++;
    _known = _highest > 0 || _blank >= 3;
    _labels = <String, String>{
      for (final OwnerCostKind kind in data.kinds) kind.kind: kind.label,
    };
    final List<OwnerCostKind> fresh =
        <OwnerCostKind>[
          for (final OwnerCostKind kind in data.kinds)
            if (kind.msPerSecond > 0 && !_colored.contains(kind.kind)) kind,
        ]..sort(
          (OwnerCostKind a, OwnerCostKind b) =>
              b.msPerSecond.compareTo(a.msPerSecond),
        );
    // Whoever has a colour keeps it for the visit.
    _colored.addAll(<String>[
      for (final OwnerCostKind kind in fresh.take(
        math.max(0, _colors - _colored.length),
      ))
        kind.kind,
    ]);
  }

  void _takeLive() {
    final ServerSnapshot? snapshot = _console.live
        .server(_server.serverId)
        ?.snapshot;
    final List<OwnerInfo>? owners = _server.owners.owners;
    if (snapshot == null || owners == null) return;
    _costs = <String, PluginCost>{
      for (final OwnerCost cost in ownerCosts(owners, snapshot.byId))
        if (cost.msPerSecond case final double ms)
          cost.owner.id: (
            msPerSecond: ms,
            share: cost.share,
            kinds: const <String, double>{},
          ),
    };
    _total = _costs.values.fold(
      0,
      (double sum, PluginCost cost) => sum + cost.msPerSecond,
    );
    _highest = _most();
    _known = _costs.isNotEmpty;
  }

  double _most() => _costs.values.fold(
    0,
    (double most, PluginCost cost) => math.max(most, cost.msPerSecond),
  );

  @override
  void dispose() {
    close();
    _asked?.dispose();
    super.dispose();
  }
}

extension on ServerSession {
  bool get supportsCost => supports<IOwnerClient>();
}
