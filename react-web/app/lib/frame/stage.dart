import '../console.dart';
import '../model/alert.dart';
import '../routes/place.dart';
import '../state/connection_manager.dart';
import '../state/server_live.dart';
import '../state/notifier.dart';
import '../state/server_identity.dart';
import '../state/server_session.dart';
import '../state/standing.dart';
import 'place_names.dart';
import 'place_view.dart';
import 'views.dart';

/// Why a place cannot show what it is for.
enum PlaceProblem { noPage, notSaved, noAnswer, otherServer, ended, notOnProxy }

/// What the middle of the page shows.
sealed class Shown {
  const Shown(this.place, this.server);

  final Place place;

  /// The server of the place. Null on a place of all servers.
  final ServerSession? server;
}

final class ShownPlace extends Shown {
  const ShownPlace(super.place, super.server, this.view, this.model);

  final PlaceView<PlaceModel> view;
  final PlaceModel model;
}

final class ShownProblem extends Shown {
  const ShownProblem(super.place, super.server, this.problem);

  final PlaceProblem problem;
}

/// Decides what shows, and tells the models of the places when they come on
/// screen and leave it.
final class Stage extends Notifier {
  Stage(this._console);

  final ReactConsole _console;
  Shown _shown = ShownProblem(UnknownPlace(Uri()), null, PlaceProblem.noPage);
  ServerIdentity? _identity;

  Shown get shown => _shown;

  ServerSession? get server => _shown.server;

  void start() {
    for (final Watchable each in _heard) {
      each.addListener(_look);
    }
    _look();
  }

  List<Watchable> get _heard => <Watchable>[
    _console.route,
    _console.fleet,
    _console.live.all,
  ];

  /// `/` is the only server, the list, or the page that pairs the first one.
  Place? get _start => switch (_console.fleet.servers.length) {
    0 => null,
    1 => NowPlace(_console.fleet.servers.single.id),
    _ => const ServersPlace(),
  };

  void _look() {
    if (disposed) return;
    if (_console.route.place is StartPlace) {
      if (_start case final Place start) {
        _console.route.change(start);
        return;
      }
    }
    if (_console.route.place
        case AlertsPlace(:final AlertSeverity? severity, :final String server?)
        when _console.fleet.sessionFor(server) == null) {
      _console.route.change(AlertsPlace(severity: severity));
      return;
    }
    final Shown next = _work();
    final Shown before = _shown;
    _followServer(next.server);
    if (_same(before, next)) return;
    _shown = next;
    final PlaceModel? left = before is ShownPlace ? before.model : null;
    final PlaceModel? came = next is ShownPlace ? next.model : null;
    if (left != came || before.server != next.server) _console.frame.arrive();
    if (left != null && left != came && !left.disposed) left.close();
    if (came != null && (left != came || before.place != next.place)) {
      came.open(next.place);
    }
    if (!disposed) notifyListeners();
  }

  /// Asks the server on screen what it is, once it answers. Whether it is a
  /// proxy shows only then.
  void _followServer(ServerSession? server) {
    _console.sampler.show(server);
    final ServerIdentity? identity = server?.identity;
    if (server?.connection.state == ConnState.live) {
      identity!
        ..load()
        ..loadVersion();
      _console.roles.ask(<String>[server!.serverId]);
    }
    if (identical(identity, _identity)) return;
    _identity?.removeListener(_look);
    _identity = identity?..addListener(_look);
  }

  static bool _same(Shown a, Shown b) =>
      a.place == b.place &&
      identical(a.server, b.server) &&
      switch ((a, b)) {
        (final ShownPlace a, final ShownPlace b) => identical(a.model, b.model),
        (final ShownProblem a, final ShownProblem b) => a.problem == b.problem,
        _ => false,
      };

  /// The lists of no servers are the page that pairs the first one.
  Place get _place => switch (_console.route.place) {
    ServersPlace() ||
    AlertsPlace() when _console.fleet.servers.isEmpty => const StartPlace(),
    final Place place => place,
  };

  Shown _work() {
    final Place place = _place;
    if (place is UnknownPlace) {
      return ShownProblem(place, null, PlaceProblem.noPage);
    }
    ServerSession? session;
    if (place case ServerPlace(:final String serverId)) {
      session = _console.fleet.sessionFor(serverId);
      if (session == null) {
        return ShownProblem(place, null, PlaceProblem.notSaved);
      }
      final PlaceProblem? problem = _problemOf(session, place);
      if (problem != null) return ShownProblem(place, session, problem);
    }
    final PlaceView<PlaceModel> view = viewOf(
      place,
      proxy: session?.identity.proxy ?? false,
    )!;
    return ShownPlace(place, session, view, _console.modelOf(view, session));
  }

  PlaceProblem? _problemOf(ServerSession session, ServerPlace place) {
    final String id = session.serverId;
    if (_console.fleet.pairingEnded(id)) return PlaceProblem.ended;
    final FleetServerLive? server = _console.live.server(id);
    if (server != null) {
      final Link link = Link.of(server);
      if (link == Link.otherServer) return PlaceProblem.otherServer;
      final Shown shown = _shown;
      // A try that is under way does not take the page away and back.
      final bool waited =
          link == Link.checking &&
          shown is ShownProblem &&
          shown.problem == PlaceProblem.noAnswer &&
          identical(shown.server, session);
      if (server.snapshot == null && (link == Link.noAnswer || waited)) {
        return PlaceProblem.noAnswer;
      }
    }
    return session.identity.proxy && !ServerPlaceKind.at(place).onProxy
        ? PlaceProblem.notOnProxy
        : null;
  }

  @override
  void dispose() {
    if (disposed) return;
    for (final Watchable each in _heard) {
      each.removeListener(_look);
    }
    _identity?.removeListener(_look);
    super.dispose();
  }
}
