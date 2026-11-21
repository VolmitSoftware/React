package art.arcane.react.client.maps;

import art.arcane.react.api.rendering.MapColors;
import art.arcane.react.client.protocol.BodyCodec;
import art.arcane.react.client.protocol.BodyEncoding;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameCodec;
import art.arcane.react.client.protocol.ServerFrame;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

class MapPaletteTest {
  @Test
  void opaqueIndicesUseTheVanillaTable() {
    for (int index = MapColors.FIRST_OPAQUE_INDEX; index < MapColors.PALETTE_SIZE; index++) {
      int argb = MapPalette.argb((byte) index);
      Assertions.assertEquals(MapColors.paletteArgb((byte) index), argb);
      Assertions.assertEquals(0xFF, argb >>> 24, "index " + index + " is opaque");
    }
    Assertions.assertEquals(0xFF7FB238, MapPalette.argb((byte) 6), "grass, brightness 2");
    Assertions.assertEquals(0xFFFFFFFF, MapPalette.argb((byte) 34), "snow, brightness 2");
  }

  @Test
  void transparentAndUnusedIndicesAreClear() {
    for (int index = 0; index < MapColors.FIRST_OPAQUE_INDEX; index++) {
      Assertions.assertEquals(0, MapPalette.argb((byte) index));
    }
    for (int index = MapColors.PALETTE_SIZE; index < 256; index++) {
      Assertions.assertEquals(0, MapPalette.argb((byte) index), "index " + index);
    }
  }

  @Test
  void rawAndDeflatedRectsPaintTheSamePixels() throws ClientProtocolException {
    byte[] indices = new byte[40 * 30];
    for (int i = 0; i < indices.length; i++) {
      indices[i] = (byte) (MapColors.FIRST_OPAQUE_INDEX + (i / 40) % 60);
    }
    int[] raw = paint(new ServerFrame.MapFrame(1, 100, 50, 40, 30, BodyEncoding.RAW, indices));
    int[] deflated = paint(new ServerFrame.MapFrame(1, 100, 50, 40, 30, BodyEncoding.DEFLATE, BodyCodec.deflate(indices)));

    Assertions.assertArrayEquals(raw, deflated);
    Assertions.assertEquals(0, raw[49 * 256 + 100], "outside the rect stays untouched");
    Assertions.assertEquals(MapPalette.argb(indices[0]), raw[50 * 256 + 100]);
    Assertions.assertEquals(MapPalette.argb(indices[29 * 40 + 39]), raw[79 * 256 + 139]);
    Assertions.assertEquals(0, raw[50 * 256 + 140]);
  }

  @Test
  void rectsOutsideTheViewOrShortBodiesAreRefused() {
    int[] pixels = new int[128 * 128];
    Assertions.assertThrows(ClientProtocolException.class, () -> MapPalette.apply(
        new ServerFrame.MapFrame(1, 100, 0, 40, 1, BodyEncoding.RAW, new byte[40]), pixels, 128, 128));
    Assertions.assertThrows(ClientProtocolException.class, () -> MapPalette.apply(
        new ServerFrame.MapFrame(1, 0, 0, 16, 16, BodyEncoding.DEFLATE, BodyCodec.deflate(new byte[10])), pixels, 128, 128));
    Assertions.assertThrows(ClientProtocolException.class, () -> MapPalette.apply(
        new ServerFrame.MapFrame(1, 0, 0, 16, 16, BodyEncoding.DEFLATE, new byte[] {1, 2, 3}), pixels, 128, 128));
  }

  @Test
  void dirtyRectFramesSurviveTheWireCodec() throws ClientProtocolException {
    byte[] indices = new byte[1024 * 3];
    Arrays.fill(indices, (byte) 34);
    ServerFrame.MapFrame frame = new ServerFrame.MapFrame(7, 0, 1021, 1024, 3, BodyEncoding.DEFLATE,
        BodyCodec.deflate(indices));
    ServerFrame.MapFrame decoded = (ServerFrame.MapFrame) FrameCodec.decodeServer(FrameCodec.encode(frame));

    Assertions.assertEquals(frame.handle(), decoded.handle());
    Assertions.assertEquals(1021, decoded.y());
    Assertions.assertArrayEquals(frame.paletteIndices(), decoded.paletteIndices());
    int[] pixels = new int[1024 * 1024];
    MapPalette.apply(decoded, pixels, 1024, 1024);
    Assertions.assertEquals(0xFFFFFFFF, pixels[1023 * 1024 + 1023]);
    Assertions.assertThrows(ClientProtocolException.class, () -> FrameCodec.encode(
        new ServerFrame.MapFrame(7, 0, 1022, 1024, 3, BodyEncoding.RAW, indices)));
  }

  private static int[] paint(ServerFrame.MapFrame frame) throws ClientProtocolException {
    int[] pixels = new int[256 * 128];
    MapPalette.apply(frame, pixels, 256, 128);
    return pixels;
  }
}
