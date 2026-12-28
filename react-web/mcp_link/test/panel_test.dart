import 'package:arcane_ui/workbench.dart';
import 'package:arcane_ui_test/arcane_ui_test.dart';
import 'package:mcp_link/mcp_link.dart';
import 'package:mcp_link/panel.dart';
import 'package:test/test.dart';

import 'demo.dart';
import 'fake_host.dart';

void main() {
  late FakeHost host;
  late McpLink link;
  late PageDriver page;
  late List<String> copied;
  late int downloads;

  void open({double width = 1280}) {
    host = FakeHost();
    copied = <String>[];
    downloads = 0;
    page = PageDriver(const SizedBox(), width: width);
    page.run(
      () => link = McpLink(
        surface: demo,
        host: host,
        answer: (ToolCall call) async => const <String, Object?>{},
      ),
    );
    page.show(
      WorkPage(
        theme: workbenchTheme('Demo', WorkAccent.sky),
        child: McpMark(
          link: link,
          guide: 'https://demo.example/mcp',
          onDownload: () => downloads += 1,
          onCopy: copied.add,
        ),
      ),
    );
    addTearDown(() {
      page.run(link.dispose);
      page.dispose();
    });
  }

  /// Settles what the page asks of the browser.
  void settle() => page.pump(const Duration(milliseconds: 10));

  void turnOn() {
    page.button(RegExp('Agent access')).tap();
    page.field('Read only').tap();
    settle();
  }

  test('off shows access, program and command, and no state', () {
    open();
    page.button('Agent access (MCP)').tap();
    expect(page.field('Off').isChecked, isTrue);
    page
        .link(
          'While access is on, every program of your user account can use it.',
        )
        .tap();
    expect(page.window.opened, <String>['https://demo.example/mcp']);
    page.text('node ~/Downloads/demo-mcp.mjs').mustExist();
    page.text('Status').mustBeGone();
    page.mustBeSound();
  });

  test('a choice turns access on and the state follows the connection', () {
    open();
    turnOn();
    expect(link.access, Access.read);
    page.text('Waiting for demo-mcp.mjs').mustExist();
    page.button('Agent access (MCP), Waiting for demo-mcp.mjs').mustExist();
    page.run(() => host.sockets.single.shake(host.key!));
    page.text('Connected').mustExist();
    page.button('Try now').mustBeGone();
    page.field('Edit draft').tap();
    settle();
    expect(link.access, Access.edit);
    page.text('Connected').mustExist();
    page.field('Off').tap();
    page.text('Status').mustBeGone();
    page.mustBeSound();
  });

  test('each state that needs a person says what to do', () {
    open();
    host.allowed = Permission.denied;
    turnOn();
    page.text('Blocked by the browser').mustExist();
    page
        .text(
          'Allow access to apps on this device in the site settings of the browser.',
        )
        .mustExist();
    page.button('Try now').mustBeGone();

    host.allowed = Permission.granted;
    page.run(host.permissionChanged);
    settle();
    page.run(() => host.sockets.last.shake(newSecret()));
    page.text('Wrong key').mustExist();
    page
        .text('Download demo-mcp.mjs again and restart your MCP client.')
        .mustExist();
    page.pump(const Duration(seconds: 3));
    page.run(() => host.sockets.last.shake(host.key!, mark: 'other'));
    page.text('Other version').mustExist();
    page.run(() => host.sockets.last.say(<String, Object?>{'type': 'taken'}));
    page.text('Another page has the access').mustExist();
    expect(page.field('Off').isChecked, isTrue);

    host.reaches = false;
    page.field('Read only').tap();
    page.text('Not possible in this browser').mustExist();
    page.mustBeSound();
  });

  test('try now tries now', () {
    open();
    turnOn();
    page.run(host.sockets.single.end);
    page.pump(const Duration(minutes: 11));
    for (int turn = 0; turn < 20 && !host.sockets.last.closed; turn += 1) {
      page.run(host.sockets.last.end);
      page.pump(const Duration(minutes: 11));
    }
    page.text('Not connected').mustExist();
    final int before = host.sockets.length;
    page.button('Try now').tap();
    settle();
    expect(host.sockets, hasLength(before + 1));
  });

  test('download, copy and new key do what they say', () {
    open();
    page.button('Agent access (MCP)').tap();
    page.button('Download demo-mcp.mjs').tap();
    page.button('Copy command').tap();
    expect(downloads, 1);
    expect(copied, <String>['node ~/Downloads/demo-mcp.mjs']);
    final String? before = host.key;
    page.button('New key').tap();
    expect(host.key, isNot(before));
    expect(isSecret(host.key), isTrue);
  });

  test('on a phone the panel is a sheet', () {
    open(width: 390);
    page.button('Agent access (MCP)').tap();
    page.dialog('Agent access (MCP)').mustExist();
    page.mustBeSound();
  });
}
