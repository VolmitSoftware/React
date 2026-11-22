package art.arcane.react.client.hud;

import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.UiDraw;

import java.util.Set;

/** One HUD element. Neither method may allocate once its data is steady. */
public interface HudWidget {
  String id();

  /**
   * Writes the size to draw at, in widget units, into {@code out}: the frame's box where it asks for one, the widget's
   * own otherwise. 0 by 0 hides the widget for this frame.
   */
  void measure(UiDraw draw, HudFrame frame, Size out);

  /** The smallest box, in widget units, that the style's layout still reads at. */
  void minimum(Style style, Size out);

  /** Draws at the origin; the renderer has already translated and scaled. */
  void render(UiDraw draw, HudFrame frame, Size size);

  /** The sampler ids this widget needs streamed. */
  Set<String> samplers();

  /** Releases surfaces and server views; the widget is not used again. */
  default void close() {
  }
}
