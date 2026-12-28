/// The order of the servers in the side column.
library;

import '../state/server_session.dart';

/// More servers than this behind one proxy start folded.
const int kUnfoldedMembers = 6;

final class ServerSpot {
  const ServerSpot(this.session, {this.depth = 0, this.members = 0, this.open});

  final ServerSession session;

  /// 1 behind a proxy.
  final int depth;

  /// How many servers stand under it.
  final int members;

  /// Whether they show. Null for a server without any.
  final bool? open;
}

/// The servers as they were paired, those behind a proxy under it.
///
/// [folds] has what a person opened and closed. The [shown] server is never in
/// a fold that is closed. With a [query] only servers with every word of it
/// in their name are left, and the proxies they are behind.
List<ServerSpot> serverSpots(
  List<ServerSession> sessions, {
  Map<String, bool>? folds,
  String? shown,
  String query = '',
}) {
  final Map<String, List<ServerSession>> members =
      <String, List<ServerSession>>{};
  final Set<String> saved = <String>{
    for (final ServerSession session in sessions) session.serverId,
  };
  final List<ServerSession> tops = <ServerSession>[];
  for (final ServerSession session in sessions) {
    final String? proxy = session.credential.networkOf;
    if (proxy == null || !saved.contains(proxy)) {
      tops.add(session);
    } else {
      (members[proxy] ??= <ServerSession>[]).add(session);
    }
  }
  final List<String> words = query.toLowerCase().split(RegExp(r'\s+'))
    ..removeWhere((String word) => word.isEmpty);
  bool fits(ServerSession session) {
    final String name = session.label.toLowerCase();
    return words.every(name.contains);
  }

  final List<ServerSpot> spots = <ServerSpot>[];
  for (final ServerSession top in tops) {
    final List<ServerSession> under =
        members[top.serverId] ?? const <ServerSession>[];
    if (words.isNotEmpty) {
      final List<ServerSession> found = fits(top)
          ? under
          : under.where(fits).toList();
      if (found.isEmpty && !fits(top)) continue;
      spots.add(ServerSpot(top, members: found.length));
      spots.addAll(
        found.map((ServerSession each) => ServerSpot(each, depth: 1)),
      );
      continue;
    }
    final bool open =
        folds == null ||
        under.any((ServerSession each) => each.serverId == shown) ||
        (folds[top.serverId] ?? under.length <= kUnfoldedMembers);
    spots.add(
      ServerSpot(top, members: under.length, open: under.isEmpty ? null : open),
    );
    if (open) {
      spots.addAll(
        under.map((ServerSession each) => ServerSpot(each, depth: 1)),
      );
    }
  }
  return spots;
}
