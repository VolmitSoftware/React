import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/servers_text.dart';
import '../localization/text/shared_text.dart';
import '../model/ages.dart';
import '../model/server_credential.dart';
import '../routes/place.dart';
import '../screens/pair/pair_form.dart';
import '../screens/pair/pair_model.dart';
import '../screens/pair/pair_view.dart';
import '../state/notifier.dart';
import '../state/server_session.dart';
import '../ui/follow.dart';
import '../ui/place_scroll.dart';
import '../ui/silent_server.dart';
import 'frame_state.dart';
import 'go_to.dart';
import 'place_header.dart';
import 'place_names.dart';
import 'place_view.dart';
import 'stage.dart';

/// Stands in for a place that cannot show what it is for, with the way out.
class PlaceProblemView extends StatelessWidget {
  const PlaceProblemView(this.shown, {super.key});

  final ShownProblem shown;

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final ServerSession? server = shown.server;
    return StyledBox(
      styles: const <BoxStyle>[_column],
      children: <Widget>[
        Follow<bool>(
          of: <Watchable>[console.frame],
          pick: () => console.frame.fit == FrameFit.phone,
          builder: (BuildContext context, bool phone) => PlaceHeader(
            HeaderView(
              title: switch (shown.problem) {
                // The middle says the rest.
                PlaceProblem.noPage => reactorText(SharedText.appTitle),
                PlaceProblem.ended => reactorText(
                  ServersText.pairServer,
                  <String, Object?>{'server': server!.label},
                ),
                _ => placeName(shown.place, server: server),
              },
            ),
            server: shown.problem == PlaceProblem.ended ? null : server,
            phone: phone,
          ),
        ),
        switch (shown.problem) {
          PlaceProblem.noPage => WorkEmpty(
            icon: ArcaneIcon.circleAlert,
            title: reactorText(SharedText.stateNoPage),
            actions: <Widget>[_servers(console, main: true)],
          ),
          PlaceProblem.notSaved => WorkEmpty(
            icon: ArcaneIcon.server,
            title: reactorText(SharedText.stateNotSaved),
            actions: <Widget>[
              _way(console, SharedText.pairTitle, const PairPlace()),
              if (console.fleet.servers.isNotEmpty) _servers(console),
            ],
          ),
          PlaceProblem.noAnswer => SilentServer(server!, retries: true),
          PlaceProblem.otherServer => WorkEmpty.failed(
            icon: ArcaneIcon.octagonX,
            title: reactorText(SharedText.stateOtherServer, <String, Object?>{
              'address': _addressOf(server!.credential),
            }),
            actions: <Widget>[
              _way(
                console,
                SharedText.fleetPairAgain,
                PairPlace(server: server.serverId),
              ),
            ],
          ),
          PlaceProblem.ended => _Ended(server!),
          PlaceProblem.notOnProxy => WorkEmpty(
            icon: ServerPlaceKind.at(shown.place as ServerPlace).icon,
            title: reactorText(switch (ServerPlaceKind.at(
              shown.place as ServerPlace,
            )) {
              ServerPlaceKind.plugins => SharedText.stateProxyPlugins,
              ServerPlaceKind.tuning => SharedText.stateProxyTuning,
              _ => SharedText.stateProxyWorlds,
            }),
            actions: <Widget>[
              _way(console, SharedText.placeNow, NowPlace(server!.serverId)),
            ],
          ),
        },
      ],
    );
  }

  static Widget _servers(ReactConsole console, {bool main = false}) => _way(
    console,
    SharedText.pageFleetServers,
    const ServersPlace(),
    main: main,
  );

  static Widget _way(
    ReactConsole console,
    SharedText label,
    Place place, {
    bool main = true,
  }) => Button(
    label: reactorText(label),
    variant: main ? ButtonVariant.primary : ButtonVariant.outline,
    href: console.route.href(place),
    onNavigate: (Uri _) => openPlace(console, place),
  );

  static String _addressOf(ServerCredential saved) =>
      saved.hasDirect ? '${saved.host}:${saved.port}' : saved.relayUrl ?? '';

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    minWidth: Length.zero,
    minHeight: Length.zero,
  );
}

/// A pairing that ended offers the form for the next one right here.
class _Ended extends StatefulWidget {
  const _Ended(this.server);

  final ServerSession server;

  @override
  State<_Ended> createState() => _EndedState();
}

class _EndedState extends State<_Ended> {
  PairModel? _model;

  @override
  void dispose() => _model?.close();

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    final ServerSession server = widget.server;
    final PairModel model = _model ??= console.modelOf(const PairView(), null)
      ..open(PairPlace(server: server.serverId));
    final DateTime? seen = console.live.server(server.serverId)?.lastSeen;
    return PlaceScroll(
      flush: true,
      child: StyledBox(
        styles: const <BoxStyle>[_column],
        children: <Widget>[
          StyledBox.text(
            <String>[
              reactorText(SharedText.noticeEnded, <String, Object?>{
                'server': server.label,
              }),
              if (seen != null)
                reactorText(SharedText.stateLastValues, <String, Object?>{
                  'time': clockText(seen),
                }),
            ].join(' '),
            tag: BoxTag.p,
            styles: <BoxStyle>[
              _line,
              BoxStyle(color: WorkColors.of(context).muted),
            ],
          ),
          PairForm(model),
        ],
      ),
    );
  }

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
  );
  static const BoxStyle _line = BoxStyle(
    margin: Insets.zero,
    padding: Insets.only(
      top: Length.px(textInset),
      right: Length.px(textInset),
      left: Length.px(textInset),
    ),
  );
}
