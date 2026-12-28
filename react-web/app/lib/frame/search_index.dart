/// Everything that the search finds, and how it finds it.
library;

import 'package:arcane_ui/arcane_ui.dart' show ArcaneIcon, IconData;

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../routes/place.dart';

/// The headings of the search in their order.
enum SearchGroup {
  recent(SharedText.searchRecent),

  /// The places of the open server, whose name is the heading.
  here(SharedText.searchPlaces),
  places(SharedText.searchPlaces),
  servers(SharedText.pageFleetServers),
  metrics(SharedText.metricsTitle),
  features(SharedText.searchFeatures),
  actions(SharedText.actionsTitle),
  plugins(SharedText.pagePluginsTitle),
  settings(SharedText.settingsTitle),
  map(SharedText.pageMapTitle);

  const SearchGroup(this._title);

  final SharedText _title;

  String title({String? server, bool modded = false}) =>
      this == here && server != null
      ? server
      : reactorText(
          this == plugins && modded ? SharedText.pageModsTitle : _title,
        );
}

/// The server that a hit is on.
typedef HitServer = ({String id, String name});

/// One thing to open or to set.
final class SearchHit {
  const SearchHit({
    required this.id,
    required this.group,
    required this.name,
    this.words = '',
    this.icon,
    this.end = '',
    this.metric,
    this.server,
    this.on,
    this.place,
    this.run,
  }) : assert((place == null) != (run == null), 'It opens or it does');

  /// Unique in the whole search.
  final String id;
  final SearchGroup group;
  final String name;

  /// What else finds it, such as its id and its category.
  final String words;
  final IconData? icon;

  /// Stands at the end of the row, such as "Off".
  final String end;

  /// The sampler whose value stands there instead.
  final String? metric;

  /// The server whose state stands there.
  final String? server;

  /// Its name helps to find the hit, and stands at the end of the row unless
  /// that server is the open one.
  final HitServer? on;
  final Place? place;
  final void Function()? run;
}

/// The matches of one group.
final class SearchPart {
  const SearchPart(this.group, this.hits, this.total);

  final SearchGroup group;
  final List<SearchHit> hits;

  /// With those that are not in [hits].
  final int total;
}

/// So many matches of a group show until a person asks for all of them.
const int kSearchGroupLimit = 8;

List<String> searchWords(String query) => query
    .toLowerCase()
    .split(RegExp(r'\s+'))
    .where((String word) => word.isNotEmpty)
    .toList();

/// The hits with every word of [query] somewhere, those with all of them in
/// the name first. A word for the server alone finds none of what is on it.
/// Groups in [whole] are not shortened.
List<SearchPart> search(
  List<SearchHit> hits,
  String query, {
  Set<SearchGroup> whole = const <SearchGroup>{},
}) {
  final List<String> words = searchWords(query);
  if (words.isEmpty) return const <SearchPart>[];
  final Map<SearchGroup, List<SearchHit>> named =
      <SearchGroup, List<SearchHit>>{};
  final Map<SearchGroup, List<SearchHit>> others =
      <SearchGroup, List<SearchHit>>{};
  for (final SearchHit hit in hits) {
    final String own = '${hit.name} ${hit.words}'.toLowerCase();
    if (hit.on != null && !words.any(own.contains)) continue;
    final String server = hit.on?.name.toLowerCase() ?? '';
    final String name = '${hit.name.toLowerCase()} $server';
    final String all = '$own $server';
    if (hit.group == SearchGroup.map) {
      (named[hit.group] ??= <SearchHit>[]).add(hit);
    } else if (words.every(name.contains)) {
      (named[hit.group] ??= <SearchHit>[]).add(hit);
    } else if (words.every(all.contains)) {
      (others[hit.group] ??= <SearchHit>[]).add(hit);
    }
  }
  return <SearchPart>[
    for (final SearchGroup group in SearchGroup.values)
      if (<SearchHit>[...?named[group], ...?others[group]]
          case final List<SearchHit> found when found.isNotEmpty)
        SearchPart(
          group,
          whole.contains(group) || found.length <= kSearchGroupLimit
              ? found
              : found.sublist(0, kSearchGroupLimit),
          found.length,
        ),
  ];
}

final RegExp _spot = RegExp(
  r'^\s*(-?\d{1,8})(?:\s*,\s*|\s+)(?:(-?\d{1,4})(?:\s*,\s*|\s+))?(-?\d{1,8})\s*$',
);

/// "120, -340" and "120 64 -340" as a point on the map: x and z.
({int x, int z})? spotOf(String query) {
  final RegExpMatch? match = _spot.firstMatch(query);
  return match == null
      ? null
      : (x: int.parse(match[1]!), z: int.parse(match[3]!));
}

/// The one on [serverId] that a pair of numbers asks for.
SearchHit? mapHit(String query, String serverId) {
  final ({int x, int z})? spot = spotOf(query);
  return spot == null
      ? null
      : SearchHit(
          id: 'map',
          group: SearchGroup.map,
          name: reactorText(SharedText.searchOnMap, <String, Object?>{
            'place': '${spot.x}, ${spot.z}',
          }),
          icon: ArcaneIcon.map,
          place: MapPlace(serverId, x: spot.x, z: spot.z),
        );
}
