package art.arcane.react.client.maps;

/** Tracks open map views and feeds them {@code MapFrame}s. */
public final class MapClient {
  private MapClient() {
  }

  /** Registers frame listeners; called once from {@code ReactClient.init}. */
  public static void install() {
  }

  public static MapView open(String rendererId, int gridW, int gridH) {
    return new MapView(-1, rendererId, gridW, gridH);
  }

  static void close(MapView view) {
  }
}
