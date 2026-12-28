import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../routes/place.dart';
import '../screens/packs/pack_words.dart';
import '../service/client_interfaces.dart';
import '../state/grants.dart';
import '../state/notifier.dart';
import '../state/problem_desk.dart';
import '../state/server_session.dart';
import '../ui/follow.dart';
import '../ui/nothing.dart';
import '../ui/reading.dart';
import 'go_to.dart';
import 'place_names.dart';
import 'side_figure.dart';

/// The seven places of [server], always all of them and in one order.
class PlaceRows extends StatelessWidget {
  const PlaceRows(this.server, {super.key});

  final ServerSession server;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<(ServerPlaceKind?, bool, bool)>(
      of: <Watchable>[console.route, server.identity],
      pick: () => (
        switch (console.route.place) {
          final ServerPlace place => ServerPlaceKind.at(place),
          _ => null,
        },
        server.identity.modded,
        server.identity.proxy,
      ),
      builder: (BuildContext context, (ServerPlaceKind?, bool, bool) now) {
        final (ServerPlaceKind? shown, bool modded, bool proxy) = now;
        Widget row(ServerPlaceKind kind) => _PlaceRow(
          server,
          kind,
          key: ValueKey<ServerPlaceKind>(kind),
          active: kind == shown,
          modded: modded,
          missing: proxy && !kind.onProxy,
        );
        return WorkIsland(
          id: 'side-places',
          children: <Widget>[
            WorkHeading(reactorText(SharedText.shellNavMonitor)),
            WorkList(
              label: reactorText(SharedText.shellNavMonitor),
              children: <Widget>[
                for (final ServerPlaceKind kind in ServerPlaceKind.values)
                  if (!kind.operates) row(kind),
              ],
            ),
            WorkHeading(reactorText(SharedText.shellNavOperate)),
            WorkList(
              label: reactorText(SharedText.shellNavOperate),
              children: <Widget>[
                for (final ServerPlaceKind kind in ServerPlaceKind.values)
                  if (kind.operates) row(kind),
              ],
            ),
          ],
        );
      },
    );
  }
}

class _PlaceRow extends StatelessWidget {
  const _PlaceRow(
    this.server,
    this.kind, {
    required this.active,
    required this.modded,
    required this.missing,
    super.key,
  });

  final ServerSession server;
  final ServerPlaceKind kind;
  final bool active;
  final bool modded;

  /// A proxy does not have it. The place itself says so.
  final bool missing;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final WorkColors c = WorkColors.of(context);
    final ServerPlace place = kind.of(server.serverId);
    final String name = kind.name(modded: modded);
    return WorkRow(
      id: 'place-${EnumName(kind).name}',
      name: missing
          ? reactorText(SharedText.placeNotOnProxy, <String, Object?>{
              'place': name,
            })
          : name,
      content: missing
          ? StyledBox.text(
              name,
              styles: <BoxStyle>[
                oneLine,
                BoxStyle(color: c.muted),
              ],
            )
          : null,
      leading: Icon.catalogue(
        kind.icon,
        size: IconSize.sm,
        tint: missing ? c.muted : null,
      ),
      active: active,
      href: console.route.href(place),
      onTap: () => openPlace(console, place),
      marks: <Widget>[if (!missing) ?_mark(console)],
    );
  }

  Widget? _mark(ReactConsole console) => switch (kind) {
    ServerPlaceKind.now => _ProblemCount(server),
    ServerPlaceKind.profiler => _Word(
      of: console.sampler,
      shows: () => console.sampler.running(server.serverId),
      text: SharedText.profilerRunning,
    ),
    ServerPlaceKind.console => _Word(
      of: server.logHeld,
      shows: () => server.logHeld.value,
      text: SharedText.profilerPaused,
    ),
    ServerPlaceKind.plugins =>
      server.supports<IPluginApiPackClient>() ? _PackCount(server) : null,
    ServerPlaceKind.tuning => _EditCount(server.serverId),
    ServerPlaceKind.metrics || ServerPlaceKind.map => null,
  };
}

/// The problems that Now lists: alerts and incidents.
class _ProblemCount extends StatefulWidget {
  _ProblemCount(this.server) : super(key: ValueKey<String>(server.key));

  final ServerSession server;

  @override
  State<_ProblemCount> createState() => _ProblemCountState();
}

class _ProblemCountState extends State<_ProblemCount> {
  late final ProblemDesk _desk = ReactConsole.of(context)
      .problemsOf(widget.server);

  @override
  void initState() => _desk.hold();

  @override
  void dispose() => _desk.release();

  @override
  Widget build(BuildContext context) => Follow<(int, WorkTone)>(
    of: <Watchable>[_desk],
    pick: () =>
        (_desk.open.length, _desk.open.firstOrNull?.tone ?? WorkTone.neutral),
    builder: (BuildContext context, (int, WorkTone) open) => open.$1 == 0
        ? nothing
        : SideFigure.count(
            open.$1,
            tone: open.$2,
            spoken: open.$1 == 1
                ? reactorText(SharedText.countOneProblem)
                : reactorText(SharedText.countProblems, <String, Object?>{
                    'count': open.$1,
                  }),
          ),
  );
}

class _EditCount extends StatelessWidget {
  const _EditCount(this.serverId);

  final String serverId;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<int>(
      of: <Watchable>[console.pending],
      pick: () => console.fleet.sessionFor(serverId)?.edits.count ?? 0,
      builder: (BuildContext context, int count) => count == 0
          ? nothing
          : SideFigure.count(
              count,
              tone: WorkTone.accent,
              spoken: unsavedText(count),
            ),
    );
  }
}

String unsavedText(int count) => count == 1
    ? reactorText(SharedText.countOneUnsaved)
    : reactorText(SharedText.countUnsaved, <String, Object?>{'count': count});

/// API packs that do not work. Only an Admin may read them.
class _PackCount extends StatelessWidget {
  const _PackCount(this.server);

  final ServerSession server;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<bool>(
      of: <Watchable>[console.live.watch(server.serverId), console.roles],
      pick: () =>
          roleOf(server) != null &&
          grantFor(server, Need.administer) is Allowed,
      builder: (BuildContext context, bool allowed) {
        if (!allowed) return nothing;
        return Follow<(int, WorkTone)>(
          of: <Watchable>[server.packs],
          pick: () => packTrouble(server),
          builder: (BuildContext context, (int, WorkTone) bad) => bad.$1 == 0
              ? nothing
              : SideFigure.count(
                  bad.$1,
                  tone: bad.$2,
                  spoken: bad.$1 == 1
                      ? reactorText(SharedText.countOnePackFailed)
                      : reactorText(
                          SharedText.countPacksFailed,
                          <String, Object?>{'count': bad.$1},
                        ),
                ),
        );
      },
    );
  }
}

/// A quiet word for a state that lasts.
class _Word extends StatelessWidget {
  const _Word({required this.of, required this.shows, required this.text});

  final Watchable of;
  final bool Function() shows;
  final SharedText text;

  @override
  Widget build(BuildContext context) => Follow<bool>(
    of: <Watchable>[of],
    pick: shows,
    builder: (BuildContext context, bool on) =>
        on ? SideFigure(reactorText(text), quiet: true) : nothing,
  );
}
