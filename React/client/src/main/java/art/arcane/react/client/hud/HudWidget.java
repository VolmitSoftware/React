package art.arcane.react.client.hud;

import art.arcane.react.client.ui.UiDraw;

import java.util.Set;

/** One HUD element. Neither method may allocate once its data is steady. */
public interface HudWidget {
  String id();

  /** Writes the unscaled size into {@code out}; 0 by 0 hides the widget for this frame. */
  void measure(UiDraw draw, HudFrame frame, Size out);

  /** Draws at the origin; the renderer has already translated and scaled. */
  void render(UiDraw draw, HudFrame frame, Size size);

  /** The sampler ids this widget needs streamed. */
  Set<String> samplers();

  /** False when the resize handle changes the widget's scale instead of its width. */
  default boolean widthAdjustable() {
    return true;
  }

  /** Releases surfaces and server views; the widget is not used again. */
  default void close() {
  }
}
