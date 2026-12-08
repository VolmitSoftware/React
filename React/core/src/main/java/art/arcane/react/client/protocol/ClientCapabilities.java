package art.arcane.react.client.protocol;

/** Capability bits carried by {@code Hello}, {@code Offer} and {@code Accept}. */
public final class ClientCapabilities {
  public static final int HUD = 1;
  public static final int API = 2;
  public static final int EVENTS = 4;
  public static final int OPERATE = 8;
  public static final int ADMIN = 16;
  public static final int MAPS = 32;
  /** Server menus open as native client screens instead of chest menus. */
  public static final int SCREENS = 64;
  public static final int MAP_PROJECTIONS = 128;
  public static final int ALL = HUD | API | EVENTS | OPERATE | ADMIN | MAPS | SCREENS | MAP_PROJECTIONS;

  private ClientCapabilities() {
  }

  public static boolean has(int mask, int capability) {
    return capability != 0 && (mask & capability) == capability;
  }
}
