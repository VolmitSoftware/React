package art.arcane.react.client.protocol;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Splits a frame larger than one payload into fragments and joins them again. A fragment is
 * {@code [0x7F] varint messageId, u8 index, u8 count, bytes slice}; a frame that fits travels unchanged. Fragments of
 * one message arrive in index order, but whole frames and other messages may arrive between them.
 */
public final class FrameFragments {
  private static final int HEADER_BYTES = 1 + 5 + 1 + 1 + 5;
  private static final int MESSAGE_ID_MASK = 0x0FFFFFFF;

  private final AtomicInteger nextMessageId = new AtomicInteger();

  /** The payloads to send for {@code frame}: the frame itself when it fits in {@code maxPayloadBytes}. */
  public List<byte[]> split(byte[] frame, int maxPayloadBytes) throws ClientProtocolException {
    Objects.requireNonNull(frame, "frame");
    if (frame.length <= maxPayloadBytes) {
      return List.of(frame);
    }
    int slice = maxPayloadBytes - HEADER_BYTES;
    if (slice <= 0) {
      throw new ClientProtocolException("payload limit " + maxPayloadBytes + " leaves no room for a fragment");
    }
    int count = (frame.length + slice - 1) / slice;
    if (count > FrameLimits.MAX_FRAGMENTS) {
      throw new ClientProtocolException("frame of " + frame.length + " bytes needs " + count + " fragments, over "
          + FrameLimits.MAX_FRAGMENTS);
    }
    int messageId = nextMessageId.getAndIncrement() & MESSAGE_ID_MASK;
    List<byte[]> fragments = new ArrayList<>(count);
    FrameWriter out = new FrameWriter(maxPayloadBytes);
    for (int index = 0; index < count; index++) {
      int from = index * slice;
      int length = Math.min(slice, frame.length - from);
      out.reset();
      out.u8(FrameCodec.FRAGMENT);
      out.varInt(messageId);
      out.u8(index);
      out.u8(count);
      out.bytes(frame, from, length, maxPayloadBytes);
      fragments.add(out.toByteArray());
    }
    return fragments;
  }

  /** True when {@code count} fragments of {@code maxPayloadBytes} can carry a frame of {@code frameBytes}. */
  public static boolean fits(int frameBytes, int maxPayloadBytes) {
    return frameBytes <= maxPayloadBytes
        || (long) FrameLimits.MAX_FRAGMENTS * (maxPayloadBytes - HEADER_BYTES) >= frameBytes;
  }

  /** Joins the fragments of one direction of one connection. Not thread-safe; reset it when the connection ends. */
  public static final class Assembler {
    private final int maxFrameBytes;
    private final Map<Integer, Pending> pending = new HashMap<>();
    private int pendingBytes;

    public Assembler(int maxFrameBytes) {
      this.maxFrameBytes = maxFrameBytes;
    }

    /**
     * Takes one received payload. Returns the complete frame, or null while fragments are still missing. A violation
     * throws and drops every partial message.
     */
    public byte[] accept(byte[] payload) throws ClientProtocolException {
      Objects.requireNonNull(payload, "payload");
      if (payload.length == 0) {
        fail("empty payload");
      }
      if ((payload[0] & 0xFF) != FrameCodec.FRAGMENT) {
        return payload;
      }
      int messageId;
      int index;
      int count;
      byte[] slice;
      try {
        FrameReader in = new FrameReader(payload);
        in.u8();
        messageId = in.varInt();
        index = in.u8();
        count = in.u8();
        slice = in.bytes(payload.length);
        in.expectEnd();
      } catch (IllegalArgumentException exception) {
        fail("malformed fragment: " + exception.getMessage());
        return null;
      }
      if (count < 2 || count > FrameLimits.MAX_FRAGMENTS) {
        fail("fragment count " + count + " outside 2.." + FrameLimits.MAX_FRAGMENTS);
      }
      if (slice.length == 0) {
        fail("empty fragment");
      }
      Pending message = pending.get(messageId);
      if (message == null) {
        if (index != 0) {
          fail("fragment " + index + " of unknown message " + messageId);
        }
        if (pending.size() >= FrameLimits.MAX_PENDING_MESSAGES) {
          fail("more than " + FrameLimits.MAX_PENDING_MESSAGES + " fragmented messages at once");
        }
        message = new Pending(count);
        pending.put(messageId, message);
      }
      if (count != message.count || index != message.next) {
        fail("fragment " + index + " of " + count + " where " + message.next + " of " + message.count + " was due");
      }
      if (pendingBytes + slice.length > maxFrameBytes) {
        fail("fragmented frames exceed " + maxFrameBytes + " bytes");
      }
      message.bytes.write(slice, 0, slice.length);
      pendingBytes += slice.length;
      message.next++;
      if (message.next < message.count) {
        return null;
      }
      pending.remove(messageId);
      pendingBytes -= message.bytes.size();
      byte[] frame = message.bytes.toByteArray();
      if ((frame[0] & 0xFF) == FrameCodec.FRAGMENT) {
        fail("fragment inside a fragmented frame");
      }
      return frame;
    }

    public void reset() {
      pending.clear();
      pendingBytes = 0;
    }

    private void fail(String message) throws ClientProtocolException {
      reset();
      throw new ClientProtocolException(message);
    }

    private static final class Pending {
      private final int count;
      private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      private int next;

      private Pending(int count) {
        this.count = count;
      }
    }
  }
}
