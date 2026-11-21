package art.arcane.react.client.maps;

import art.arcane.react.api.rendering.MapColors;
import art.arcane.react.client.protocol.BodyCodec;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.ServerFrame;

/** Vanilla map palette indices to ARGB, from the colour table the server renderers draw with. */
public final class MapPalette {
  private static final int[] ARGB = new int[256];

  static {
    for (int index = MapColors.FIRST_OPAQUE_INDEX; index < MapColors.PALETTE_SIZE; index++) {
      ARGB[index] = MapColors.paletteArgb((byte) index);
    }
  }

  private MapPalette() {
  }

  /** The colour of a palette index; transparent ids and indices past the table are 0. */
  public static int argb(byte index) {
    return ARGB[index & 0xFF];
  }

  /**
   * Paints {@code frame}'s rectangle into row-major {@code pixels} {@code stride} wide and {@code rows} tall.
   *
   * @throws ClientProtocolException when the rectangle leaves the target or the body does not hold {@code w * h} indices
   */
  public static void apply(ServerFrame.MapFrame frame, int[] pixels, int stride, int rows) throws ClientProtocolException {
    int w = frame.w();
    int h = frame.h();
    if (frame.x() < 0 || frame.y() < 0 || w < 1 || h < 1 || frame.x() + w > stride || frame.y() + h > rows) {
      throw new ClientProtocolException("map rectangle " + frame.x() + "," + frame.y() + " " + w + "x" + h
          + " outside " + stride + "x" + rows);
    }
    byte[] indices = BodyCodec.decode(frame.encoding(), frame.paletteIndices(), w * h);
    if (indices.length != w * h) {
      throw new ClientProtocolException("map rectangle needs " + (w * h) + " indices, got " + indices.length);
    }
    for (int row = 0; row < h; row++) {
      int source = row * w;
      int target = (frame.y() + row) * stride + frame.x();
      for (int column = 0; column < w; column++) {
        pixels[target + column] = ARGB[indices[source + column] & 0xFF];
      }
    }
  }
}
