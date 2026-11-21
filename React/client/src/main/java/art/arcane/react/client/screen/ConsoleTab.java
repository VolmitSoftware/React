package art.arcane.react.client.screen;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;

/** One console tab. A fresh instance serves one open console. */
public interface ConsoleTab {
  String id();

  /** Lang key of the tab's title. */
  String titleKey();

  Glyph glyph();

  /** The least role that sees the tab. */
  ClientRole minRole();

  default void opened() {
  }

  default void closed() {
  }

  /** The console closed for good; releases what {@link #closed()} kept for the tab's return. */
  default void dispose() {
  }

  /** Lets the tab open another tab; called once before {@link #opened()}. */
  default void navigator(ConsoleNavigator navigator) {
  }

  /** Narrows the tab to {@code argument}, as another tab asked through {@link ConsoleNavigator#open}. */
  default void focus(String argument) {
  }

  /** The tab's content rectangle in GUI units. */
  void bounds(int x, int y, int w, int h);

  void render(UiDraw draw, RenderContext context);

  default boolean mouse(UiMouseEvent event) {
    return false;
  }

  default boolean scroll(double mouseX, double mouseY, double amount) {
    return false;
  }

  default boolean key(UiKeyEvent event) {
    return false;
  }

  default boolean character(int codePoint, int modifiers) {
    return false;
  }
}
