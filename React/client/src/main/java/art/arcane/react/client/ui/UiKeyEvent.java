package art.arcane.react.client.ui;

/** A key event with GLFW key and scan codes; {@code modifiers} are {@link UiKeys} mod bits. */
public record UiKeyEvent(Action action, int key, int scanCode, int modifiers) {
  public boolean shift() {
    return (modifiers & UiKeys.MOD_SHIFT) != 0;
  }

  public boolean control() {
    return (modifiers & UiKeys.MOD_CONTROL) != 0;
  }

  public enum Action {
    PRESS,
    RELEASE,
    REPEAT
  }
}
