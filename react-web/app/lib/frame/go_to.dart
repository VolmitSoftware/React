/// Ways to another place that more than one part of the frame offers.
library;

import '../console.dart';
import '../routes/place.dart';
import '../state/server_session.dart';
import 'place_names.dart';
import 'server_spots.dart';

/// Opens [place], and gives the page back where the servers lie over it.
void openPlace(ReactConsole console, Place place) {
  console.frame.sideDrawer = false;
  console.route.go(
    place == const ServersPlace() ? _serversAsLeft(console) : place,
  );
}

/// The list of servers, with the details that were open when it was left.
Place _serversAsLeft(ReactConsole console) {
  final String? details = console.frame.listDetails;
  return ServersPlace(
    edit: details != null && console.fleet.sessionFor(details) != null
        ? details
        : null,
  );
}

/// The place that shows, for the server [id]: Now from a place of all
/// servers.
Place placeOn(ReactConsole console, String id) => switch (console.route.place) {
  final ServerPlace place => place.on(id),
  _ => NowPlace(id),
};

/// The way to the server [step] rows further, with "All servers" as the
/// first one. Null at the ends.
Place? serverStep(ReactConsole console, int step) {
  final List<ServerSpot> spots = serverSpots(console.fleet.sessions);
  final ServerSession? shown = console.stage.server;
  final int at = shown == null
      ? 0
      : 1 +
            spots.indexWhere(
              (ServerSpot spot) => identical(spot.session, shown),
            );
  final int next = at + step;
  if (next < 0 || next > spots.length) return null;
  return next == 0
      ? _serversAsLeft(console)
      : placeOn(console, spots[next - 1].session.serverId);
}

/// The place of the same server [step] rows further. Null at the ends and
/// without a server.
Place? placeStep(ReactConsole console, int step) {
  final Place place = console.route.place;
  if (place is! ServerPlace) return null;
  final int next = ServerPlaceKind.at(place).index + step;
  if (next < 0 || next >= ServerPlaceKind.values.length) return null;
  return ServerPlaceKind.values[next].of(place.serverId);
}
