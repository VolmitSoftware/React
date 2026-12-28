import '../../console.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/control_item.dart';
import '../../service/react_exceptions.dart';
import '../../state/control_list_controller.dart';
import '../../state/grants.dart';
import '../../state/loads.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../state/undo.dart';
import 'feature_rows.dart';
import 'joined_loads.dart';
import 'switch_run.dart';

/// The features and tweaks of one server in one list.
final class FeaturesModel extends Notifier {
  FeaturesModel(this.console, this.server);

  final ReactConsole console;
  final ServerSession server;

  late final Loads loads = JoinedLoads(<Loads>[server.features, server.tweaks]);

  FeatureKind _kind = FeatureKind.all;
  String _query = '';
  List<FeatureRow> _rows = const <FeatureRow>[];
  List<FeatureGroup> _groups = const <FeatureGroup>[];
  Set<String> _shown = const <String>{};
  final Set<String> _open = <String>{};
  final Set<String> _folded = <String>{};
  final Set<String> _touched = <String>{};
  SwitchRun? _run;
  bool _hears = false;
  int _version = 0;

  FeatureKind get kind => _kind;

  /// Another number after each change of what shows.
  int get version => _version;

  /// What shows. A row stays when it is switched, also under a filter that it
  /// no longer passes, until the person comes back or changes the filter.
  List<FeatureGroup> get groups => _groups;

  int get count => _rows.length;
  int get on => _rows.where((FeatureRow row) => row.item.enabled).length;
  Iterable<FeatureRow> get shown => _rows.where(_shows);

  SwitchRun? get run => _run;

  bool isOpen(FeatureRow row) => _open.contains(row.key);
  bool isFolded(FeatureGroup group) => _folded.contains(group.category);

  Grant get grant => grantFor(server, Need.operate);

  ControlListController listOf(FeatureRow row) =>
      row.tweak ? server.tweaks : server.features;

  /// Null unless what shows could not be read again.
  StaleMark? get stale => switch ((loads.hasValue, loads.error, loads.readAt)) {
    (true, final Object error, final DateTime at) => StaleMark(
      readAt: at,
      error: error,
      retry: () => loads.now().ignore(),
    ),
    _ => null,
  };

  void open(FeatureKind kind, String query) {
    final bool came = !_hears;
    if (came) {
      _hears = true;
      loads.addListener(_look);
    }
    if (!came && kind == _kind && query == _query) return;
    _kind = kind;
    _query = query;
    _read();
    _choose();
    _tell();
  }

  void close() {
    if (!_hears) return;
    _hears = false;
    loads.removeListener(_look);
  }

  void _look() {
    final Set<String> before = _keys;
    _read();
    final Set<String> now = _keys;
    if (now.length != before.length || !now.containsAll(before)) _choose();
    _arrange();
    _tell();
  }

  Set<String> get _keys => <String>{
    for (final FeatureRow row in _rows) row.key,
  };

  void _read() {
    List<FeatureRow> rowsOf(ControlListController list) => <FeatureRow>[
      for (final ControlItem item in list.items)
        FeatureRow(
          item,
          tweak: list.isTweaks,
          edits: list.editsOf(item.id),
          moved: list.movedIn(item.id),
        ),
    ];
    _rows = <FeatureRow>[...rowsOf(server.features), ...rowsOf(server.tweaks)];
  }

  void _choose() {
    _shown = featuresShown(
      _rows,
      kind: _kind,
      query: _query,
      touched: _touched,
    );
    _arrange();
  }

  bool _shows(FeatureRow row) => _shown.contains(row.key);

  void _arrange() => _groups = featureGroups(shown);

  void _tell() {
    if (disposed) return;
    _version++;
    notifyListeners();
  }

  void toggleOpen(FeatureRow row) {
    if (!_open.remove(row.key)) _open.add(row.key);
    _tell();
  }

  void toggleFold(FeatureGroup group) {
    if (!_folded.remove(group.category)) _folded.add(group.category);
    _tell();
  }

  /// Opens the settings of the feature [id].
  void unfold(String id) {
    if (_open.add(FeatureRow.keyOf(id, tweak: false))) _tell();
  }

  void stage(FeatureRow row, String key, Object? value) {
    _touched.add(row.key);
    listOf(row).stageKnob(row.item.id, key, value);
  }

  /// Marks exactly these as what was changed last, for the filter.
  void touch(Iterable<String> featureIds) {
    _touched
      ..clear()
      ..addAll(<String>[
        for (final String id in featureIds) FeatureRow.keyOf(id, tweak: false),
      ]);
  }

  /// Writes at once, shows it before the answer, and offers to take it back.
  Future<void> toggle(FeatureRow row, bool on) async {
    if (grant is! Allowed) return;
    _touched.add(row.key);
    final Object? error = await listOf(row).toggle(row.item.id, on);
    if (disposed) return;
    final String message = 'switch ${server.serverId} ${row.key}';
    final Map<String, Object?> name = <String, Object?>{'name': row.item.name};
    if (error != null) {
      console.messages.failed(
        message,
        reactorText(OperateText.switchFailed, name),
        error: error,
      );
      return;
    }
    console.messages.done(
      message,
      reactorText(on ? OperateText.switchedOn : OperateText.switchedOff, name),
      undo: Undo(() => toggle(row, !on).ignore()),
    );
  }

  /// Those that show and would change, for "Turn off the 12 shown".
  List<FeatureRow> toSwitch({required bool on}) => <FeatureRow>[
    for (final FeatureRow row in shown)
      if (row.item.enabled != on) row,
  ];

  /// Switches everything that shows, one after the other. Undo puts each one
  /// back that it has changed, and no other.
  void switchShown({required bool on}) =>
      _switch(SwitchRun(toSwitch(on: on), on: on)).ignore();

  void stop() {
    _run?.stopped = true;
    _tell();
  }

  Future<void> _switch(SwitchRun run) async {
    if (_run != null || run.rows.isEmpty) return;
    _run = run;
    _tell();
    final List<FeatureRow> changed = <FeatureRow>[];
    Object? reason;
    int failed = 0;
    for (final FeatureRow row in run.rows) {
      if (run.stopped || disposed) break;
      if (grant is! Allowed) {
        // Nothing is sent without a connection, and none of the rest was.
        failed += run.rows.length - run.done;
        reason ??= const ReactUnavailable();
        break;
      }
      final Object? error = await listOf(row).toggle(row.item.id, run.on);
      if (disposed) return;
      if (error == null) {
        changed.add(row);
        _touched.add(row.key);
      } else {
        failed++;
        reason ??= error;
      }
      run.done++;
      _tell();
    }
    _run = null;
    _tell();
    _report(run, changed, failed, reason);
  }

  void _report(
    SwitchRun run,
    List<FeatureRow> changed,
    int failed,
    Object? reason,
  ) {
    final String message = 'switches ${server.serverId}';
    void putBack() =>
        _switch(SwitchRun(changed, on: !run.on, back: true)).ignore();
    if (failed > 0) {
      console.messages.failed(
        message,
        run.back
            ? reactorText(OperateText.switchesNotBack, <String, Object?>{
                'count': failed,
              })
            : reactorText(
                run.on
                    ? OperateText.switchesPartlyOn
                    : OperateText.switchesPartlyOff,
                <String, Object?>{'count': changed.length, 'failed': failed},
              ),
        error: reason,
        retry: changed.isEmpty || run.back
            ? null
            : MessageAction(reactorText(SharedText.frameUndo), putBack),
      );
    } else if (changed.isNotEmpty && !run.back) {
      console.messages.done(
        message,
        reactorText(
          run.on ? OperateText.switchesOn : OperateText.switchesOff,
          <String, Object?>{'count': changed.length},
        ),
        undo: Undo(putBack),
      );
    }
  }

  @override
  void dispose() {
    close();
    _run?.stopped = true;
    super.dispose();
  }
}
