package art.arcane.react.client.screen;

import java.util.HashMap;
import java.util.Map;

/**
 * What one place remembers for the session: its last route, the selection and scroll of each pane by pane id, and the
 * time window. The console reopens a place where it was left.
 */
public final class Memory {
  private final Map<String, String> selections = new HashMap<>();
  private final Map<String, Double> scrolls = new HashMap<>();
  private Route route = Route.EMPTY;
  private String window = "";

  public Route route() {
    return route;
  }

  public void route(Route value) {
    route = value == null ? Route.EMPTY : value;
  }

  /** The selected row id of pane {@code paneId}, or null. */
  public String selection(String paneId) {
    return selections.get(paneId);
  }

  public void selection(String paneId, String rowId) {
    if (rowId == null) {
      selections.remove(paneId);
    } else {
      selections.put(paneId, rowId);
    }
  }

  public double scroll(String paneId) {
    Double value = scrolls.get(paneId);
    return value == null ? 0.0 : value;
  }

  public void scroll(String paneId, double offset) {
    scrolls.put(paneId, offset);
  }

  /** The time window id, such as {@code 1h}; empty for the place's default. */
  public String window() {
    return window;
  }

  public void window(String value) {
    window = value == null ? "" : value;
  }
}
