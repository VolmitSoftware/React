package art.arcane.react.client.ui.kit;

import art.arcane.react.client.testing.RecordingDraw;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The foot strip keeps every value whole: labels shorten, cells drop per row, trailing facts leave. */
class FootStripTest {
  private static final List<String> VALUES = List.of("10.4 ms/s", "73.8%", "11.5 ms/s", "180");

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  @Test
  void valuesStayWholeAtNarrowStageWidths() {
    for (Style style : Style.values()) {
      Tokens.look(new ClientLook(Theme.MONO, style));
      for (int width : new int[] {180, 250, 300, 380}) {
        for (double widen : new double[] {1.0, 1.3}) {
          List<String> texts = render(width, 2, widen);
          for (String value : VALUES.subList(0, Math.min(VALUES.size(), shown(width, widen)))) {
            assertTrue(texts.contains(value), style.id() + " " + width + "@" + widen + " lost " + value + " " + texts);
          }
          for (String text : texts) {
            assertFalse(TextFit.numeric(text) && text.contains(TextFit.ELLIPSIS), style.id() + " cut " + text);
          }
        }
      }
    }
  }

  @Test
  void compactLabelReplacesTheLongOneBeforeAnyEllipsis() {
    Tokens.look(new ClientLook(Theme.MONO, Style.WIRE));
    FootStrip strip = new FootStrip();
    strip.add("Scheduler backlog", "Backlog", "340");
    List<String> texts = draw(strip, 70, 1, 1.0);
    assertTrue(texts.contains("Backlog"), texts.toString());
    assertTrue(texts.contains("340"), texts.toString());
    assertFalse(texts.contains("Scheduler backlog"), texts.toString());
  }

  @Test
  void wideStripKeepsFourCellsAndFullLabels() {
    Tokens.look(new ClientLook(Theme.MONO, Style.WIRE));
    FootStrip strip = new FootStrip();
    fill(strip);
    List<String> texts = draw(strip, 560, 1, 1.0);
    assertEquals(4, strip.cells());
    assertTrue(texts.containsAll(List.of("Cost", "Share", "Recent", "Calls")), texts.toString());
  }

  private static int shown(int width, double widen) {
    FootStrip strip = new FootStrip();
    fill(strip);
    draw(strip, width, 2, widen);
    return Math.min(VALUES.size(), strip.cells() * 2);
  }

  private static List<String> render(int width, int rows, double widen) {
    FootStrip strip = new FootStrip();
    fill(strip);
    return draw(strip, width, rows, widen);
  }

  private static void fill(FootStrip strip) {
    strip.add("Cost", VALUES.get(0));
    strip.add("Share", VALUES.get(1));
    strip.add("Recent", VALUES.get(2));
    strip.add("Calls", VALUES.get(3));
  }

  private static List<String> draw(FootStrip strip, int width, int rows, double widen) {
    SoftwareDraw software = new SoftwareDraw(width + 20, 60, 3.0);
    try {
      RecordingDraw draw = new RecordingDraw(software, widen);
      strip.factRows(rows);
      strip.bounds(10, 10, width, FootStrip.HEIGHT);
      strip.render(draw, new RenderContext().set(-1, -1, 0L));
      return List.copyOf(draw.texts());
    } finally {
      software.dispose();
    }
  }
}
