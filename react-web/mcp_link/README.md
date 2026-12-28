# mcp_link

Lets a program on the computer read and edit what an editor in the browser has open, over MCP. The same package stands in `react-web`, `gloss-web` and `animus-web`, unchanged.

```
MCP client  --stdio-->  react-mcp.mjs  <--WebSocket on 127.0.0.1--  the page
```

The client starts `react-mcp.mjs` with Node 20 or newer. The page connects to it while access is on, and answers every call. The program only carries messages.

| Folder | What it holds |
| --- | --- |
| `lib/mcp_link.dart` | Tools and their arguments, the grant, the page's half of the connection, revisions, JSON pointers. Pure Dart |
| `lib/web.dart` | The browser behind `LinkHost`: socket, permission, storage of the key |
| `lib/panel.dart` | The mark in the footer and its panel, in Arcane UI |
| `program/core.mjs` | MCP, the handshake, the hub and WebSocket frames. No input or output of its own |
| `program/main.mjs` | Standard input and output, and the port |
| `tool/build.dart` | Puts the two parts and the data of an editor into one file |

## The file

The build writes `react-mcp.mjs` beside the page, with the name, version, port, tools, prompts and instructions of the editor from their Dart definitions. Two places in it are still empty: the key and the address of the page. The button in the panel fills them and saves the file.

The key is 32 random bytes that belong to this browser. It is in the storage of the page and in the downloaded file, and nowhere else. **New key** in the panel makes every file from before worthless.

Each editor has one port: React 28461, Gloss 28462, Animus 28463. The numbers lie below the ports that systems hand out by themselves.

## Handshake

Every message is one JSON text in one WebSocket message. *Client* is the side that connects, *hub* the program that has the port. Nonces, proofs and the key are base64url without padding, a nonce has 32 random bytes.

| | From | Message |
| --- | --- | --- |
| 1 | client | `{"type":"hello","link":1,"role":"page","nonce":C}` |
| 2 | hub | `{"type":"challenge","nonce":H}` |
| 3 | client | `{"type":"proof","proof":P}` |
| 4 | hub | `{"type":"welcome","proof":Q,"surface":S,"version":V}` |
| 5 | client | `{"type":"ready","surface":S}` |

```
P = HMAC-SHA-256(key, "mcp-link 1\nreact\npage\n" + H + "\n" + C)
Q = HMAC-SHA-256(key, "mcp-link 1\nreact\nhub\n"  + C + "\n" + H)
```

- `role` is `page` for the page and `peer` for a second program. It stands in the proof, as `hub` does in the answer, so the proof of one side is of no use as the proof of another.
- Both sides compare in constant time. Whoever is wrong is cut off, with code 4401 and no reason.
- The client proves first. The hub says nothing about itself or the page before that.
- Before step 4 a message may have 4 KiB, and the whole handshake 10 seconds.
- `surface` is a hash over the names, arguments and rights of the tools. When the two differ, every tool answers that the file has to be downloaded again, and the panel says so too.

After that:

| From | Message |
| --- | --- |
| hub to page, peer to hub | `{"type":"call","id":1,"tool":"react_project","arguments":{}}`, from a peer also with its `surface` |
| hub to page, peer to hub | `{"type":"cancel","id":1}` |
| page to hub, hub to peer | `{"type":"answer","id":1,"data":{}}` or `{"type":"answer","id":1,"error":"A sentence."}` |
| hub to page | `{"type":"taken"}`, then code 4409: another page has the access now |

A message may have 32 MiB, a call 3 minutes. The page works on one edit at a time. It checks the grant and the arguments again itself and never relies on the program for that.

## Several programs, several pages

A second program finds the port taken. It connects to the first as a `peer`, with the same handshake, and its calls go through there. When the first one ends, the others try the port again and one of them gets it. The page connects anew.

One page at a time has the access. A second one that proves the key takes it, and the first turns itself off and says so.

## Waiting for a program

A browser writes a line into its console for each connection that is refused. A page cannot prevent that. So it tries after 3, 6, 12, 24 and 48 seconds and then once a minute, and stops ten minutes after the last sign of a person: turning access on, coming back to the window, or **Try now**. Chrome folds the lines into one with a counter. While the browser forbids the connection the page does not try at all, and it tries again by itself once that changes.

## Browsers

As of December 2026:

- **Chrome and Edge** ask once per site whether it may reach apps on this device. That covers WebSockets [since version 147](https://developer.chrome.com/release-notes/147). The setting is called ["Apps on device"](https://github.com/chromium/chromium/blob/main/components/site_settings_strings.grdp).
- **Firefox** asks too. Local network access covers WebSockets [since version 154](https://www.firefox.com/en-US/firefox/154.0/releasenotes/). The permission is called ["Access this device"](https://github.com/mozilla-firefox/firefox/blob/main/browser/locales/en-US/browser/sitePermissions.ftl).
- **Safari** treats `ws://127.0.0.1` as mixed content on an https page and has no permission for it ([bug 171934](https://bugs.webkit.org/show_bug.cgi?id=171934), open). The panel says so and offers nothing else.
- A page opened from disk is no https page, so nothing of this holds it back.

## What somebody could try

| Who | Tries | What happens |
| --- | --- | --- |
| Another web page | Connects to the port | Its `Origin` is not the one in the file, so the program closes the connection without an answer. The page can tell that something listens on the port, but not whether an editor is open |
| Another web page | Points its own domain at 127.0.0.1 | The `Host` header names that domain, and the connection closes |
| Another user of the computer | Connects to the port and forges the headers | Has no key. The hub sends a random number and closes after the wrong proof |
| Another user of the computer | Reads the file in Downloads | The program takes the rights of all others from its file when it starts. Before the first start the rights of the folder decide |
| Another user or program | Takes the port first and waits for the page | Gets one proof that is good for its own random number only, and no answer it can use. The page hears no valid proof and says nothing more. The real program reports that the port is taken |
| The same | Passes messages between the page and a real program | The real program can only connect as a `peer` then, and the proof of a peer is not that of a hub |
| Another program of the same user | Reads the file or the storage of the browser | Can do what the person can do. Nothing here prevents that, and the panel says it. Turning access off ends it |
| A stale file | Runs with the key of before | The hub and the page have different keys, no proof is valid, and the panel asks for a new download |
| A file from another version of the page | Runs with other tools | The key fits, the `surface` does not. Every call answers that the file has to be downloaded again |
| Two pages | Both have access on | The later one has it, the earlier one is off |
| Two clients | Both edit | The page takes one edit after the other. Each edit names the revision it is based on, and the second is refused when the first has changed it |
| A client | Sends broken or very large messages | Over 32 MiB, without a mask, or not JSON: the connection closes. Wrong arguments: an error that names the argument |

What remains: a program that has the port can keep the page from connecting, and an HTML file opened from disk in Chrome shares its storage with every other HTML file opened from disk, so such a file could read the key of a page opened from disk. It could take the access from the page and give an assistant false answers, but it could not read what the page holds.

## Adding it to an editor

```dart
const McpSurface surface = McpSurface(
  id: 'demo',
  title: 'Demo Editor',
  version: '1.0.0',
  port: 28464,
  instructions: 'Start with demo_project.',
  tools: <McpTool>[
    McpTool('project', 'The open project and its revision.'),
    McpTool(
      'edit',
      'Renames the project. One undoable step.',
      arguments: <String, Arg>{
        'revision': TextArg(needed: true),
        'name': TextArg(needed: true),
        'dryRun': FlagArg(),
      },
      edits: true,
      tries: 'dryRun',
    ),
  ],
);

Future<Json> answer(ToolCall call) async => switch (call.tool) {
  'project' => <String, Object?>{'name': project.name},
  'edit' => project.rename(call.text('name')!, tries: call.flag('dryRun')),
  _ => throw const Refusal('Unknown tool.'),
};

final McpLink link = McpLink(surface: surface, answer: answer, host: BrowserLink('demo'));
```

1. `McpMark(link: link, ...)` goes into the footer. It brings the panel.
2. `link.choose(Access.off)` when another workspace or server is opened.
3. `app/tool/mcp_file.dart` calls `buildProgram(surface, path)` from `mcp_link/tool/build.dart`, and `tool/web.sh` runs it before `tool/site.py`.
4. `link.fileFrom(template)` fills in the key and the address. The page saves it as `surface.file`.

A tool answers with a map. `png` in it, as base64, becomes a picture. A `Refusal` is a sentence that says what to do.

The package refuses an edit while the person types in a field of the page. A tool that only shows another part of the page counts as an edit, too. `call.check()` stands before every change that comes after an `await`: it ends a call that was cancelled or has lost its access.

`EditSteps` holds the edits that programs made, for undo and redo. `paged`, `readAt` and `changeAt` cut lists into pages and read and change JSON by pointer.

## Test

```bash
dart analyze && dart test
node --test program/test/*.test.mjs
```

The tests open no port, so they do not reach the calls of `listen` and `connect` in `program/main.mjs`.

`program/test/process.mjs` runs a downloaded file as a process with an MCP client, and pipes in place of the port. The browser check of an editor hands it the sockets of the page:

```js
const program = new Program('react-mcp.mjs', 28461);
await context.routeWebSocket('ws://127.0.0.1:28461/mcp', line => program.carry(line, 'https://react.test'));
await program.call('react_project');
```
