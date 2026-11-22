package art.arcane.react.client.screen.controls;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The commits made this session, newest first, so Ctrl+Z can send each one's previous value. It holds
 * {@link #DEPTH} commits and covers server and client settings alike.
 */
public final class Undo {
  public static final int DEPTH = 32;
  public static final Undo SESSION = new Undo();

  private record Entry(String label, Runnable revert) {
  }

  private final Deque<Entry> entries = new ArrayDeque<>();

  /** Records a commit; {@code revert} sends the value it replaced. */
  public void push(String label, Runnable revert) {
    entries.push(new Entry(label, revert));
    while (entries.size() > DEPTH) {
      entries.removeLast();
    }
  }

  /** Undoes the newest commit; the label of what was undone, or null when there is none. */
  public String pop() {
    Entry entry = entries.poll();
    if (entry == null) {
      return null;
    }
    entry.revert().run();
    return entry.label();
  }

  public int size() {
    return entries.size();
  }

  public void clear() {
    entries.clear();
  }
}
