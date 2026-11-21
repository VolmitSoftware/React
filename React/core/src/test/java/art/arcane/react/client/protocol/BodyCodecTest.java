package art.arcane.react.client.protocol;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BodyCodecTest {
  @Test
  void deflateRoundTrips() throws ClientProtocolException {
    byte[] body = "{\"owners\":[]}".repeat(200).getBytes(StandardCharsets.UTF_8);
    byte[] packed = BodyCodec.deflate(body);
    assertTrue(packed.length < body.length);
    assertArrayEquals(body, BodyCodec.inflate(packed, body.length));
    assertArrayEquals(body, BodyCodec.decode(BodyEncoding.DEFLATE, packed, body.length));
    assertSame(body, BodyCodec.decode(BodyEncoding.RAW, body, 0));
  }

  @Test
  void inflateRefusesBombsAndCorruption() {
    byte[] zeros = new byte[1 << 20];
    byte[] bomb = BodyCodec.deflate(zeros);
    assertThrows(ClientProtocolException.class, () -> BodyCodec.inflate(bomb, 4096));
    assertThrows(ClientProtocolException.class, () -> BodyCodec.inflate(Arrays.copyOf(bomb, bomb.length / 2), zeros.length));
    assertThrows(ClientProtocolException.class, () -> BodyCodec.inflate(new byte[] {1, 2, 3, 4}, 100));
  }

  @Test
  void thresholdIsFiveHundredTwelveBytes() {
    assertFalse(BodyCodec.worthDeflating(512));
    assertTrue(BodyCodec.worthDeflating(513));
  }
}
