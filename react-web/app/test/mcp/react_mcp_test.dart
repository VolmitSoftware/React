import 'dart:convert';

import 'package:mcp_link/mcp_link.dart';
import 'package:react_web/mcp/surface.dart';
import 'package:react_web/state/fleet_manager.dart';
import 'package:react_web/state/server_session.dart';
import 'package:test/test.dart';

import '../support/screen_tester.dart';

ScreenTester _open({List<TestServer>? servers, double width = 1600}) =>
    ScreenTester.open(
      servers: servers ?? <TestServer>[TestServer.named('Survival')],
      width: width,
    );

/// Reads everything that can be read without another argument, and the views
/// and kinds of the tools that have some.
List<(String, Json)> get _reads => <(String, Json)>[
  for (final McpTool tool in reactSurface.tools)
    if (!tool.edits && tool.arguments.values.every((Arg each) => !each.needed))
      (tool.name, const <String, Object?>{}),
  for (final String tool in <String>['catalog', 'list', 'profile'])
    for (final String choice in switch (reactSurface
        .toolOf('react_$tool')!
        .arguments[tool == 'profile' ? 'view' : 'kind']) {
      TextArg(:final List<String> choices) => choices,
      _ => const <String>[],
    })
      (tool, <String, Object?>{tool == 'profile' ? 'view' : 'kind': choice}),
  for (final String path in <String>['config/Performance', 'packs/new'])
    for (final String tool in <String>['read', 'schema'])
      (tool, <String, Object?>{'path': path}),
  ('search', <String, Object?>{'query': 'e'}),
];

void main() {
  test('access is off after the start', () {
    final ScreenTester page = _open();
    expect(page.console.mcp.link.access, Access.off);
    expect(page.host.link.sockets, isEmpty);
    expect(page.host.link.key, isNull);
  });

  test('no answer holds a key, a token or an address', () {
    final TestServer server = TestServer.named('Survival');
    final ScreenTester page = _open(servers: <TestServer>[server])
      ..allow(Access.edit)
      ..wait(const Duration(seconds: 3));
    final ServerSession session = page.console.fleet.sessions.single;
    final List<String> secrets = <String>[
      session.credential.bearer,
      session.credential.tokenId,
      session.credential.host,
      ?session.credential.fingerprint,
      page.host.link.key!,
    ];
    for (final (String tool, Json arguments) in _reads) {
      final String text = jsonEncode(page.call(tool, arguments));
      for (final String secret in secrets) {
        expect(text, isNot(contains(secret)), reason: 'react_$tool $arguments');
      }
    }
    page.edit('config/Performance', 'sampling-interval', 40);
    page.call('validate');
    expect(server.writes, isEmpty);
  });

  group('access ends', () {
    test('when the paired servers change, with the steps for undo', () {
      final TestServer second = TestServer.named('Creative', index: 3);
      final ScreenTester page = _open(
        servers: <TestServer>[TestServer.named('Survival'), second],
      )..allow(Access.edit);
      final Json answer = page.edit(
        'config/Performance',
        'sampling-interval',
        40,
        server: 'Survival',
      );
      page.page.run(() => page.console.fleet.remove(second.id));
      expect(page.console.mcp.link.access, Access.off);
      expect(page.host.link.sockets.last.closed, isTrue);

      page.allow(Access.edit);
      expect(
        page.refusal('undo', <String, Object?>{'revision': answer['revision']}),
        isNot(contains('page failed')),
      );
    });

    test('and not when a server gets another name', () {
      final ScreenTester page = _open()..allow(Access.read);
      page.page.run(() => page.console.fleet.rename('s1', 'Main'));
      page.wait();
      expect(page.console.mcp.link.access, Access.read);
      expect(
        ((page.call('project')['servers']! as List<Object?>).single!
            as Json)['name'],
        'Main',
      );
    });

    test('and not when a proxy lists another server', () {
      final TestServer lobby = TestServer.named('Lobby', index: 2);
      final ScreenTester page = _open(
        servers: <TestServer>[
          TestServer.proxy('Proxy', members: <TestServer>[lobby]),
        ],
      )..allow(Access.read);
      page.wait(const Duration(seconds: 3));
      page.page.run(() => page.console.fleet.syncNetwork('s8', const []));
      page.wait();
      expect(page.console.fleet.sessions, hasLength(1));
      expect(page.console.mcp.link.access, Access.read);
    });

    test('when another tab has changed the servers', () {
      final ScreenTester page = _open()..allow(Access.read);
      page.page.run(
        () => page.host.writeElsewhere(FleetManager.storageKey, '[]'),
      );
      page.wait();
      expect(page.console.mcp.link.access, Access.off);
    });
  });

  for (final double width in <double>[1600, 390]) {
    test('the mark opens the panel at $width', () {
      final ScreenTester page = _open(width: width);
      page.page.button('Agent access (MCP)').tap();
      page.wait();
      expect(page.page.text('Edit draft').exists, isTrue);
      page.page.text('Read only').tap();
      page.wait();
      expect(page.console.mcp.link.access, Access.read);
      expect(page.page.text('Waiting for react-mcp.mjs').exists, isTrue);
    });
  }

  test('the panel saves the program with the key and copies the command', () {
    final ScreenTester page = _open();
    page.page.button('Agent access (MCP)').tap();
    page.wait();
    page.page.button('Download react-mcp.mjs').tap();
    page.wait();
    final String file = utf8.decode(page.host.saved['react-mcp.mjs']!);
    expect(file, contains(page.host.link.key!));
    expect(file, contains('https://react.test'));
    page.page.button('Copy command').tap();
    page.wait();
    expect(page.host.copied, <String>['node ~/Downloads/react-mcp.mjs']);
  });

  test('a program that does not load is said', () {
    final ScreenTester page = _open();
    page.host.missing.add('react-mcp.mjs');
    page.page.button('Agent access (MCP)').tap();
    page.wait();
    page.page.button('Download react-mcp.mjs').tap();
    page.wait();
    expect(page.host.saved, isEmpty);
    expect(page.page.text('Could not save react-mcp.mjs').exists, isTrue);
  });

  test('the panel speaks the language of the page', () {
    final ScreenTester page = _open();
    page.page.run(() => page.console.languages.choose('de_DE').ignore());
    page.wait();
    page.page.button('Agentenzugriff (MCP)').tap();
    page.wait();
    expect(page.page.text('Entwurf ändern').exists, isTrue);
  });
}
