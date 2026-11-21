package art.arcane.react.client.ui;

/** A pointer event in GUI units. {@code button} is the GLFW button; {@code modifiers} are {@link UiKeys} mod bits. */
public record UiMouseEvent(Action action, double x, double y, int button, int modifiers) {
  public enum Action {
    PRESS,
    RELEASE,
    DRAG,
    MOVE
  }
}
