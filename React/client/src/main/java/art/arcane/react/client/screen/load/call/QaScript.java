package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.kit.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** A scripted check as a list of steps, each waiting for its condition; a step that times out fails the script. */
abstract class QaScript implements QaTask {
  private final List<Step> steps = new ArrayList<>();
  private int index;
  private long startedAtMs = -1L;
  private boolean failed;

  /** Waits up to {@code timeoutMs} for {@code done}. */
  protected final void await(String name, long timeoutMs, BooleanSupplier done) {
    steps.add(new Step(name, timeoutMs, done));
  }

  /** Runs {@code action} once. */
  protected final void act(String name, Runnable action) {
    steps.add(new Step(name, 0L, () -> {
      action.run();
      return true;
    }));
  }

  protected final void fail(String line) {
    failed = true;
    Qa.log("FAIL " + line);
  }

  protected final void pass(String line) {
    Qa.log("PASS " + line);
  }

  /** Presses the centre of {@code target} through the screen on display, as a click would. */
  protected static void click(Component target) {
    clickAt(target.x() + target.w() / 2.0, target.y() + target.h() / 2.0);
  }

  protected static void clickAt(double x, double y) {
    UiScreen screen = Qa.screen();
    if (screen != null) {
      screen.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
      screen.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, UiKeys.MOUSE_LEFT, 0));
    }
  }

  protected static void press(int key) {
    UiScreen screen = Qa.screen();
    if (screen != null) {
      screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, key, 0, 0));
      screen.key(new UiKeyEvent(UiKeyEvent.Action.RELEASE, key, 0, 0));
    }
  }

  @Override
  public final boolean pump() {
    if (failed || index >= steps.size()) {
      return true;
    }
    Step step = steps.get(index);
    long now = Motion.now();
    if (startedAtMs < 0L) {
      startedAtMs = now;
    }
    if (step.done.getAsBoolean()) {
      index++;
      startedAtMs = -1L;
    } else if (now - startedAtMs > step.timeoutMs) {
      fail(step.name + " timed out");
    }
    return failed || index >= steps.size();
  }

  private record Step(String name, long timeoutMs, BooleanSupplier done) {
  }
}
