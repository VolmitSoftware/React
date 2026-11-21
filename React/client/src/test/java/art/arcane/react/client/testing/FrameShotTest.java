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
import art.arcane.react.client.ui.kit.Frame;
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
    private final Frame frame = new Frame("REACT", FrameRole.CONSOLE);
    private final RenderContext context = new RenderContext();

    @Override
    public void init(int width, int height) {
      frame.bounds(10, 10, 180, 90);
    }

    @Override
    public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
      frame.render(draw, context.set(mouseX, mouseY, nowMs));
      Theme theme = context.theme();
      draw.text("19.98", frame.contentX(), frame.contentY(), theme.text(), UiFont.TITLE, true);
      draw.text("TPS", frame.contentX(), frame.contentY() + 16, theme.sub(), UiFont.CAPTION);
      draw.item("minecraft:diamond", frame.contentX() + 60, frame.contentY(), 16);
      draw.entity("minecraft:zombie", frame.contentX() + 80, frame.contentY(), 16);
      draw.block("minecraft:hopper", frame.contentX() + 100, frame.contentY(), 16);
      draw.ownerIcon("mod-create", frame.contentX() + 120, frame.contentY(), 16);
      draw.glyph(Glyph.TPS, frame.contentX() + 140, frame.contentY(), 16, theme.line());
      draw.text("4.5", frame.contentX(), frame.contentY() + 30, Tokens.GOOD, UiFont.BODY);
    }
  }
}
