package art.arcane.react.client.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RasterTest {
  private static int alpha(ArraySurface surface, int x, int y) {
    return surface.pixels()[y * surface.pixelWidth() + x] >>> 24;
  }

  @Test
  void lineCoversItsCentreAndFadesAtTheEdge() {
    ArraySurface surface = new ArraySurface(20, 20);
    Raster.line(surface, 2, 10, 18, 10, 2.0F, 0xFFFFFFFF);
    assertEquals(255, alpha(surface, 10, 9));
    assertEquals(255, alpha(surface, 10, 10));
    assertEquals(0, alpha(surface, 10, 13));
    assertEquals(0, alpha(surface, 10, 6));
    ArraySurface half = new ArraySurface(20, 20);
    Raster.line(half, 2, 10.5F, 18, 10.5F, 1.0F, 0xFFFFFFFF);
    assertEquals(255, alpha(half, 10, 10));
    assertEquals(0, alpha(half, 10, 9));
  }

  @Test
  void diagonalLineIsAntiAliased() {
    ArraySurface surface = new ArraySurface(20, 20);
    Raster.line(surface, 0, 0, 20, 7, 1.5F, 0xFFFFFFFF);
    boolean partial = false;
    for (int pixel : surface.pixels()) {
      int a = pixel >>> 24;
      partial |= a > 0 && a < 255;
    }
    assertTrue(partial);
  }

  @Test
  void drawingOutsideTheSurfaceIsSafe() {
    ArraySurface surface = new ArraySurface(8, 8);
    Raster.line(surface, -50, -50, 100, 100, 3.0F, 0xFFFFFFFF);
    Raster.arc(surface, -20, 4, 30, 0, 6.3F, 4, 0xFFFFFFFF);
    Raster.wedge(surface, 50, 50, 0, 10, 0, 3, 0xFFFFFFFF);
    Raster.area(surface, new float[] {-10, -5, 40, 20}, 2, 30, 0xFFFFFFFF, 0);
    Raster.convex(surface, new float[] {-5, -5, 20, -5, 20, 20}, 3, 0xFFFFFFFF);
    Raster.rect(surface, -3, -3, 100, 2, 0xFFFFFFFF);
    Raster.fill(surface, 6, 6, 10, 10, 0xFFFFFFFF);
    Raster.dashH(surface, -5, 50, 7, 2, 2, 0xFFFFFFFF);
    assertEquals(255, alpha(surface, 4, 4));
  }

  @Test
  void polylineJointsDoNotDarkenTranslucentStrokes() {
    ArraySurface surface = new ArraySurface(40, 40);
    float[] xy = {5, 20, 20, 20, 35, 20};
    Raster.polyline(surface, xy, 3, 2.0F, 0x80FFFFFF);
    assertEquals(alpha(surface, 10, 20), alpha(surface, 20, 20));
    assertEquals(128, alpha(surface, 20, 20));
  }

  @Test
  void arcFollowsClockwiseAnglesFromTwelve() {
    ArraySurface surface = new ArraySurface(41, 41);
    Raster.arc(surface, 20.5F, 20.5F, 15, 0.0F, (float) Math.PI, 3.0F, 0xFFFFFFFF);
    assertEquals(255, alpha(surface, 35, 20));
    assertEquals(0, alpha(surface, 5, 20));
    assertEquals(255, alpha(surface, 31, 31));
  }

  @Test
  void wedgeFillsBetweenItsRadii() {
    ArraySurface surface = new ArraySurface(41, 41);
    Raster.wedge(surface, 20.5F, 20.5F, 6, 15, 0.0F, (float) (Math.PI * 2), 0xFFFFFFFF);
    assertEquals(0, alpha(surface, 20, 20));
    assertEquals(255, alpha(surface, 30, 20));
    assertEquals(0, alpha(surface, 38, 20));
  }

  @Test
  void areaFadesFromTopToBase() {
    ArraySurface surface = new ArraySurface(20, 40);
    Raster.area(surface, new float[] {0, 5, 20, 5}, 2, 40, 0xFFFFFFFF, 0x00FFFFFF);
    assertEquals(0, alpha(surface, 10, 2));
    assertTrue(alpha(surface, 10, 6) > alpha(surface, 10, 30));
    assertTrue(alpha(surface, 10, 39) < 16);
  }

  @Test
  void convexFillsEitherWinding() {
    ArraySurface clockwise = new ArraySurface(20, 20);
    Raster.convex(clockwise, new float[] {2, 2, 18, 2, 18, 18, 2, 18}, 4, 0xFFFFFFFF);
    ArraySurface counter = new ArraySurface(20, 20);
    Raster.convex(counter, new float[] {2, 2, 2, 18, 18, 18, 18, 2}, 4, 0xFFFFFFFF);
    assertEquals(255, alpha(clockwise, 10, 10));
    assertEquals(255, alpha(counter, 10, 10));
    assertEquals(0, alpha(clockwise, 0, 0));
  }

  @Test
  void blendIsSourceOver() {
    int[] pixels = {0xFF000000};
    Raster.blend(pixels, 0, 0x80FFFFFF, 1.0F);
    assertEquals(0xFF808080, pixels[0]);
    int[] clear = {0};
    Raster.blend(clear, 0, 0xFFFF0000, 0.5F);
    assertEquals(0x80FF0000, clear[0]);
  }
}
