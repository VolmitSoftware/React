package art.arcane.react.client.ui.kit;

import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Offscreen review shots: every kit component in every state per skin and theme, a greyscale copy to check states by
 * shape, the console mockup over a dusk and a daylight backdrop, and the glyph set.
 */
class GalleryShotTest {
  private final long[] now = {5_000_000L};

  @BeforeEach
  void clock() {
    Motion.clock(() -> now[0]);
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  private void look(Style style, Theme theme) {
    now[0] += 100_000L;
    Tokens.look(new ClientLook(theme, style));
    now[0] += 10_000L;
  }

  @Test
  void galleryCoversEverySkinThemeAndState() throws IOException {
    Path directory = Shots.directory().resolve("gallery");
    long surfaces = SurfaceSlot.usedBytes();
    for (Style style : Style.values()) {
      for (Theme theme : Theme.ALL) {
        look(style, theme);
        KitGallery gallery = new KitGallery(now[0] + 1_000L);
        now[0] += 1_000L;
        Path out = directory.resolve(style.id() + "-" + theme.id() + ".png");
        Shots.png((UiDraw draw) -> gallery.paint(draw, false), KitGallery.WIDTH, KitGallery.HEIGHT, 2.0, out);
        gallery.close();
        assertEquals(surfaces, SurfaceSlot.usedBytes());
        if (theme == Theme.MONO) {
          grey(out, directory.resolve(style.id() + "-mono-grey.png"));
          look(style, theme);
          KitGallery small = new KitGallery(now[0] + 1_000L);
          now[0] += 1_000L;
          Shots.png((UiDraw draw) -> small.paint(draw, false), KitGallery.WIDTH, KitGallery.HEIGHT, 1.0,
              directory.resolve(style.id() + "-mono-x1.png"));
          small.close();
        }
      }
    }
    for (Style style : Style.values()) {
      for (String name : new String[] {"mono", "cyan", "amber", "ice", "mono-grey", "mono-x1"}) {
        assertTrue(Files.size(directory.resolve(style.id() + "-" + name + ".png")) > 10_000L, style.id() + " " + name);
      }
    }
  }

  @Test
  void consoleMockupRendersOverDuskAndDaylight() throws IOException {
    Path directory = Shots.directory().resolve("console");
    for (Style style : Style.values()) {
      for (Theme theme : Theme.ALL) {
        for (boolean daylight : new boolean[] {false, true}) {
          look(style, theme);
          ConsoleMockup mockup = new ConsoleMockup(now[0] + 1_000L);
          now[0] += 1_000L;
          Path out = directory.resolve(style.id() + "-" + theme.id() + (daylight ? "-day" : "-dusk") + ".png");
          Shots.png((UiDraw draw) -> mockup.paint(draw, daylight), ConsoleMockup.WIDTH, ConsoleMockup.HEIGHT, 2.0,
              out);
          assertTrue(Files.size(out) > 10_000L);
        }
      }
    }
  }

  @Test
  void glyphsRenderAtEverySize() throws IOException {
    look(Style.WIRE, Theme.MONO);
    Path out = Shots.directory().resolve("gallery-glyphs").resolve("glyphs.png");
    Shots.png(GalleryShotTest::glyphs, 420, 220, 2.0, out);
    BufferedImage image = ImageIO.read(out.toFile());
    assertEquals(840, image.getWidth());
  }

  private static void glyphs(UiDraw draw) {
    Fixtures.backdrop(draw, 420, 220);
    Theme theme = Tokens.current().theme();
    int top = 4;
    Glyph[] all = Glyph.values();
    for (int size : new int[] {8, 12, 16, 24}) {
      draw.text("glyphs " + size, 8, top, theme.sub(), UiFont.CAPTION);
      top += 10;
      int perRow = (420 - 16) / (size + 6);
      for (int index = 0; index < all.length; index++) {
        int gx = 8 + (index % perRow) * (size + 6);
        int gy = top + (index / perRow) * (size + 6);
        int colour = all[index] == Glyph.GOOD ? Tokens.GOOD : all[index] == Glyph.WARN ? Tokens.WARN
            : all[index] == Glyph.BAD ? Tokens.BAD : theme.line();
        draw.glyph(all[index], gx, gy, size, colour);
      }
      top += ((all.length + perRow - 1) / perRow) * (size + 6) + 4;
    }
  }

  private static void grey(Path source, Path out) throws IOException {
    BufferedImage image = ImageIO.read(source.toFile());
    for (int y = 0; y < image.getHeight(); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        image.setRGB(x, y, KitGallery.grey(image.getRGB(x, y)));
      }
    }
    ImageIO.write(image, "png", out.toFile());
  }
}
