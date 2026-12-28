# React Web

The page that watches and controls servers with React. Pairings stay in the browser, and [react.volmitsoftware.com](https://react.volmitsoftware.com/) serves only static files.

| Folder | What it holds |
| --- | --- |
| `app/` | Models, connections, state, texts and screens. No browser library, so its tests run on the Dart VM |
| `web/` | The browser behind `app/lib/host/react_host.dart`, and the page itself in `web/web/` |
| `languages/` | The texts in 18 languages ([how to translate](languages/README.md)) |
| `mcp_link/` | The connection to MCP clients on the same computer, with [its protocol](mcp_link/README.md). The same package stands in the other editors |
| `tool/` | The build and the browser checks |

## Build

Dart 3.13.5 and Python 3. Local copies of `arcane_ui` and `arcane_ui_jaspr` go into a `pubspec_overrides.yaml` in `app/`, `web/` and `mcp_link/`, which Git ignores.

```bash
(cd mcp_link && dart pub get)
(cd app && dart pub get)
(cd web && dart pub get)
tool/web.sh
```

`build/jaspr/` is for hosting, `build/local/` opens from disk, and `build/checks/` is for the browser checks. `-D` arguments go to the compiler: `REACTOR_LANGUAGE=de_DE` sets the language of a browser without a choice, and `REACTOR_LANGUAGE_URL` names a file with texts of your own in place of `reactor-language.json` beside the page.

## Open

Open `build/local/index.html`. It has sample servers and needs no network. In Chrome every HTML file that is opened from disk can read what this page stores, the key of its `react-mcp.mjs` too.

For live connections, `app/tool/fake_server.dart` imitates a fleet and prints a pairing link for each server. `--origin` is the address that serves `build/jaspr/`. That server has to answer an address without a file with `index.html`, as `firebase.json` does.

```bash
(cd app && dart run tool/fake_server.dart --port=8821 --origin=http://127.0.0.1:8820 --servers=5)
```

A real server gives a link with `/react web pair`. The origin of the page has to be in `allowedOrigins` in `plugins/React/web.toml`. A page over HTTPS reaches a server only through an HTTPS address (`advertisedUrl`) or the [relay](https://github.com/VolmitSoftware/VolmLib/tree/master/editor-relay).

## MCP

**Agent access (MCP)** at the bottom right of the page lets a program on the computer read what the page shows, and prepare settings that the person saves. Its tools are in `app/lib/mcp/surface.dart`. `tool/web.sh` writes them into `react-mcp.mjs`, the program that a person downloads from the panel and adds to an MCP client. It needs Node 20.

The access is off after every start and when the paired servers change. No tool sends anything to a server but the text of an API pack for a check.

## Test

```bash
(cd mcp_link && dart analyze && dart test && node --test program/test/*.test.mjs)
(cd app && dart analyze && dart test && dart run tool/locale_catalog.dart --check)
(cd web && dart analyze)
node tool/walk.cjs
for check in tool/checks/*.cjs; do node "$check"; done
```

`dart test -x socket` leaves out the tests that open a port. The browser checks open both builds in a headless Chromium without a server; `PLAYWRIGHT_MODULE` names the folder of the Playwright package, and `BROWSER` the program of another Chrome.

`node tool/walk.cjs` is the full walk: every place, menu and dialog at 1600, 768 and 390 px, light and dark, hosted and from disk, and then Advanced, German, Hebrew and twice the size. With `--short` it goes through the hosted build in one theme per width. `--build disk --only servers --width 390` limits it to one part in one window.

## Publish

A push to `master` that changes this folder runs all of these checks, the walk with `--short`, and deploys to Firebase Hosting (`react-web-plugin`). The workflow needs the secret `SERVICE_ACCOUNT`, a service account that may deploy there.
