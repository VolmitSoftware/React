package art.arcane.react.client.ui;

/** A full screen the platform hosts. Input methods return true when they consumed the event. */
public interface UiScreen {
  void init(int width, int height);

  void render(UiDraw draw, int mouseX, int mouseY, long nowMs);

  default boolean mouse(UiMouseEvent event) {
    return false;
  }

  default boolean scroll(double mouseX, double mouseY, double amount) {
    return false;
  }

  default boolean key(UiKeyEvent event) {
    return false;
  }

  default boolean character(int codePoint, int modifiers) {
    return false;
  }

  default void closed() {
  }

  /** True when the game's own HUD (crosshair, hotbar, status bars) hides while this screen is open. */
  default boolean hidesGameHud() {
    return false;
  }
}
