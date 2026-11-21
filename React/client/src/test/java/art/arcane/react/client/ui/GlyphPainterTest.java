package art.arcane.react.client.ui;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlyphPainterTest {
  @Test
  void everyGlyphDrawsInsideItsSquareAtEverySize() {
    for (Glyph glyph : Glyph.values()) {
      for (int pixels = 8; pixels <= 96; pixels++) {
        int[] rects = GlyphPainter.rects(glyph, pixels);
        assertTrue(rects.length > 0, glyph + " empty at " + pixels);
        int covered = 0;
        for (int index = 0; index < rects.length; index += 5) {
          assertTrue(rects[index] >= 0 && rects[index + 1] >= 0, glyph + " at " + pixels);
          assertTrue(rects[index] + rects[index + 2] <= pixels && rects[index + 1] + rects[index + 3] <= pixels);
          covered += rects[index + 2] * rects[index + 3];
        }
        assertTrue(covered < pixels * pixels * 0.8, glyph + " floods at " + pixels);
      }
    }
  }

  @Test
  void smallGlyphsAreCrispWithoutSoftPixels() {
    for (Glyph glyph : Glyph.values()) {
      for (int pixels = 8; pixels < GlyphPainter.SOFT_FROM; pixels++) {
        byte[] mask = GlyphPainter.mask(glyph, pixels);
        for (byte level : mask) {
          assertTrue(level == 0 || level == 1, glyph + " soft at " + pixels);
        }
      }
    }
  }

  @Test
  void rectanglesReproduceTheMaskExactly() {
    for (Glyph glyph : Glyph.values()) {
      int pixels = 24;
      byte[] mask = GlyphPainter.mask(glyph, pixels);
      byte[] painted = new byte[mask.length];
      int[] rects = GlyphPainter.rects(glyph, pixels);
      for (int index = 0; index < rects.length; index += 5) {
        for (int row = rects[index + 1]; row < rects[index + 1] + rects[index + 3]; row++) {
          for (int column = rects[index]; column < rects[index] + rects[index + 2]; column++) {
            assertEquals(0, painted[row * pixels + column], glyph + " overlaps");
            painted[row * pixels + column] = (byte) (rects[index + 4] == 0 ? 1 : 2);
          }
        }
      }
      assertTrue(Arrays.equals(mask, painted), glyph.name());
    }
  }

  @Test
  void glyphsAreDistinct() {
    for (int pixels : new int[] {8, 16, 32}) {
      Set<String> seen = new HashSet<>();
      for (Glyph glyph : Glyph.values()) {
        assertTrue(seen.add(Arrays.toString(GlyphPainter.mask(glyph, pixels))), glyph + " repeats at " + pixels);
      }
    }
  }

  @Test
  void straightStrokesLandOnWholePixels() {
    byte[] mask = GlyphPainter.mask(Glyph.MINUS, 16);
    int rows = 0;
    for (int row = 0; row < 16; row++) {
      boolean any = false;
      for (int column = 0; column < 16; column++) {
        any |= mask[row * 16 + column] != 0;
      }
      rows += any ? 1 : 0;
    }
    assertEquals(2, rows);
    assertFalse(GlyphPainter.rects(Glyph.STOP, 12).length > 5);
  }
}
