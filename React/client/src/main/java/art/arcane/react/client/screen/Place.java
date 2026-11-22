package art.arcane.react.client.screen;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;

import java.util.List;

/**
 * One of the console's four places. A fresh instance serves one open console: {@link #attach} once, then
 * {@link #opened}/{@link #closed} as the player enters and leaves it, and {@link #dispose} when the console closes.
 * Input methods return true when they consumed the event.
 */
public interface Place {
  String id();

  /** Lang key of the place name in the top bar. */
  String titleKey();

  Glyph glyph();

  /** The least role that may enter. */
  ClientRole minRole();

  void attach(PlaceHost host);

  void opened();

  void closed();

  void dispose();

  /** Shows {@code route}, whose first segment is this place's id. */
  void navigate(Route route);

  /** The route the place shows now. */
  Route route();

  /** The breadcrumb after the place name, built when the route changes. */
  List<Crumb> crumbs();

  /** The content grid and the rectangle for the place's tools at the right of the context bar. */
  void layout(Columns columns, int toolsX, int toolsY, int toolsW, int toolsH);

  void render(UiDraw draw, RenderContext context);

  /** Escape or Backspace inside the place: true when it went up a level itself. */
  boolean back();

  boolean mouse(UiMouseEvent event);

  boolean scroll(double mouseX, double mouseY, double amount);

  boolean key(UiKeyEvent event);

  boolean character(int codePoint, int modifiers);

  /** Adds the place's palette entries. */
  void index(PaletteSink sink);

  /** A scripted check; the reply is logged, null when the command is not the place's. */
  String qa(String command, String[] args);

  /** How many of the context bar's twelve columns the place's tools take; the breadcrumb gets the rest. */
  default int toolsColumns() {
    return Tokens.COLUMNS / 2;
  }
}
