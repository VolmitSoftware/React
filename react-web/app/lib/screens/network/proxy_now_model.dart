import '../../console.dart';
import '../../frame/live_marks.dart';
import '../../frame/place_view.dart';
import '../../model/network_info.dart';
import '../../model/server_credential.dart';
import '../../routes/place.dart';
import '../../service/client_interfaces.dart';
import '../../state/network_watch.dart';
import '../../state/polled.dart';
import '../../state/server_session.dart';
import '../../state/standing.dart';
import '../../ui/table_plan.dart';
import '../servers/server_facts.dart';

/// The servers behind one proxy.
final class ProxyNowModel extends PlaceModel {
  ProxyNowModel(this.console, this.server) {
    console.network.addListener(_follow);
    _follow();
  }

  final ReactConsole console;
  final ServerSession server;

  Polled<NetworkInfo>? _own;
  Polled<NetworkInfo>? _heard;
  TableSort _sort = const TableSort('state');

  /// Null until the page knows that the server is a proxy.
  Polled<NetworkInfo>? get answers => _heard;
  NetworkInfo? get network => _heard?.value;
  TableSort get sort => _sort;

  /// Nobody else asks a proxy that is itself behind another one.
  bool get _asksItself => server.credential.networkMember;

  void _follow() {
    if (_asksItself && _own == null) {
      if (server.clientAs<INetworkClient>() case final INetworkClient client) {
        _own = Polled<NetworkInfo>(
          client.network,
          every: NetworkWatch.often,
          sight: console.host,
        );
      }
    }
    final Polled<NetworkInfo>? next =
        _own ?? console.network.of(server.serverId);
    if (identical(next, _heard)) return;
    if (_heard case final Polled<NetworkInfo> before when !before.disposed) {
      before.removeListener(notifyListeners);
    }
    _heard = next?..addListener(notifyListeners);
    notifyListeners();
  }

  @override
  void open(NowPlace place) {
    if (_own case final Polled<NetworkInfo> own) {
      own.start();
    } else {
      console.network.show(server.serverId);
    }
  }

  @override
  void close() {
    if (_own case final Polled<NetworkInfo> own) {
      own.stop();
    } else {
      console.network.show(null);
    }
  }

  set sort(TableSort next) {
    _sort = next;
    notifyListeners();
  }

  List<String> get names => <String>[
    for (final NetworkServer each
        in network?.servers ?? const <NetworkServer>[])
      each.name,
  ];

  NetworkServer? at(String name) => network?.servers
      .where((NetworkServer each) => each.name == name)
      .firstOrNull;

  /// The saved entry of the server [name], which leads to its places.
  ServerSession? sessionOf(String name) => console.fleet.sessionFor(
    ServerCredential.networkMemberId(server.serverId, name),
  );

  /// What the server says itself, or what the proxy says of it.
  Standing standingAt(String name) {
    if (sessionOf(name) case final ServerSession session) {
      return standingOf(console, session.serverId);
    }
    return switch (at(name)?.status) {
      NetworkServerStatus.online => Standing.healthy,
      NetworkServerStatus.offline => Standing.noAnswer,
      NetworkServerStatus.unknown || null => Standing.waiting,
    };
  }

  int get online => switch (network) {
    final NetworkInfo network => onlineIn(network),
    null => 0,
  };

  /// Which rows there are, and which of them lead anywhere.
  Object get tableState => (
    <String>[
      for (final String name in names) '$name ${sessionOf(name)?.key ?? ''}',
    ].join('\n'),
    _sort,
    console.preferences.advanced,
  );

  @override
  Object get headerState => (
    online,
    network?.servers.length,
    network?.proxy.players,
    network?.proxy.react,
    _heard?.stale,
    _heard?.readAt,
  );

  @override
  void dispose() {
    if (disposed) return;
    console.network.removeListener(_follow);
    if (_heard case final Polled<NetworkInfo> heard when !heard.disposed) {
      heard.removeListener(notifyListeners);
    }
    _own?.dispose();
    super.dispose();
  }
}
