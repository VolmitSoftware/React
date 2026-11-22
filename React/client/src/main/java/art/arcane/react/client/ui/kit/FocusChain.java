package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Keyboard traversal over a screen's components in visual order. Tab and Shift+Tab cycle and wrap; arrow keys first go
 * to the focused component, then move to the nearest neighbour that way, scoring {@code primary + secondary * 4};
 * Enter and Space activate. The mark shows only after a key press and hides on any mouse move. Focus returns by
 * {@link Component#id} after a rebuild and to the opener when an overlay closes.
 *
 * <p>With {@link #glide(boolean)} on, the chain paints the mark itself through {@link #paint}, gliding between
 * rectangles over {@link Tokens#FOCUS_MS}; components then draw none of their own.
 */
public final class FocusChain {
  private final List<Component> members = new ArrayList<>();
  private final Deque<String> openers = new ArrayDeque<>();
  private Component current;
  private boolean visible;
  private boolean glide;
  private float markX;
  private float markY;
  private float markW;
  private float markH;
  private float fromX;
  private float fromY;
  private float fromW;
  private float fromH;
  private long movedAtMs = Long.MIN_VALUE;
  private boolean placed;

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

  public void focus(Component component, boolean show) {
    if (current != null && current != component) {
      current.focus(false, false);
      startGlide();
    }
    current = component;
    visible = component != null && show;
    if (component != null) {
      component.focus(true, show && !glide);
    }
  }

  /** True when the focus mark shows. */
  public boolean markVisible() {
    return visible && current != null;
  }

  /** Paints the mark from the chain, gliding between controls, instead of each control painting its own. */
  public void glide(boolean value) {
    glide = value;
    if (current != null) {
      current.focus(true, visible && !glide);
    }
  }

  /** The id of the focused member, or empty. */
  public String focusedId() {
    return current == null ? "" : current.id();
  }

  /** Focuses the member with {@code id}, keeping whether the mark showed; true when one was found. */
  public boolean restore(String id) {
    if (id == null || id.isEmpty()) {
      return false;
    }
    for (int index = 0; index < members.size(); index++) {
      Component member = members.get(index);
      if (member.focusable() && id.equals(member.id())) {
        boolean show = visible;
        current = null;
        focus(member, show);
        return true;
      }
    }
    return false;
  }

  /** An overlay opens: remembers the focused control so {@link #overlayClosed} can return to it. */
  public void overlayOpened() {
    openers.push(focusedId());
  }

  /** The top overlay closed: focus returns to the control that opened it. */
  public void overlayClosed() {
    if (!openers.isEmpty()) {
      restore(openers.pop());
    }
  }

  /** Draws the focus mark when the chain owns it; call after the members render. */
  public void paint(UiDraw draw, RenderContext context) {
    if (!glide || !markVisible()) {
      placed = false;
      return;
    }
    float t = placed ? Motion.Ease.outCubic(Motion.progress(movedAtMs, Tokens.FOCUS_MS)) : 1.0F;
    markX = fromX + (current.x() - fromX) * t;
    markY = fromY + (current.y() - fromY) * t;
    markW = fromW + (current.w() - fromW) * t;
    markH = fromH + (current.h() - fromH) * t;
    placed = true;
    context.skin().focus(draw, Math.round(markX), Math.round(markY), Math.round(markW), Math.round(markH),
        context.theme());
  }

  private void startGlide() {
    fromX = placed ? markX : current.x();
    fromY = placed ? markY : current.y();
    fromW = placed ? markW : current.w();
    fromH = placed ? markH : current.h();
    movedAtMs = Motion.now();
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
        Component target = current;
        if (target == null || !target.activate()) {
          return false;
        }
        if (current == target) {
          visible = true;
          target.focus(true, !glide);
        }
        return true;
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

  /** Hides the mark on any pointer move; a press focuses the member it hits, or clears focus when it hits none. */
  public void mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.MOVE) {
      if (visible) {
        visible = false;
        if (current != null) {
          current.focus(true, false);
        }
      }
      return;
    }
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

  /**
   * Moves focus {@code direction} steps without wrapping. Past the last (or before the first) focusable member it clears
   * focus and returns false, so an enclosing chain can take the key.
   */
  public boolean advance(int direction) {
    int count = members.size();
    int start = current == null ? (direction > 0 ? -1 : count) : members.indexOf(current);
    for (int index = start + direction; index >= 0 && index < count; index += direction) {
      Component candidate = members.get(index);
      if (candidate.focusable()) {
        focus(candidate, true);
        return true;
      }
    }
    blur();
    return false;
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
