import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';
import 'package:clock/clock.dart';

import '../../console.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/servers_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/ages.dart';
import '../../model/role_info.dart';
import '../../model/server_credential.dart';
import '../../state/connection_manager.dart' show ConnAccess;
import '../../state/server_live.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../state/messages.dart' show shortName;
import '../../state/server_session.dart';
import '../../state/server_tags_store.dart';
import '../../state/standing.dart';
import '../../state/undo.dart';
import '../../ui/ui.dart';
import '../pair/pair_words.dart';
import 'saved_field.dart';
import 'server_actions.dart';
import 'server_facts.dart';
import 'server_parts.dart';
import 'servers_table.dart';

/// What this browser knows of a saved server, and what it can do about it.
/// The same in the dock of Servers and over the footer of a place.
class ServerDetails extends StatefulWidget {
  const ServerDetails(this.serverId, {super.key});

  final String serverId;

  @override
  State<ServerDetails> createState() => _ServerDetailsState();
}

class _ServerDetailsState extends State<ServerDetails> {
  @override
  void initState() => _ask();

  @override
  void didUpdateWidget(ServerDetails oldWidget) {
    if (oldWidget.serverId != widget.serverId) _ask();
  }

  /// Once the build is over: the answer tells the page.
  void _ask() {
    PageWindow.of(context).afterBuild(() {
      if (!mounted) return;
      final ReactConsole console = ReactConsole.of(context);
      final ServerSession? session = console.fleet.sessionFor(widget.serverId);
      if (session == null || session.access != ConnAccess.granted) return;
      console.roles.ask(<String>[widget.serverId]);
      session.identity
        ..load()
        ..loadVersion();
    });
  }

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<ServerSession?>(
      of: <Watchable>[console.fleet],
      pick: () => console.fleet.sessionFor(widget.serverId),
      builder: (BuildContext context, ServerSession? session) => session == null
          ? nothing
          : _Details(session, key: ValueKey<String>(session.key)),
    );
  }
}

/// Everything in the list, so that a change of any of it draws it again.
typedef _Facts = ({
  String name,
  String tags,
  String used,
  String software,
  String? role,
  String rights,
  DateTime? ends,
  Link link,
  bool advanced,
});

class _Details extends StatelessWidget {
  const _Details(this.session, {super.key});

  final ServerSession session;

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(10),
    minWidth: Length.zero,
  );
  static const BoxStyle _known = BoxStyle(
    padding: Insets.symmetric(horizontal: Length.px(rowInset)),
  );
  static const BoxStyle _actions = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    columnGap: Length.px(6),
    rowGap: Length.px(6),
    padding: Insets.only(
      left: Length.px(textInset),
      right: Length.px(textInset),
      bottom: Length.px(textInset),
    ),
  );

  _Facts _look(ReactConsole console) {
    final FleetServerLive? live = console.live.server(session.serverId);
    final RoleInfo? role = roleOf(session);
    return (
      name: session.label,
      tags: console.tags.tagsFor(session.serverId).join(', '),
      used: pathText(session),
      software: session.identity.software,
      role: roleWord(role?.role),
      rights: scopeWords(role?.scopes ?? const <String>[]).join('\n'),
      ends: session.credential.expiresAt,
      link: live == null ? Link.checking : Link.of(live),
      advanced: console.preferences.advanced,
    );
  }

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<_Facts>(
      of: <Watchable>[
        console.fleet,
        console.live.watch(session.serverId),
        console.tags,
        console.roles,
        console.preferences,
        session.identity,
      ],
      pick: () => _look(console),
      builder: (BuildContext context, _Facts facts) => StyledBox(
        styles: const <BoxStyle>[_column],
        children: <Widget>[
          WorkProperties(children: _fields(console, facts)),
          StyledBox(
            styles: const <BoxStyle>[_known],
            children: <Widget>[DockPart.plain(rows: _rows(facts))],
          ),
          StyledBox(
            styles: const <BoxStyle>[_actions],
            children: <Widget>[
              if (facts.link == Link.noAnswer)
                Button.outline(
                  label: reactorText(SharedText.frameTryNow),
                  onPressed: session.connection.retryNow,
                ),
              Button.outline(
                label: reactorText(SharedText.fleetPairAgain),
                onPressed: () => console.route.go(pairAgain(session)),
              ),
              Button.outline(
                label: reactorText(ServersText.serversForget),
                onPressed: () => forgetServer(console, session.serverId),
              ),
            ],
          ),
        ],
      ),
    );
  }

  List<Widget> _fields(ReactConsole console, _Facts facts) => <Widget>[
    SavedField(
      id: 'server-name',
      label: reactorText(ServersText.detailsName),
      tip: '',
      value: facts.name,
      check: (String text) => text.trim().isEmpty
          ? reactorText(ServersText.detailsNameMissing)
          : null,
      onSave: (String text) => _rename(console, text.trim()),
    ),
    SavedField(
      id: 'server-tags',
      label: reactorText(ServersText.detailsTags),
      tip: reactorText(ServersText.detailsTagsTip),
      value: facts.tags,
      onSave: (String text) => _tag(console, parseTags(text)),
    ),
  ];

  List<Widget> _rows(_Facts facts) {
    final ServerCredential saved = session.credential;
    final String? address = saved.directBaseUri?.toString();
    final DateTime? ends = facts.ends;
    final bool ended = facts.link == Link.ended;
    return <Widget>[
      _text(
        ServersText.detailsAddress,
        address ?? reactorText(ServersText.detailsNone),
        copies: address != null,
      ),
      if (saved.relayUrl case final String relay)
        _text(ServersText.serversRelay, relay, copies: true),
      // What the first answer fills is there from the start, so that nothing
      // under it moves.
      if (facts.used.isNotEmpty || !ended)
        FactRow(
          reactorText(ServersText.detailsInUse),
          facts.used.isEmpty ? '--' : facts.used,
        ),
      FactRow(
        reactorText(ServersText.detailsSoftware),
        facts.software.isEmpty ? '--' : facts.software,
      ),
      if (facts.role != null || facts.rights.isNotEmpty || !ended)
        FactRow.of(
          reactorText(ServersText.serversRole),
          child: FactLines(<String>[
            ?facts.role,
            if (facts.rights.isNotEmpty)
              ...facts.rights.split('\n')
            else if (facts.role == null)
              '--',
          ]),
        ),
      if (ended)
        FactRow(
          reactorText(ServersText.detailsPairing),
          reactorText(ServersText.detailsEnded),
          hint: ends == null ? null : stampText(ends),
        )
      else
        FactRow(
          reactorText(ServersText.detailsPairingEnds),
          ends == null ? '--' : pairingEndText(ends, clock.now()),
          hint: ends == null ? null : stampText(ends),
        ),
      if (facts.advanced)
        if (session.fingerprint case final String print when print.isNotEmpty)
          _text(ServersText.detailsFingerprint, print, copies: true),
    ];
  }

  Widget _text(ServersText label, String text, {required bool copies}) => copies
      ? FactRow.of(
          reactorText(label),
          wide: true,
          tools: <Widget>[CopyButton(text, name: reactorText(label))],
          child: CommandText(text),
        )
      : FactRow(reactorText(label), text);

  void _rename(ReactConsole console, String next) {
    final String id = session.serverId;
    final String before = session.label;
    if (next == before) return;
    console.fleet.rename(id, next);
    console.messages.done(
      'rename $id',
      reactorText(ServersText.serversRenamed, <String, Object?>{
        'name': shortName(next),
      }),
      undo: Undo(() => console.fleet.rename(id, before)),
    );
  }

  void _tag(ReactConsole console, List<String> next) {
    final String id = session.serverId;
    final List<String> before = console.tags.tagsFor(id);
    if (next.toSet().containsAll(before) && next.length == before.length) {
      return;
    }
    console.tags.setTags(id, next);
    console.messages.done(
      'tags $id',
      reactorText(ServersText.serversTagged, <String, Object?>{
        'server': shortName(session.label),
      }),
      undo: Undo(() {
        // It may be forgotten by now.
        if (console.fleet.sessionFor(id) != null) {
          console.tags.setTags(id, before);
        }
      }),
    );
  }
}
