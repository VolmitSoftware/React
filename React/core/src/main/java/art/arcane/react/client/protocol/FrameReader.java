package art.arcane.react.client.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Reader matching {@link FrameWriter}. Every malformed or out-of-bounds read throws {@link IllegalArgumentException}. */
public final class FrameReader {
  private final byte[] data;
  private int position;

  public FrameReader(byte[] data) {
    this.data = data;
  }

  public int u8() {
    require(1);
    return data[position++] & 0xFF;
  }

  public boolean bool() {
    int value = u8();
    if (value > 1) {
      throw new IllegalArgumentException("invalid boolean " + value);
    }
    return value == 1;
  }

  public int varInt() {
    int value = 0;
    for (int shift = 0; shift < 35; shift += 7) {
      int next = u8();
      if (shift == 28 && (next & 0xF8) != 0) {
        throw new IllegalArgumentException("varint out of range");
      }
      value |= (next & 0x7F) << shift;
      if ((next & 0x80) == 0) {
        if (shift > 0 && next == 0) {
          throw new IllegalArgumentException("overlong varint");
        }
        return value;
      }
    }
    throw new IllegalArgumentException("varint too long");
  }

  public int i32() {
    require(4);
    int value = ((data[position] & 0xFF) << 24) | ((data[position + 1] & 0xFF) << 16)
        | ((data[position + 2] & 0xFF) << 8) | (data[position + 3] & 0xFF);
    position += 4;
    return value;
  }

  public long i64() {
    long high = i32() & 0xFFFFFFFFL;
    long low = i32() & 0xFFFFFFFFL;
    return (high << 32) | low;
  }

  public float f32() {
    float value = Float.intBitsToFloat(i32());
    if (!Float.isFinite(value)) {
      throw new IllegalArgumentException("non-finite number");
    }
    return value;
  }

  public String string(int maxBytes) {
    int length = length(maxBytes);
    try {
      String value = StandardCharsets.UTF_8.newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(data, position, length))
          .toString();
      position += length;
      return value;
    } catch (CharacterCodingException exception) {
      throw new IllegalArgumentException("invalid UTF-8 string", exception);
    }
  }

  public byte[] bytes(int maxBytes) {
    int length = length(maxBytes);
    byte[] value = Arrays.copyOfRange(data, position, position + length);
    position += length;
    return value;
  }

  /** A count that cannot exceed {@code maxCount} nor the bytes left, each element taking at least one byte. */
  public int count(int maxCount) {
    int count = varInt();
    if (count > maxCount || count > remaining()) {
      throw new IllegalArgumentException("count " + count + " exceeds its bound");
    }
    return count;
  }

  public int remaining() {
    return data.length - position;
  }

  public void expectEnd() {
    if (position != data.length) {
      throw new IllegalArgumentException((data.length - position) + " trailing bytes");
    }
  }

  private int length(int maxBytes) {
    int length = varInt();
    if (length > maxBytes) {
      throw new IllegalArgumentException("length " + length + " exceeds " + maxBytes);
    }
    require(length);
    return length;
  }

  private void require(int count) {
    if (count > remaining()) {
      throw new IllegalArgumentException("frame ends early");
    }
  }
}
