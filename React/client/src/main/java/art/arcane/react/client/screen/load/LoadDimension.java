package art.arcane.react.client.screen.load;

import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;

import java.util.List;

/**
 * One of LOAD's four dimensions (OWNER, WORLD, CHUNK, CALL), switched in LOAD's context bar. It has the life cycle of
 * a place: {@link #attach} once, {@link #opened}/{@link #closed} as it is shown and left, {@link #dispose} when the
 * console closes. Input methods return true when they consumed the event.
 */
public interface LoadDimension {
  /** The route segment after {@code load}: owner, world, chunk or call. */
  String id();

  /** Lang key of the dimension's name in the switch. */
  String titleKey();

  void attach(PlaceHost host);

  void opened();

  void closed();

  void dispose();

  /** Shows {@code route}, which starts {@code load/<id>}. */
  void navigate(Route route);

  Route route();

  /** The breadcrumb after the dimension's own crumb. */
  List<Crumb> crumbs();

  /** The content grid, and the part of the context bar's tools rectangle the dimension switch leaves free. */
  void layout(Columns columns, int toolsX, int toolsY, int toolsW, int toolsH);

  void render(UiDraw draw, RenderContext context);

  boolean back();

  boolean mouse(UiMouseEvent event);

  boolean scroll(double mouseX, double mouseY, double amount);

  boolean key(UiKeyEvent event);

  boolean character(int codePoint, int modifiers);

  void index(PaletteSink sink);

  String qa(String command, String[] args);
}
