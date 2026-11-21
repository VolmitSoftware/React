package art.arcane.react.client.protocol;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FrameFragmentsTest {
  private final FrameFragments fragments = new FrameFragments();

  @Test
  void smallFrameTravelsUnchanged() throws ClientProtocolException {
    byte[] frame = {0x40, 1, 1};
    List<byte[]> payloads = fragments.split(frame, 64);
    assertEquals(1, payloads.size());
    assertSame(frame, payloads.get(0));
    assertSame(frame, new FrameFragments.Assembler(1024).accept(frame));
  }

  @Test
  void largeFrameSplitsAndJoins() throws ClientProtocolException {
    byte[] frame = frame(5000);
    List<byte[]> payloads = fragments.split(frame, 512);
    assertTrue(payloads.size() > 1);
    FrameFragments.Assembler assembler = new FrameFragments.Assembler(1 << 20);
    for (int index = 0; index < payloads.size(); index++) {
      assertTrue(payloads.get(index).length <= 512);
      byte[] result = assembler.accept(payloads.get(index));
      if (index < payloads.size() - 1) {
        assertNull(result);
      } else {
        assertArrayEquals(frame, result);
      }
    }
  }

  @Test
  void wholeFramesAndOtherMessagesMayInterleave() throws ClientProtocolException {
    byte[] first = frame(3000);
    byte[] second = frame(2500);
    List<byte[]> a = fragments.split(first, 1024);
    List<byte[]> b = fragments.split(second, 1024);
    FrameFragments.Assembler assembler = new FrameFragments.Assembler(1 << 20);
    byte[] hud = {0x44};
    assertNull(assembler.accept(a.get(0)));
    assertNull(assembler.accept(b.get(0)));
    assertSame(hud, assembler.accept(hud));
    assertNull(assembler.accept(a.get(1)));
    assertNull(assembler.accept(b.get(1)));
    assertArrayEquals(second, assembler.accept(b.get(2)));
    assertArrayEquals(first, assembler.accept(a.get(2)));
  }

  @Test
  void outOfOrderFragmentIsAViolation() throws ClientProtocolException {
    List<byte[]> payloads = fragments.split(frame(3000), 1024);
    FrameFragments.Assembler assembler = new FrameFragments.Assembler(1 << 20);
    assertThrows(ClientProtocolException.class, () -> assembler.accept(payloads.get(1)));
    assembler.accept(payloads.get(0));
    assertThrows(ClientProtocolException.class, () -> assembler.accept(payloads.get(2)));
  }

  @Test
  void boundsAreEnforced() throws ClientProtocolException {
    assertThrows(ClientProtocolException.class, () -> fragments.split(frame(100_000), 1024));
    assertThrows(ClientProtocolException.class, () -> fragments.split(frame(100), 10));
    List<byte[]> payloads = fragments.split(frame(5000), 1024);
    FrameFragments.Assembler small = new FrameFragments.Assembler(2000);
    small.accept(payloads.get(0));
    assertThrows(ClientProtocolException.class, () -> small.accept(payloads.get(1)));
    FrameFragments.Assembler assembler = new FrameFragments.Assembler(1 << 20);
    assertThrows(ClientProtocolException.class, () -> assembler.accept(new byte[] {0x7F, 1, 0, 33, 1, 1}));
    assertThrows(ClientProtocolException.class, () -> assembler.accept(new byte[] {0x7F, 1, 0, 1, 1, 1}));
    assertThrows(ClientProtocolException.class, () -> assembler.accept(new byte[] {0x7F, 1, 0, 2, 5, 1}));
    assertThrows(ClientProtocolException.class, () -> assembler.accept(new byte[0]));
    for (int message = 0; message < FrameLimits.MAX_PENDING_MESSAGES; message++) {
      assertNull(assembler.accept(new byte[] {0x7F, (byte) message, 0, 2, 1, 1}));
    }
    assertThrows(ClientProtocolException.class, () -> assembler.accept(new byte[] {0x7F, 100, 0, 2, 1, 1}));
  }

  @Test
  void nestedFragmentIsRejected() throws ClientProtocolException {
    byte[] inner = frame(3000);
    inner[0] = 0x7F;
    List<byte[]> payloads = fragments.split(inner, 1024);
    FrameFragments.Assembler assembler = new FrameFragments.Assembler(1 << 20);
    assembler.accept(payloads.get(0));
    assembler.accept(payloads.get(1));
    assertThrows(ClientProtocolException.class, () -> assembler.accept(payloads.get(2)));
  }

  @Test
  void limitsFitTheirTransports() {
    assertTrue(FrameFragments.fits(FrameLimits.MAX_C2S_FRAME_BYTES, FrameLimits.MAX_C2S_PAYLOAD_BYTES));
    assertTrue(FrameFragments.fits(FrameLimits.MAX_S2C_FRAME_BYTES, FrameLimits.MAX_S2C_PAYLOAD_BYTES));
  }

  private static byte[] frame(int size) {
    byte[] frame = new byte[size];
    new Random(size).nextBytes(frame);
    frame[0] = 0x45;
    return frame;
  }
}
