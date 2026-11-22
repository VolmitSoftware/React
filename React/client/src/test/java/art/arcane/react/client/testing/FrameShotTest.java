package art.arcane.react.client.testing;

import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiScreen;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrameShotTest {
  @BeforeEach
  void settledLook() {
    LookReset.reset();
  }

  @Test
  void stubFrameRendersToPng() throws IOException {
    Path out = Shots.png(new StubScreen(), 240, 120, 2.0, Shots.directory().resolve("frame-stub.png"));
    assertTrue(Files.size(out) > 0);
    BufferedImage image = ImageIO.read(out.toFile());
    assertEquals(480, image.getWidth());
    Theme theme = Tokens.current().theme();
    assertEquals(theme.line() | 0xFF000000, image.getRGB(40, 20) | 0xFF000000);
    assertNotEquals(Shots.BACKDROP, image.getRGB(40, 60));
    assertNotEquals(image.getRGB(300, 220), image.getRGB(40, 60));
  }

  private static final class StubScreen implements UiScreen {
    private static final int X = 10;
    private static final int Y = 10;
    private static final int INSET = 8;
    private final RenderContext context = new RenderContext();

    @Override
    public void init(int width, int height) {
    }

    @Override
    public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
      context.set(mouseX, mouseY, nowMs);
      Theme theme = context.theme();
      context.skin().frame(draw, X, Y, 180, 90, theme, FrameRole.CONSOLE, 1.0F, 0);
      int x = X + INSET;
      int y = Y + INSET;
      draw.text("19.98", x, y, theme.text(), UiFont.TITLE, true);
      draw.text("TPS", x, y + 16, theme.sub(), UiFont.CAPTION);
      draw.item("minecraft:diamond", x + 60, y, 16);
      draw.entity("minecraft:zombie", x + 80, y, 16);
      draw.block("minecraft:hopper", x + 100, y, 16);
      draw.ownerIcon("mod-create", x + 120, y, 16);
      draw.glyph(Glyph.TPS, x + 140, y, 16, theme.line());
      draw.text("4.5", x, y + 30, Tokens.GOOD, UiFont.BODY);
    }
  }
}
