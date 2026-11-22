package art.arcane.react.client.maps;

import java.util.function.Consumer;

/**
 * Where MAPS hands a renderer to the HUD as a new map widget. The HUD registers the handler; until it does, pinning is
 * unavailable. The console is already closed when the handler runs.
 */
public final class MapPin {
  private static volatile Consumer<MapPick> handler;

  private MapPin() {
  }

  /** Sets the handler that adds a map widget for a pick; null removes it. */
  public static void handler(Consumer<MapPick> value) {
    handler = value;
  }

  public static boolean available() {
    return handler != null;
  }

  /** Hands {@code pick} to the HUD; false when no handler is registered. */
  public static boolean pin(MapPick pick) {
    Consumer<MapPick> current = handler;
    if (current == null || pick == null) {
      return false;
    }
    current.accept(pick);
    return true;
  }
}
