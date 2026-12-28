import 'dart:async';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/profiler.dart';
import '../../model/snapshot.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../service/react_exceptions.dart';
import '../../state/grants.dart';
import '../../state/messages.dart';
import '../../state/notifier.dart';
import '../../state/profiler_view.dart';
import '../../state/server_session.dart';
import '../../ui/gate.dart' show grantSources;
import '../snapshots/snapshot_saver.dart';
import 'live_profile.dart';
import 'profile_words.dart';

/// The sampler of one server and its profile. A server has one sampler, so
/// starting, stopping and clearing are always about all of it.
final class ProfilerModel extends PlaceModel {
  ProfilerModel(this.console, this.server)
    : saver = SnapshotSaver(console, server) {
    if (server.clientAs<IProfilerClient>() case final IProfilerClient client) {
      source = LiveProfile(
        client,
        storage: console.host.kept,
        sight: console.host,
        identity: server.identity,
        onAll: () => showOwner(null),
        onView: (ProfileViewKind view) {
          console.frame.arrive();
          showView(view);
        },
        onDetails: () => console.frame.showDock(dock),
      );
    }
  }

  /// The dock of the live profile and of a saved one.
  static const String dock = 'profiler';

  static const List<int> intervals = <int>[1, 2, 5, 10, 20, 50, 100];
  static const List<int> limits = <int>[1, 5, 10, 30, 60];

  final ReactConsole console;
  final ServerSession server;
  final SnapshotSaver saver;

  /// Null when the way to this server has no profiler.
  LiveProfile? source;

  /// How the next start samples.
  int _interval = 10;
  ProfilerThreads _threads = ProfilerThreads.server;
  int _limit = 10;
  bool _open = false;

  int get interval => _interval;
  ProfilerThreads get threads => _threads;

  /// In minutes.
  int get limit => _limit;

  ProfilerStatus? get status => source?.status;
  bool get running => status?.running ?? false;
  int get samples => status?.samples ?? 0;

  /// A server from before the profiler does not know its address.
  bool get offered => switch (source) {
    final LiveProfile source =>
      source.status != null ||
          source.control.error == null ||
          reactErrorKind(source.control.error!) != ReactErrorKind.notFound,
    null => false,
  };

  @override
  List<Watchable> get watches => <Watchable>[
    ?source,
    saver,
    server.identity,
    console.frame,
    ...grantSources(console, server),
  ];

  @override
  Object? get headerState => (
    offered,
    source?.view,
    source?.only,
    server.identity.modded,
    leadText,
    samples,
    source?.control.busy,
    saver.busy,
    refusal,
    staleError,
    console.frame.fit == FrameFit.phone,
  );

  @override
  Object? get dockState => (offered, console.frame.fit == FrameFit.phone);

  /// Why this person cannot start or stop it, null when they can.
  String? get refusal => switch (grantFor(server, Need.operate)) {
    Allowed() => null,
    Refused(:final String reason) => reason,
  };

  /// Why what shows is not from now, null when it is.
  Object? get staleError => status == null ? null : source?.control.error;

  String? get leadText {
    final ProfilerStatus? status = this.status;
    if (status == null) return null;
    final String text = status.running
        ? reactorText(CodeText.profilerRunningFor, <String, Object?>{
            'time': runText(status.durationMs),
          })
        : status.samples == 0
        ? reactorText(CodeText.profilerOff)
        : reactorText(CodeText.profilerOffKept, <String, Object?>{
            'time': runText(status.durationMs),
          });
    return source!.control.refresh == ProfilerRefresh.paused
        ? '$text, ${reactorText(CodeText.profilerUpdatesPaused)}'
        : text;
  }

  @override
  void open(ProfilerPlace place) {
    final LiveProfile? source = this.source;
    if (source == null) return;
    source
      ..narrow(place.owner)
      ..view = place.view;
    if (_open) return;
    _open = true;
    source
      ..addListener(_tell)
      ..start();
  }

  @override
  void close() {
    _open = false;
    source
      ?..removeListener(_tell)
      ..stop();
  }

  /// The mark beside the name of this place knows it from here first.
  void _tell() {
    if (status case final ProfilerStatus status) {
      console.sampler.tell(server.serverId, status);
    }
  }

  void showView(ProfileViewKind view) => console.route.change(
    ProfilerPlace(server.serverId, view: view, owner: source?.only?.$1),
  );

  /// Narrows the views to one plugin, in the list of its methods when the
  /// plugins themselves show.
  void showOwner(String? owner) {
    final ProfileViewKind view = source?.view ?? ProfileViewKind.plugins;
    console.route.change(
      ProfilerPlace(
        server.serverId,
        view: owner != null && view == ProfileViewKind.plugins
            ? ProfileViewKind.methods
            : view,
        owner: owner,
      ),
    );
  }

  void chooseInterval(int interval) {
    _interval = interval;
    notifyListeners();
  }

  void chooseThreads(ProfilerThreads threads) {
    _threads = threads;
    notifyListeners();
  }

  void chooseLimit(int limit) {
    _limit = limit;
    notifyListeners();
  }

  Future<void> start() => _command(
    ProfilerStart(
      intervalMs: _interval,
      threads: _threads,
      maxSeconds: _limit * 60,
    ),
    CodeText.profilerNotStarted,
  );

  Future<void> stop() =>
      _command(const ProfilerStop(), CodeText.profilerNotStopped);

  /// The server deletes them, so it asks first.
  Future<void> clear() async {
    final bool agreed = await console.messages.ask(
      Question(
        reactorText(CodeText.profilerClearTitle, <String, Object?>{
          'samples': samplesText(samples),
        }),
        action: reactorText(SharedText.frameClear),
        danger: true,
      ),
    );
    if (!agreed || disposed || refusal != null) return;
    await _command(const ProfilerReset(), CodeText.profilerNotCleared);
  }

  Future<void> _command(ProfilerCommand command, CodeText failure) async {
    final ProfilerViewController? control = source?.control;
    if (control == null || control.busy) return;
    final bool taken = await control.command(command);
    if (taken || disposed) return;
    if (control.commandError case final Object error) {
      console.messages.failed('profiler', reactorText(failure), error: error);
    }
  }

  Future<void> saveSnapshot() => saver.save(const SnapshotRequest.profile());

  @override
  void dispose() {
    if (disposed) return;
    source?.dispose();
    saver.dispose();
    super.dispose();
  }
}
