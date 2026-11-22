package art.arcane.react.client.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemeContrastTest {
  private static final int[] BACKDROPS = {0xFF000000, 0xFF2B3036, 0xFF808080};

  @Test
  void textAndSubPassOverEveryPanel() {
    for (Theme theme : Theme.ALL) {
      for (int backdrop : BACKDROPS) {
        int panel = over(theme.panel(), backdrop);
        double text = contrast(theme.text(), panel);
        double sub = contrast(theme.sub(), panel);
        assertTrue(text >= 4.5, theme.id() + " text " + text + " over " + Integer.toHexString(backdrop));
        assertTrue(sub >= 4.5, theme.id() + " sub " + sub + " over " + Integer.toHexString(backdrop));
      }
    }
  }

  @Test
  void statusColoursPassOverEveryPanel() {
    for (Theme theme : Theme.ALL) {
      for (int status : new int[] {Tokens.GOOD, Tokens.WARN, Tokens.BAD}) {
        double ratio = contrast(status, over(theme.panel(), 0xFF2B3036));
        assertTrue(ratio >= 4.5, theme.id() + " status " + Integer.toHexString(status) + " " + ratio);
      }
    }
  }

  @Test
  void textAndSubPassOverTheConsolePanelOnWhiteAndBlack() {
    for (Theme theme : Theme.ALL) {
      for (int backdrop : new int[] {0xFFFFFFFF, 0xFF000000}) {
        int panel = over(Tokens.alpha(theme.panel(), Tokens.PANEL_CONSOLE), backdrop);
        double text = contrast(theme.text(), panel);
        double sub = contrast(theme.sub(), panel);
        assertTrue(text >= 4.5, theme.id() + " text " + text + " over " + Integer.toHexString(backdrop));
        assertTrue(sub >= 4.5, theme.id() + " sub " + sub + " over " + Integer.toHexString(backdrop));
      }
    }
  }

  @Test
  void inkPassesOnTheLineColour() {
    for (Theme theme : Theme.ALL) {
      double ratio = contrast(Tokens.INK, theme.line());
      assertTrue(ratio >= 4.5, theme.id() + " ink " + ratio);
    }
  }

  @Test
  void inkPassesOnTheBadBlock() {
    assertTrue(contrast(Tokens.INK, Tokens.BAD) >= 4.5);
  }

  @Test
  void statusColoursPassOverTheConsolePanel() {
    for (Theme theme : Theme.ALL) {
      for (int backdrop : new int[] {0xFFFFFFFF, 0xFF000000}) {
        int panel = over(Tokens.alpha(theme.panel(), Tokens.PANEL_CONSOLE), backdrop);
        for (int status : new int[] {Tokens.GOOD, Tokens.WARN, Tokens.BAD}) {
          double ratio = contrast(status, panel);
          assertTrue(ratio >= 4.5, theme.id() + " status " + Integer.toHexString(status) + " text " + ratio);
          assertTrue(ratio >= 3.0, theme.id() + " status " + Integer.toHexString(status) + " glyph " + ratio);
        }
      }
    }
  }

  @Test
  void themesMatchTheirBases() {
    assertEquals(0xFFF2F2F2, Theme.MONO.line());
    assertEquals(0x3DF2F2F2, Theme.MONO.dim());
    assertEquals(0x1AF2F2F2, Theme.MONO.faint());
    assertEquals(0xDB080808, Theme.MONO.panel());
    assertEquals(0xD6030C14, Theme.CYAN.panel());
    assertEquals(0x9E0C141E, Theme.ICE.panel());
    assertEquals(0xFF8A3D, Theme.AMBER.lineRgb());
    assertEquals(Theme.CYAN, Theme.MONO.next());
    assertEquals(Theme.MONO, Theme.ICE.next());
    assertEquals(Theme.AMBER, Theme.byId("amber"));
  }

  @Test
  void seriesStepTheLineAlphaAndFoldPastSix() {
    assertEquals(0xFFF2F2F2, Tokens.series(Theme.MONO, 0));
    assertEquals(0x24F2F2F2, Tokens.series(Theme.MONO, 5));
    assertEquals(Theme.MONO.faint(), Tokens.series(Theme.MONO, 6));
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
