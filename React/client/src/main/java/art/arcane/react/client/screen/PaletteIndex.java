package art.arcane.react.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every palette entry the places offer, and the ranking over them: a name that starts with the query, then one with a
 * word that starts with it, then one that holds its letters in order. Entries of the open place rank first within a
 * tier. An empty query lists the recently used entries.
 */
public final class PaletteIndex {
  private static final int PREFIX = 0;
  private static final int WORD = 1;
  private static final int SUBSEQUENCE = 2;
  private static final int NONE = -1;

  private final List<Item> items = new ArrayList<>();
  private final Map<String, Item> byKey = new HashMap<>();

  private record Item(PaletteEntry entry, String place, String lower, int order) {
  }

  private record Hit(Item item, int score, boolean local) {
  }

  /** The key a recent list stores: kind and id. */
  public static String key(PaletteEntry entry) {
    return entry.kind().name() + ":" + entry.id();
  }

  public void clear() {
    items.clear();
    byKey.clear();
  }

  /** Where place {@code placeId} adds its entries; a second entry with the same kind and id is ignored. */
  public PaletteSink sink(String placeId) {
    return (PaletteEntry entry) -> {
      if (entry == null || entry.name() == null) {
        return;
      }
      String key = key(entry);
      if (byKey.containsKey(key)) {
        return;
      }
      Item item = new Item(entry, placeId, entry.name().toLowerCase(Locale.ROOT), items.size());
      items.add(item);
      byKey.put(key, item);
    };
  }

  public int size() {
    return items.size();
  }

  /** The entry stored under {@code key}, or null. */
  public PaletteEntry entry(String key) {
    Item item = byKey.get(key);
    return item == null ? null : item.entry();
  }

  /**
   * Up to {@code limit} entries for {@code query}, narrowed to {@code filter} when it is not null. With an empty query
   * the recent entries come first; then, under a filter, the rest of that kind, else the places.
   */
  public List<PaletteEntry> rank(String query, PaletteEntry.Kind filter, String openPlace, List<String> recents,
      int limit) {
    List<PaletteEntry> out = new ArrayList<>();
    String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    if (needle.isEmpty()) {
      for (String key : recents) {
        Item item = byKey.get(key);
        if (item != null && (filter == null || item.entry().kind() == filter) && out.size() < limit) {
          out.add(item.entry());
        }
      }
      PaletteEntry.Kind fill = filter != null ? filter : out.isEmpty() ? PaletteEntry.Kind.PLACE : null;
      for (Item item : items) {
        if (out.size() >= limit || fill == null) {
          break;
        }
        if (item.entry().kind() == fill && !out.contains(item.entry())) {
          out.add(item.entry());
        }
      }
      return out;
    }
    List<Hit> hits = new ArrayList<>();
    for (Item item : items) {
      if (filter != null && item.entry().kind() != filter) {
        continue;
      }
      int score = score(item.lower(), needle);
      if (score != NONE) {
        hits.add(new Hit(item, score, item.place() != null && item.place().equals(openPlace)));
      }
    }
    hits.sort(Comparator.comparingInt(Hit::score).thenComparing((Hit hit) -> !hit.local())
        .thenComparingInt((Hit hit) -> hit.item().order()));
    for (int index = 0; index < hits.size() && index < limit; index++) {
      out.add(hits.get(index).item().entry());
    }
    return out;
  }

  /** The tier {@code name} reaches for {@code query}, both lower case; -1 when it does not match. */
  static int score(String name, String query) {
    if (name.startsWith(query)) {
      return PREFIX;
    }
    for (int index = 1; index < name.length(); index++) {
      if (!Character.isLetterOrDigit(name.charAt(index - 1)) && name.startsWith(query, index)) {
        return WORD;
      }
    }
    int at = 0;
    for (int index = 0; index < name.length() && at < query.length(); index++) {
      if (name.charAt(index) == query.charAt(at)) {
        at++;
      }
    }
    return at == query.length() ? SUBSEQUENCE : NONE;
  }
}
