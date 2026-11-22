package art.arcane.react.client.screen;

import art.arcane.react.client.maps.MapPick;

import java.util.function.Consumer;

/**
 * A HUD map widget asking for a renderer: the one it shows now (empty for none), its wall size, and the callbacks for
 * a pick and for leaving unchanged. {@link ConsoleScreen#pickMap} parks it here and opens {@code maps?pick=1}; the MAPS
 * place takes it with {@link #take()}.
 */
public record MapPickRequest(String current, int gridW, int gridH, Consumer<MapPick> onPick, Runnable onCancel) {
  private static volatile MapPickRequest pending;

  static void pending(MapPickRequest request) {
    pending = request;
  }

  /** The waiting request, which is then no longer waiting; null when there is none. */
  public static MapPickRequest take() {
    MapPickRequest request = pending;
    pending = null;
    return request;
  }

  /** The waiting request, left in place; null when there is none. */
  public static MapPickRequest peek() {
    return pending;
  }
}
