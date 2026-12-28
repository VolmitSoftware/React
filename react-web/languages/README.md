# Translating React Web

Every language has a folder with five JSON files, one per area of the page: `shared`, `servers`, `watch`, `code` and `operate`. The build joins them into the one file that is published, `languages/<locale>.json`.

To translate, change only the values. Placeholders such as `{server}`, `{count}` and `{action}` stay as they are but may move within a sentence. Product names, commands, addresses, sampler ids and protocol words such as `React`, `RCT3`, `TPS`, `MSPT`, `HTTP` and `WebSocket` stay too.

A language that reads from the right needs no direction marks around a placeholder. The page keeps names and values in their own order there.

The key says what a short English word means:

- `screen.config_editor.preset.light` is the preset that saves the most; `screen.settings.light_theme` is the bright theme.
- `screen.logs.resume`, `screen.logs.pause` and `screen.logs.clear` act on the log.
- `pair.pair` is the verb for connecting a server with this browser; `pair.link` is the link that the server prints for it.
- `chart.sample` and `screen.metrics.samples` are measurements.
- `screen.world_overrides.title` means settings of single Minecraft worlds, and `screen.heatmaps.event_impact_pie` means a pie chart.

The English texts and their placeholders are in the code, in `app/lib/localization/text/<area>_text.dart`. After changing them there, sort the files of that area, which also takes the English texts over:

```bash
cd app
dart run tool/locale_catalog.dart --sort servers
dart run tool/locale_catalog.dart --check
```

`--check` finds missing, unknown and empty texts, changed placeholders, unbalanced brackets, letters of another writing system and texts that are still English. A text that reads the same in English is listed in `app/tool/same_as_english/<area>.json`, under the language or under `*` for several.

The install manifests take their name and description from `app.title` and `app.description`. After changing one of these run `dart run tool/locale_catalog.dart --write-manifests`.
