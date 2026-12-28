/// Everything the page works with, in one object that is made once.
library;

import 'dart:async';
import 'dart:typed_data';

import 'package:arcane_ui/arcane_ui.dart' show BuildContext;

import 'frame/console_scope.dart';
import 'frame/frame_state.dart';
import 'frame/place_names.dart';
import 'frame/place_view.dart';
import 'frame/stage.dart';
import 'host/react_host.dart';
import 'localization/reactor_locale.dart';
import 'localization/reactor_text.dart';
import 'localization/text/operate_text.dart';
import 'localization/text/shared_text.dart';
import 'mcp/react_mcp.dart';
import 'model/action_descriptor.dart';
import 'model/alert.dart';
import 'model/server_credential.dart';
import 'model/server_revisions.dart';
import 'routes/place.dart';
import 'routes/route_state.dart';
import 'screens/console/run_dialog.dart';
import 'service/monotonic_counter.dart';
import 'service/react_client.dart';
import 'service/relay_react_client.dart';
import 'state/action_runner.dart';
import 'state/ages_clock.dart';
import 'state/alert_desk.dart';
import 'state/alert_store.dart';
import 'state/edits.dart';
import 'state/fleet_actions.dart';
import 'state/fleet_manager.dart';
import 'state/grants.dart';
import 'state/languages.dart';
import 'state/layout_store.dart';
import 'state/live_board.dart';
import 'state/look.dart';
import 'state/messages.dart';
import 'state/network_watch.dart';
import 'state/notice_board.dart';
import 'state/notifier.dart';
import 'state/pending_board.dart';
import 'state/pending_edits.dart';
import 'state/preferences.dart';
import 'state/problem_desk.dart';
import 'state/range_pick.dart';
import 'state/sampler_watch.dart';
import 'state/server_session.dart';
import 'state/server_tags_store.dart';
import 'state/undo.dart';
import 'state/use_counts.dart';

/// It owns the state of the page and reaches the widgets through [of], which
/// never makes one of them build again: a widget follows the parts it shows
/// with a `Follow`.
final class ReactConsole {
  ReactConsole(this.host)
    : preferences = Preferences(host.kept),
      layout = LayoutStore(host.kept),
      tags = ServerTagsStore(host.kept),
      used = UseCounts(host.kept),
      ages = AgesClock(host),
      route = RouteState(host.history, fromDisk: host.fromDisk),
      fleet = FleetManager(
        storage: host.kept,
        session: host.tab,
        metricsSocket: host.metricsSocket,
        logSocket: host.logSocket,
        clientFactory: (ServerCredential server) => ReactClient(
          server,
          client: host.requests(),
          counter: MonotonicCounter(host.kept),
        ),
        relayClientFactory: (ServerCredential server) =>
            switch ((server.relayUrl, server.relayServerFingerprint)) {
              (final String url, final String fingerprint) => RelayReactClient(
                host.relay(url, fingerprint),
                server,
                inflate: host.inflate,
                counter: MonotonicCounter(host.kept),
              ),
              _ => null,
            },
      );

  /// The one that [context] is in.
  static ReactConsole of(BuildContext context) => ConsoleScope.of(context);

  final ReactHost host;
  final Messages messages = Messages();
  late final FrameState frame = FrameState(layout);

  /// Theme, and Simple or Advanced.
  final Preferences preferences;
  final LayoutStore layout;
  final ServerTagsStore tags;

  /// How often each action was run, and what the search opened last.
  final UseCounts used;

  /// Tells when ages may read differently.
  final AgesClock ages;
  final RouteState route;

  /// The saved servers with their sessions.
  final FleetManager fleet;
  late final AlertStore _marks = AlertStore(host.kept);

  late final Look look = Look(host, preferences);
  late final Languages languages = Languages(host, messages);

  /// Pairs, forgets, imports and exports servers.
  late final FleetActions pairings = FleetActions(
    fleet: fleet,
    tags: tags,
    alerts: _marks,
  );

  /// What every server said last.
  late final LiveBoard live = LiveBoard(fleet, host.beat);
  late final AlertDesk alerts = AlertDesk(
    fleet: fleet,
    live: live,
    store: _marks,
  );
  late final PendingBoard pending = PendingBoard(fleet, host.warnBeforeClose);
  late final NetworkWatch network = NetworkWatch(fleet, live, host);
  late final ServerRoles roles = ServerRoles(fleet);

  /// Whether the profiler of the server on screen runs.
  late final SamplerWatch sampler = SamplerWatch(live, host);
  late final NoticeBoard notices = NoticeBoard(
    fleet: fleet,
    live: live,
    alerts: alerts,
    pending: pending,
    route: route,
    layout: layout,
    keeps: () => host.keeps,
  );

  /// Queues actions and says what became of them.
  late final ActionRunner runs = ActionRunner(route, messages, used);

  /// What shows in the middle of the page.
  late final Stage stage = Stage(this);

  /// The access of programs on this computer.
  late final ReactMcp mcp = ReactMcp(this);

  final Map<String, PlaceModel> _models = <String, PlaceModel>{};
  final Map<String, ProblemDesk> _problems = <String, ProblemDesk>{};
  StreamSubscription<String>? _keptChanges;
  bool _disposed = false;

  /// Before the first draw: the language, every connection and the place that
  /// the address names.
  Future<void> start() async {
    pairings;
    await languages.start();
    if (_disposed) return;
    _keptChanges = host.keptChanges.listen(_takeOver);
    fleet.addListener(_dropForgotten);
    languages.addListener(_onLanguage);
    for (final Watchable each in _described) {
      each.addListener(_describe);
    }
    notices;
    network;
    mcp;
    stage.start();
    _describe();
  }

  /// The server of the place that shows.
  ServerSession? get server => stage.server;

  /// The model of [view], the same one until its server is forgotten or
  /// paired again.
  M modelOf<M extends PlaceModel>(PlaceView<M> view, ServerSession? server) =>
      _models.putIfAbsent(
        '${server?.key ?? ''} ${view.runtimeType}',
        () => view.create(this, server),
      ) as M;

  /// What is wrong with [server], from its alerts and its incidents.
  ProblemDesk problemsOf(ServerSession server) => _problems.putIfAbsent(
    server.key,
    () => ProblemDesk(server, alerts, live, host),
  );

  /// Asks what [action] needs to know, or runs it at once when that is
  /// nothing. [asks] opens the dialog for those too.
  void runAction(
    ServerSession server,
    ActionDescriptor action, {
    Map<String, Object?> values = const <String, Object?>{},
    bool asks = false,
  }) {
    if (asks || asksFirst(action)) {
      messages.layer.open(
        (void Function() close) =>
            RunDialog(server, action, values: values, onClose: close),
      );
    } else {
      runs.run(server, action, values: values).ignore();
    }
  }

  /// Puts [chosen] aside and offers to take it back.
  void acknowledge(List<FleetAlert> chosen) {
    if (chosen.isEmpty) return;
    final Undo undo = alerts.acknowledge(chosen);
    messages.done(
      'acknowledge',
      chosen.length == 1
          ? reactorText(SharedText.toastAcknowledged, <String, Object?>{
              'title': chosen.single.title,
              'server': shortName(chosen.single.serverName),
            })
          : reactorText(SharedText.toastManyAcknowledged, <String, Object?>{
              'count': chosen.length,
            }),
      undo: undo,
    );
  }

  /// Whether the edits of [server] may be sent now. The configuration takes an
  /// admin, everything else an operator.
  Grant maySave(ServerSession server) {
    if (server.edits.countOf(RevisionKind.worlds) > 0) {
      if (server.worlds.contradicted case final String world) {
        return Refused(
          reactorText(OperateText.worldsContradict, <String, Object?>{
            'world': shortName(world),
          }),
        );
      }
    }
    return grantFor(
      server,
      server.edits.countOf(RevisionKind.config) > 0
          ? Need.administer
          : Need.operate,
    );
  }

  /// Saves every edit of the Tuning of a server. What fails stays, with its
  /// reason beside it. The text of an API pack is saved in its own editor.
  Future<SaveResult> save(String serverId) async {
    final ServerSession? server = fleet.sessionFor(serverId);
    if (server == null) return SaveResult.nothing;
    final TuningEdits edits = server.edits;
    if (edits.saving) return edits.save();
    if (edits.count == 0) return SaveResult.nothing;
    // A shortcut and the strip of another place get here as well.
    if (maySave(server) case Refused(:final String reason)) {
      messages.failed(
        'edits $serverId',
        reactorText(SharedText.toastNotSaved),
        reason: reason,
      );
      return SaveResult(saved: 0, failed: edits.count);
    }
    final SaveResult result = await edits.save();
    if (_disposed) return result;
    if (result.failed > 0) {
      messages.failed(
        'edits $serverId',
        result.saved == 0
            ? reactorText(SharedText.toastNotSaved)
            : reactorText(SharedText.toastPartlySaved, <String, Object?>{
                'count': result.saved,
                'all': result.saved + result.failed,
              }),
        error: result.error,
      );
    } else if (result.saved > 0) {
      messages.done(
        'edits $serverId',
        _counted(result.saved, SharedText.toastOneSaved, SharedText.toastSaved),
      );
    }
    return result;
  }

  /// Gives up every edit of the Tuning of a server, and offers to take that
  /// back.
  void discard(String serverId) {
    final TuningEdits? edits = fleet.sessionFor(serverId)?.edits;
    if (edits == null || edits.saving || edits.count == 0) return;
    final int count = edits.count;
    messages.done(
      'edits $serverId',
      _counted(count, SharedText.toastOneDiscarded, SharedText.toastDiscarded),
      undo: edits.discard(),
    );
  }

  static String _counted(int count, SharedText one, SharedText many) =>
      count == 1
      ? reactorText(one)
      : reactorText(many, <String, Object?>{'count': count});

  /// Switches between Simple and Advanced from outside of Settings.
  void showMode(ReactorMode mode) {
    final ReactorMode before = preferences.mode;
    if (mode == before) return;
    preferences.mode = mode;
    messages.done(
      'mode',
      reactorText(switch (mode) {
        ReactorMode.simple => SharedText.toastSimpleOn,
        ReactorMode.advanced => SharedText.toastAdvancedOn,
      }),
      undo: Undo(() => preferences.mode = before),
    );
  }

  /// Copies [text] and says so. [name] stands for a text that is too long to
  /// repeat.
  Future<void> copy(String text, {String? name}) async {
    final String shown = shortName(name ?? text);
    final bool copied = await host.copyText(text);
    if (_disposed) return;
    final Map<String, Object?> values = <String, Object?>{'text': shown};
    copied
        ? messages.done('copy', reactorText(SharedText.toastCopied, values))
        : messages.failed(
            'copy',
            reactorText(SharedText.toastNotCopied, values),
          );
  }

  /// Hands a file to the browser and says what came of it.
  Future<bool> saveFile(String name, String type, Uint8List bytes) async {
    final bool saved = await host.saveFile(name, type, bytes);
    if (_disposed) return saved;
    final Map<String, Object?> values = <String, Object?>{
      'name': shortName(name),
    };
    saved
        ? messages.done('file', reactorText(SharedText.toastFileSaved, values))
        : messages.failed(
            'file',
            reactorText(SharedText.toastFileFailed, values),
          );
    return saved;
  }

  void _dropForgotten() {
    final Set<String> keys = <String>{
      for (final ServerSession session in fleet.sessions) session.key,
    };
    _models.removeWhere((String key, PlaceModel model) {
      final String server = key.substring(0, key.indexOf(' '));
      if (server.isEmpty || keys.contains(server)) return false;
      // The stage would come too late: it cannot close what is disposed.
      if (stage.shown case ShownPlace(model: final PlaceModel open)
          when identical(open, model)) {
        model.close();
      }
      model.dispose();
      return true;
    });
    _problems.removeWhere((String key, ProblemDesk desk) {
      if (keys.contains(key)) return false;
      desk.dispose();
      return true;
    });
  }

  void _onLanguage() {
    alerts.retell();
    _describe();
  }

  /// Another tab has written [key].
  void _takeOver(String key) {
    switch (key) {
      case FleetManager.storageKey:
        fleet.reload();
      case ServerTagsStore.storageKey:
        tags.reload();
      case AlertStore.ackedKey ||
          AlertStore.resolvedKey ||
          AlertStore.thresholdsKey:
        alerts.reload();
      case Preferences.themeKey || Preferences.modeKey:
        preferences.reload();
      case LayoutStore.storageKey:
        layout.reload();
      case chartRangeStorageKey:
        fleet.ranges.reload();
      case reactorLocaleStorageKey:
        languages.reload();
    }
  }

  List<Watchable> get _described => <Watchable>[look, alerts, route, fleet];

  /// The title counts the open problems, so that a tab in the background
  /// shows them. It follows its sources at once: nothing is drawn there.
  void _describe() {
    if (_disposed) return;
    final ReactorLocaleDefinition language = languages.current;
    final Place place = route.place;
    final ServerSession? server = place is ServerPlace
        ? fleet.sessionFor(place.serverId)
        : null;
    final int count = alerts.open.length;
    host.describe(
      PageDescription(
        languageTag: language.languageTag,
        title: <String>[
          if (count > 0) '($count) ',
          placeOf(placeName(place, server: server), server),
          ' \u00b7 ',
          reactorText(SharedText.appTitle),
        ].join(),
        description: reactorText(SharedText.appDescription),
        manifest: 'manifests/${language.code}.webmanifest',
        rightToLeft: language.rtl,
        dark: look.dark,
      ),
    );
  }

  void dispose() {
    if (_disposed) return;
    _disposed = true;
    _keptChanges?.cancel().ignore();
    fleet.removeListener(_dropForgotten);
    languages.removeListener(_onLanguage);
    for (final Watchable each in _described) {
      each.removeListener(_describe);
    }
    mcp.dispose();
    stage.dispose();
    for (final PlaceModel model in _models.values) {
      model.dispose();
    }
    for (final ProblemDesk desk in _problems.values) {
      desk.dispose();
    }
    notices.dispose();
    sampler.dispose();
    network.dispose();
    pending.dispose();
    roles.dispose();
    alerts.dispose();
    live.dispose();
    pairings.dispose();
    fleet.dispose();
    route.dispose();
    look.dispose();
    languages.dispose();
    ages.dispose();
    messages.dispose();
    frame.dispose();
  }
}
