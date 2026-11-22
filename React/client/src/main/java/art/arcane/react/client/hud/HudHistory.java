package art.arcane.react.client.hud;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * Undo and redo for HUD edit, {@link #LIMIT} steps each. A change recorded with the same merge key as the one before it
 * joins that step, so a run of nudges or one slider drag undoes at once.
 */
final class HudHistory {
  static final int LIMIT = 64;

  private final Deque<HudLayout> undo = new ArrayDeque<>();
  private final Deque<HudLayout> redo = new ArrayDeque<>();
  private String lastKey;

  /** Records {@code before} as the state a new change left; {@code mergeKey} null never merges. */
  void record(HudLayout before, String mergeKey) {
    redo.clear();
    if (mergeKey != null && mergeKey.equals(lastKey) && !undo.isEmpty()) {
      return;
    }
    lastKey = mergeKey;
    undo.addFirst(before);
    while (undo.size() > LIMIT) {
      undo.removeLast();
    }
  }

  /** The layout to go back to from {@code current}, or null when there is none. */
  HudLayout undo(HudLayout current) {
    HudLayout previous = undo.pollFirst();
    if (previous != null) {
      redo.addFirst(Objects.requireNonNull(current));
      lastKey = null;
    }
    return previous;
  }

  /** The layout an undo left, or null when there is none. */
  HudLayout redo(HudLayout current) {
    HudLayout next = redo.pollFirst();
    if (next != null) {
      undo.addFirst(Objects.requireNonNull(current));
      lastKey = null;
    }
    return next;
  }

  /** The next change starts its own step even with the same merge key. */
  void split() {
    lastKey = null;
  }

  void clear() {
    undo.clear();
    redo.clear();
    lastKey = null;
  }

  int undoDepth() {
    return undo.size();
  }

  int redoDepth() {
    return redo.size();
  }
}
