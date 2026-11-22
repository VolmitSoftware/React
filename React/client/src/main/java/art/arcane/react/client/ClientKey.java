package art.arcane.react.client;

import art.arcane.react.client.ui.UiKeys;

/** A registered key mapping. */
@FunctionalInterface
public interface ClientKey {
  ClientKey NONE = () -> false;

  /** True once per press since the last call. */
  boolean consumeClick();

  /** The key the player bound it to, as a {@link UiKeys} code; {@link UiKeys#UNBOUND} for none or a mouse button. */
  default int boundKey() {
    return UiKeys.UNBOUND;
  }
}
