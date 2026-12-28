/// Collects what the search can find now, from what the page knows.
library;

import 'package:arcane_ui/arcane_ui.dart' show ArcaneIcon, IconData;

import '../console.dart';
import '../localization/reactor_locale.dart';
import '../localization/reactor_text.dart';
import '../localization/text/code_text.dart';
import '../localization/text/shared_text.dart';
import '../localization/text/watch_text.dart';
import '../model/action_descriptor.dart';
import '../model/control_item.dart';
import '../model/metric_catalog.dart';
import '../model/owner_info.dart';
import '../model/sampler_sample.dart';
import '../routes/place.dart';
import '../service/client_interfaces.dart';
import '../state/control_list_controller.dart';
import '../state/notifier.dart';
import '../state/preferences.dart';
import '../state/server_session.dart';
import '../state/undo.dart';
import 'go_to.dart';
import 'place_names.dart';
import 'search_index.dart';

/// The lists that the search reads. Listening loads them.
List<Watchable> searchSources(ReactConsole console) {
  final ServerSession? open = console.stage.server;
  return <Watchable>[
    for (final ServerSession server
        in open == null
            ? console.fleet.sessions
            : <ServerSession>[open]) ...<Watchable>[
      server.identity,
      if (server.supports<IActionClient>()) server.actions,
    ],
    if (open != null) ...<Watchable>[
      if (open.supports<IControlClient>()) ...<Watchable>[
        open.features,
        open.tweaks,
      ],
      if (open.supports<IOwnerClient>()) open.owners,
    ],
  ];
}

List<SearchHit> searchHits(ReactConsole console) {
  final ServerSession? server = console.stage.server;
  final List<SearchHit> hits = <SearchHit>[
    if (server != null) ..._places(server, SearchGroup.here),
    for (final (Place place, IconData icon) in <(Place, IconData)>[
      (const ServersPlace(), ArcaneIcon.network),
      (const AlertsPlace(), ArcaneIcon.bell),
      (const PairPlace(), ArcaneIcon.plus),
      (const SettingsPlace(), ArcaneIcon.settings),
    ])
      _place(place, placeName(place), icon),
    for (final ServerSession each in console.fleet.sessions)
      SearchHit(
        id: 'server ${each.serverId}',
        group: SearchGroup.servers,
        name: each.label,
        words: <String>[
          each.credential.host,
          ...console.tags.tagsFor(each.serverId),
        ].join(' '),
        icon: ArcaneIcon.server,
        server: each.serverId,
        place: placeOn(console, each.serverId),
      ),
    if (server != null) ...<SearchHit>[
      ..._values(console, server),
      ..._actions(console, server),
      ..._lists(server),
    ] else
      for (final ServerSession each in console.fleet.sessions) ...<SearchHit>[
        ..._places(each, SearchGroup.places),
        ..._values(console, each),
        ..._actions(console, each),
      ],
    ..._settings(console),
  ];
  return <SearchHit>[..._recent(console, hits), ...hits];
}

HitServer _on(ServerSession server) =>
    (id: server.serverId, name: server.label);

SearchHit _place(
  Place place,
  String name,
  IconData icon, {
  SearchGroup group = SearchGroup.places,
  HitServer? on,
}) => SearchHit(
  id: 'place ${place.address}',
  group: group,
  name: name,
  icon: icon,
  on: on,
  place: place,
);

List<SearchHit> _places(ServerSession server, SearchGroup group) {
  final String id = server.serverId;
  final bool modded = server.identity.modded;
  final bool proxy = server.identity.proxy;
  SearchHit place(Place place, String name, IconData icon) =>
      _place(place, name, icon, group: group, on: _on(server));
  return <SearchHit>[
    for (final ServerPlaceKind kind in ServerPlaceKind.values)
      if (!proxy || kind.onProxy)
        place(kind.of(id), kind.name(modded: modded), kind.icon),
    place(
      SnapshotsPlace(id),
      reactorText(CodeText.profilerSnapshots),
      ArcaneIcon.clock,
    ),
    if (!proxy) ...<SearchHit>[
      if (server.supports<IPluginApiPackClient>())
        place(
          PacksPlace(id),
          reactorText(SharedText.pagePluginsApiPacks),
          ArcaneIcon.package,
        ),
      place(
        TuningPlace(id, tab: TuningTab.worlds),
        reactorText(WatchText.worldsTitle),
        ArcaneIcon.globe,
      ),
    ],
  ];
}

Iterable<SearchHit> _values(ReactConsole console, ServerSession server) sync* {
  final String id = server.serverId;
  final bool modded = server.identity.modded;
  final Map<String, SamplerSample> samples =
      console.live.server(id)?.snapshot?.byId ??
      const <String, SamplerSample>{};
  for (final SamplerSample sample in samples.values) {
    if (!sample.available) continue;
    yield SearchHit(
      id: 'metric $id ${sample.id}',
      group: SearchGroup.metrics,
      name: metricRow(sample.id).name(sample, modded: modded),
      words: '${sample.id} ${metricGroupOf(sample.id).title(modded: modded)}',
      icon: ArcaneIcon.chartLine,
      metric: sample.id,
      on: _on(server),
      place: MetricsPlace(id, metric: sample.id),
    );
  }
}

Iterable<SearchHit> _actions(ReactConsole console, ServerSession server) =>
    server.supports<IActionClient>()
    ? server.actions.actions.map(
        (ActionDescriptor action) => SearchHit(
          id: 'action ${server.serverId} ${action.id}',
          group: SearchGroup.actions,
          name: action.name,
          words: '${action.id} ${action.description}',
          icon: ArcaneIcon.play,
          on: _on(server),
          run: () => console.runAction(server, action, asks: true),
        ),
      )
    : const <SearchHit>[];

/// Its features, tweaks and plugins.
Iterable<SearchHit> _lists(ServerSession server) sync* {
  final String id = server.serverId;
  if (!server.identity.proxy && server.supports<IControlClient>()) {
    yield* _controls(server.features, id);
    yield* _controls(server.tweaks, id);
  }
  if (server.supports<IOwnerClient>()) {
    for (final OwnerInfo owner in server.owners.owners ?? const <OwnerInfo>[]) {
      yield SearchHit(
        id: 'plugin ${owner.id}',
        group: SearchGroup.plugins,
        name: owner.name,
        words: owner.id,
        icon: ArcaneIcon.puzzle,
        end: owner.version,
        place: PluginsPlace(id, owner: owner.id),
      );
    }
  }
}

Iterable<SearchHit> _controls(ControlListController list, String id) =>
    list.items.map(
      (ControlItem item) => SearchHit(
        id: 'control ${list.isTweaks} ${item.id}',
        group: SearchGroup.features,
        name: item.name,
        words: '${item.id} ${item.category}',
        icon: ArcaneIcon.slidersHorizontal,
        end: reactorText(
          item.enabled ? SharedText.switchOn : SharedText.switchOff,
        ),
        place: TuningPlace(
          id,
          kind: list.isTweaks ? 'tweaks' : null,
          query: item.name,
        ),
      ),
    );

/// The settings of this browser that take one press. Each can be taken back.
Iterable<SearchHit> _settings(ReactConsole console) sync* {
  SearchHit hit(
    SharedText name,
    String value, {
    required IconData icon,
    required void Function() set,
    String words = '',
  }) => SearchHit(
    id: 'setting ${name.key} $value',
    group: SearchGroup.settings,
    name: reactorText(SharedText.searchSetting, <String, Object?>{
      'name': reactorText(name),
      'value': value,
    }),
    words: words,
    icon: icon,
    run: set,
  );

  final Preferences preferences = console.preferences;
  for (final (ThemeChoice choice, SharedText text, IconData icon)
      in <(ThemeChoice, SharedText, IconData)>[
        (
          ThemeChoice.system,
          SharedText.settingsMatchSystem,
          ArcaneIcon.settings,
        ),
        (ThemeChoice.light, SharedText.settingsLightTheme, ArcaneIcon.sun),
        (ThemeChoice.dark, SharedText.settingsDarkTheme, ArcaneIcon.moon),
      ]) {
    if (choice == preferences.theme) continue;
    final String value = reactorText(text);
    yield hit(
      SharedText.settingsTheme,
      value,
      icon: icon,
      set: () {
        final ThemeChoice before = preferences.theme;
        preferences.theme = choice;
        _say(
          console,
          SharedText.settingsTheme,
          value,
          Undo(() => preferences.theme = before),
        );
      },
    );
  }
  for (final ReactorMode mode in ReactorMode.values) {
    if (mode == preferences.mode) continue;
    yield hit(
      SharedText.settingsDetail,
      reactorText(switch (mode) {
        ReactorMode.simple => SharedText.modeSimple,
        ReactorMode.advanced => SharedText.modeAdvanced,
      }),
      icon: ArcaneIcon.eye,
      set: () => console.showMode(mode),
    );
  }
  final ReactorLocaleDefinition current = console.languages.current;
  for (final ReactorLocaleDefinition language in reactorLocales) {
    if (language.code == current.code) continue;
    yield hit(
      SharedText.settingsLanguage,
      language.nativeName,
      words: language.code,
      icon: ArcaneIcon.languages,
      set: () => console.languages.choose(language.code).ignore(),
    );
  }
}

void _say(ReactConsole console, SharedText name, String value, Undo undo) =>
    console.messages.done(
      name.key,
      reactorText(SharedText.searchSetting, <String, Object?>{
        'name': reactorText(name),
        'value': value,
      }),
      undo: undo,
    );

/// What the search opened last and can still open.
Iterable<SearchHit> _recent(ReactConsole console, List<SearchHit> hits) sync* {
  for (final String address in console.used.opened) {
    for (final SearchHit hit in hits) {
      final Place? place = hit.place;
      if (place == null || '${place.address}' != address) continue;
      yield SearchHit(
        id: 'recent ${hit.id}',
        group: SearchGroup.recent,
        name: hit.name,
        icon: hit.icon,
        end: hit.end,
        metric: hit.metric,
        server: hit.server,
        on: hit.on,
        place: place,
      );
      break;
    }
  }
}
