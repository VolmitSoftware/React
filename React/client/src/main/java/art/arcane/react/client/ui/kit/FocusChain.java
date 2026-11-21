package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Keyboard traversal over a screen's components in visual order. Tab and Shift+Tab cycle; arrow keys first go to the
 * focused component, then move to the nearest neighbour that way; Enter and Space activate. A click focuses what it
 * hits without showing the ring.
 */
public final class FocusChain {
  private final List<Component> members = new ArrayList<>();
  private Component current;

  /** Adds {@code component} in traversal order. */
  public FocusChain add(Component component) {
    members.add(component);
    return this;
  }

  public void clear() {
    blur();
    members.clear();
  }

  public Component current() {
    return current;
  }

  public void focus(Component component, boolean visible) {
    if (current != null && current != component) {
      current.focus(false, false);
    }
    current = component;
    if (component != null) {
      component.focus(true, visible);
    }
  }

  public void blur() {
    focus(null, false);
  }

  /** Routes a key: the focused component first, then traversal. */
  public boolean key(UiKeyEvent event) {
    if (current != null && current.key(event)) {
      return true;
    }
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.TAB:
        step(event.shift() ? -1 : 1);
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
      case UiKeys.SPACE:
        if (current != null && current.activate()) {
          current.focus(true, true);
          return true;
        }
        return false;
      case UiKeys.LEFT:
        return toward(-1, 0);
      case UiKeys.RIGHT:
        return toward(1, 0);
      case UiKeys.UP:
        return toward(0, -1);
      case UiKeys.DOWN:
        return toward(0, 1);
      default:
        return false;
    }
  }

  /** Focuses the focusable member under a press, or clears focus when the press hits none. */
  public void mouse(UiMouseEvent event) {
    if (event.action() != UiMouseEvent.Action.PRESS) {
      return;
    }
    for (int index = 0; index < members.size(); index++) {
      Component member = members.get(index);
      if (member.focusable() && member.contains(event.x(), event.y())) {
        focus(member, false);
        return;
      }
    }
    blur();
  }

  /** Moves focus {@code direction} steps through the focusable members, wrapping. */
  public void step(int direction) {
    int count = members.size();
    if (count == 0) {
      return;
    }
    int start = current == null ? (direction > 0 ? -1 : count) : members.indexOf(current);
    for (int offset = 1; offset <= count; offset++) {
      int index = Math.floorMod(start + direction * offset, count);
      Component candidate = members.get(index);
      if (candidate.focusable()) {
        focus(candidate, true);
        return;
      }
    }
  }

  private boolean toward(int dx, int dy) {
    if (current == null) {
      step(1);
      return current != null;
    }
    int fromX = current.x() + current.w() / 2;
    int fromY = current.y() + current.h() / 2;
    Component best = null;
    long bestScore = Long.MAX_VALUE;
    for (int index = 0; index < members.size(); index++) {
      Component candidate = members.get(index);
      if (candidate == current || !candidate.focusable()) {
        continue;
      }
      int toX = candidate.x() + candidate.w() / 2;
      int toY = candidate.y() + candidate.h() / 2;
      int primary = dx != 0 ? (toX - fromX) * dx : (toY - fromY) * dy;
      if (primary <= 0) {
        continue;
      }
      int secondary = dx != 0
          ? gap(current.y(), current.y() + current.h(), candidate.y(), candidate.y() + candidate.h())
          : gap(current.x(), current.x() + current.w(), candidate.x(), candidate.x() + candidate.w());
      long score = primary + secondary * 4L;
      if (score < bestScore) {
        bestScore = score;
        best = candidate;
      }
    }
    if (best == null) {
      return false;
    }
    focus(best, true);
    return true;
  }

  private static int gap(int startA, int endA, int startB, int endB) {
    if (endB <= startA) {
      return startA - endB + 1;
    }
    if (startB >= endA) {
      return startB - endA + 1;
    }
    return 0;
  }
}
