package art.arcane.react.client.ui;

import art.arcane.react.client.ui.kit.Header;
import art.arcane.react.client.ui.skin.SlabSkin;
import art.arcane.react.client.ui.skin.WireSkin;
import art.arcane.react.client.ui.kit.Frame;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LookTest {
  private final long[] now = {50_000L};

  @BeforeEach
  void setUp() {
    Motion.clock(() -> now[0]);
    Tokens.look(ClientLook.DEFAULT);
    now[0] += 10_000L;
  }

  @AfterEach
  void tearDown() {
    LookReset.reset();
  }

  @Test
  void themeChangeCrossFadesOverTwoHundredMilliseconds() {
    RenderContext context = new RenderContext();
    Tokens.theme(Theme.AMBER);
    context.set(0, 0, now[0]);
    assertEquals(Theme.MONO.line(), context.theme().line());
    now[0] += Tokens.THEME_FADE_MS / 2;
    context.set(0, 0, now[0]);
    int middle = context.theme().line();
    assertNotEquals(Theme.MONO.line(), middle);
    assertNotEquals(Theme.AMBER.line(), middle);
    Theme cached = context.theme();
    assertSame(cached, new RenderContext().set(0, 0, now[0]).theme());
    now[0] += Tokens.THEME_FADE_MS;
    context.set(0, 0, now[0]);
    assertSame(Theme.AMBER, context.theme());
  }

  @Test
  void styleChangeRedrawsTheFrameAccent() {
    Frame frame = new Frame("REACT", FrameRole.PANEL);
    frame.bounds(0, 0, 100, 60);
    RenderContext context = new RenderContext();
    frame.render(new NullDraw(200, 100, 2.0), context.set(0, 0, now[0]));
    assertEquals(1.0F, frame.reveal());
    Tokens.style(Style.SLAB);
    frame.render(new NullDraw(200, 100, 2.0), context.set(0, 0, now[0]));
    assertEquals(0.0F, frame.reveal());
    now[0] += Tokens.OPEN_MS;
    frame.render(new NullDraw(200, 100, 2.0), context.set(0, 0, now[0]));
    assertEquals(1.0F, frame.reveal());
  }

  @Test
  void themeChipCyclesTheTheme() {
    Header header = new Header("REACT");
    header.bounds(0, 0, 200, Tokens.HEADER);
    assertTrue(header.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, 200 - 4, 8, 0, 0)));
    assertSame(Theme.CYAN, Tokens.current().theme());
    assertTrue(header.activate());
    assertSame(Theme.AMBER, Tokens.current().theme());
    assertTrue(!header.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, 20, 8, 0, 0)));
  }

  @Test
  void wireVeilKeepsLabelsReadable() {
    for (Theme theme : Theme.ALL) {
      for (float alpha : new float[] {WireSkin.HUD_VEIL, SlabSkin.HUD_VEIL, (theme.panel() >>> 24) / 255.0F}) {
        int backdrop = over(Tokens.alpha(theme.panel(), alpha), 0xFF808080);
        assertTrue(contrast(theme.sub(), backdrop) >= 4.5, theme.id() + " at " + alpha);
      }
    }
  }

  @Test
  void hudVeilKeepsLabelsReadableAgainstADaySky() {
    for (Theme theme : Theme.ALL) {
      for (float alpha : new float[] {WireSkin.HUD_VEIL, SlabSkin.HUD_VEIL}) {
        int backdrop = over(Tokens.alpha(theme.panel(), alpha), 0xFF9EC2FF);
        assertTrue(contrast(theme.sub(), backdrop) >= 4.5, theme.id() + " at " + alpha);
      }
    }
  }

  private static int over(int top, int bottom) {
    float alpha = (top >>> 24) / 255.0F;
    int result = 0xFF000000;
    for (int shift = 0; shift < 24; shift += 8) {
      int a = (top >>> shift) & 0xFF;
      int b = (bottom >>> shift) & 0xFF;
      result |= Math.round(a * alpha + b * (1.0F - alpha)) << shift;
    }
    return result;
  }

  private static double contrast(int a, int b) {
    double first = luminance(a);
    double second = luminance(b);
    return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05);
  }

  private static double luminance(int argb) {
    return 0.2126 * channel((argb >>> 16) & 0xFF) + 0.7152 * channel((argb >>> 8) & 0xFF) + 0.0722 * channel(argb & 0xFF);
  }

  private static double channel(int value) {
    double c = value / 255.0;
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  }
}
