package art.arcane.react.client.testing;

import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiScreen;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;

/** Offscreen PNGs of screens and HUD layouts. */
public final class Shots {
  /** A dark world-like backdrop, so translucent panels read as they do in game. */
  public static final int BACKDROP = 0xFF2B3036;

  private Shots() {
  }

  /** The directory the build hands tests through {@code -PreactShots}, else {@code build/shots}. */
  public static Path directory() {
    return Paths.get(System.getProperty("react.shots", "build/shots"));
  }

  public static Path png(UiScreen screen, int width, int height, double scale, Path out) {
    return png((UiDraw draw) -> {
      screen.init(width, height);
      screen.render(draw, -1, -1, Motion.now());
    }, width, height, scale, out);
  }

  public static Path png(Consumer<UiDraw> painter, int width, int height, double scale, Path out) {
    SoftwareDraw draw = new SoftwareDraw(width, height, scale);
    try {
      draw.fill(0, 0, width, height, BACKDROP);
      painter.accept(draw);
      Path parent = out.toAbsolutePath().getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      ImageIO.write(draw.image(), "png", out.toFile());
      return out;
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    } finally {
      draw.dispose();
    }
  }
}
