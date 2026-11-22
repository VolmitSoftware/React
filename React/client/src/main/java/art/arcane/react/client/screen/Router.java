package art.arcane.react.client.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The console's session memory: the route it closed on, each place's {@link Memory}, and the palette entries used
 * last. One instance lives for the connection; it clears when the player leaves the server.
 */
public final class Router {
  /** The router of the current connection. */
  public static final Router SESSION = new Router();
  public static final int RECENTS = 7;

  private final Map<String, Memory> memories = new HashMap<>();
  private final List<String> recents = new ArrayList<>();
  private Route last = Route.EMPTY;

  /** The route the console closed on; {@link Route#EMPTY} before the first close. */
  public Route last() {
    return last;
  }

  public void last(Route route) {
    last = route == null ? Route.EMPTY : route;
  }

  public Memory memory(String placeId) {
    return memories.computeIfAbsent(placeId, (String id) -> new Memory());
  }

  /** Where entering place {@code placeId} lands: its remembered route, else the place itself. */
  public Route entry(String placeId) {
    Memory memory = memories.get(placeId);
    Route remembered = memory == null ? Route.EMPTY : memory.route();
    return remembered.isEmpty() || !remembered.place().equals(placeId) ? Route.of(placeId) : remembered;
  }

  /** Records {@code route} as shown: the place remembers it and the console reopens on it. */
  public void shown(Route route) {
    if (route == null || route.isEmpty()) {
      return;
    }
    memory(route.place()).route(route);
    last = route;
  }

  /** One level up from {@code route}: its parameters go first, then its last segment; null at a bare place route. */
  public static Route up(Route route) {
    if (route == null || route.isEmpty()) {
      return null;
    }
    if (route.depth() > 1) {
      return route.parent();
    }
    return route.params().isEmpty() ? null : route.parent();
  }

  /** Puts palette entry {@code key} at the front of the recent list. */
  public void used(String key) {
    recents.remove(key);
    recents.add(0, key);
    while (recents.size() > RECENTS) {
      recents.remove(recents.size() - 1);
    }
  }

  /** Palette entry keys, most recent first. */
  public List<String> recents() {
    return recents;
  }

  /** Forgets everything; the next console opens on HEALTH. */
  public void clear() {
    memories.clear();
    recents.clear();
    last = Route.EMPTY;
  }
}
