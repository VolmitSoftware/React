package art.arcane.react.client.screen.load;

import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Pane;

import java.util.List;

/**
 * The shared body of LOAD's own dimensions: the pane split on the content grid, the tools rectangle the dimension
 * switch leaves free, and the depth walk of the compact class (Right or Enter deeper, Left and Backspace back up).
 */
abstract class PaneDimension implements LoadDimension {
  protected final LoadSources sources;
  protected final Columns.Split split;
  protected PlaceHost host;
  protected Columns columns;
  protected int toolsX;
  protected int toolsY;
  protected int toolsW;
  protected int toolsH;

  PaneDimension(LoadSources sources, Columns.Split split) {
    this.sources = sources;
    this.split = split;
  }

  @Override
  public void attach(PlaceHost value) {
    host = value;
  }

  @Override
  public void layout(Columns grid, int x, int y, int w, int h) {
    columns = grid;
    toolsX = x;
    toolsY = y;
    toolsW = w;
    toolsH = h;
    if (grid != null) {
      layout();
    }
  }

  /** Lays the panes out after the grid or the tools rectangle changed. */
  protected abstract void layout();

  /** True while a modal sheet holds the keys. */
  boolean modal() {
    return false;
  }

  /** The dimension's components in visual order: panes and controls, for keyboard traversal. */
  abstract List<Component> parts();

  protected final boolean visible(int pane) {
    return columns != null && columns.visible(split, pane);
  }

  /** Places {@code target} as pane {@code pane} of the split, with its separator, between {@code top} and its height. */
  protected final void place(Pane target, int pane, int top, int height) {
    columns.place(target, split, pane, top, height);
  }

  protected final int paneX(int pane) {
    return columns.paneX(split, pane);
  }

  protected final int paneW(int pane) {
    return columns.paneW(split, pane);
  }

  /** True when the stage carries the inspector as a foot strip. */
  protected final boolean footStrip() {
    return columns != null && columns.footStrip(split);
  }

  protected final boolean compact() {
    return columns != null && columns.width() == Columns.Width.COMPACT;
  }

  /** Moves one pane deeper or shallower in the compact class; false when there is nowhere to go. */
  protected final boolean deeper(int direction) {
    if (!compact()) {
      return false;
    }
    int next = Math.max(0, Math.min(split.count() - 1, columns.depth() + direction));
    if (next == columns.depth()) {
      return false;
    }
    columns.depth(next);
    layout();
    return true;
  }

  /** Right, Enter and Left walk the compact panes. */
  protected final boolean depthKey(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.RIGHT:
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        return deeper(1);
      case UiKeys.LEFT:
        return deeper(-1);
      default:
        return false;
    }
  }

  @Override
  public boolean back() {
    return deeper(-1);
  }

  protected final void go(Route route) {
    if (host != null) {
      host.go(route);
    }
  }

  protected static int rows(int height) {
    return Math.max(0, height / Tokens.ROW);
  }
}
