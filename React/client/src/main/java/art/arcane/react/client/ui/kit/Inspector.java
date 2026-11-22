package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.Tokens;

/**
 * The pane that details the row under the pointer or focus, else the committed selection. It keeps the last previewed
 * item while the pointer crosses gaps and returns to the selection {@link Tokens#INSPECTOR_RETURN_MS} after the pointer
 * leaves the list. Its height is reserved when it shows nothing.
 */
public class Inspector<T> extends Pane {
  private T committed;
  private T previewed;
  private long leftAtMs = Long.MIN_VALUE;

  public Inspector(boolean foot) {
    super(PaneRole.INSPECTOR, foot);
  }

  /** The pointer or focus is on {@code item}. */
  public void preview(T item) {
    previewed = item;
    leftAtMs = Long.MIN_VALUE;
  }

  /** The pointer left the list at {@code nowMs}. */
  public void leave(long nowMs) {
    if (previewed != null && leftAtMs == Long.MIN_VALUE) {
      leftAtMs = nowMs;
    }
  }

  public void commit(T item) {
    committed = item;
  }

  public T committed() {
    return committed;
  }

  /** What the inspector shows at {@code nowMs}: the preview, or the committed item once the return delay passed. */
  public T shown(long nowMs) {
    if (previewed != null && leftAtMs != Long.MIN_VALUE && nowMs - leftAtMs >= Tokens.INSPECTOR_RETURN_MS) {
      previewed = null;
      leftAtMs = Long.MIN_VALUE;
    }
    return previewed != null ? previewed : committed;
  }

  public void clear() {
    committed = null;
    previewed = null;
    leftAtMs = Long.MIN_VALUE;
  }
}
