package art.arcane.react.client.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Big-endian writer for frames. Every violated bound throws {@link IllegalArgumentException}. One writer may be reused
 * with {@link #reset()} so a steady encoder allocates only when the buffer grows.
 */
public final class FrameWriter {
  private byte[] buffer;
  private int size;

  public FrameWriter(int capacity) {
    buffer = new byte[Math.max(16, capacity)];
  }

  public void reset() {
    size = 0;
  }

  public void u8(int value) {
    if (value < 0 || value > 0xFF) {
      throw new IllegalArgumentException("byte out of range: " + value);
    }
    ensure(1);
    buffer[size++] = (byte) value;
  }

  public void bool(boolean value) {
    u8(value ? 1 : 0);
  }

  public void varInt(int value) {
    if (value < 0) {
      throw new IllegalArgumentException("negative value: " + value);
    }
    int remaining = value;
    while ((remaining & ~0x7F) != 0) {
      u8((remaining & 0x7F) | 0x80);
      remaining >>>= 7;
    }
    u8(remaining);
  }

  public void i32(int value) {
    ensure(4);
    buffer[size++] = (byte) (value >>> 24);
    buffer[size++] = (byte) (value >>> 16);
    buffer[size++] = (byte) (value >>> 8);
    buffer[size++] = (byte) value;
  }

  public void i64(long value) {
    i32((int) (value >>> 32));
    i32((int) value);
  }

  public void f32(float value) {
    if (!Float.isFinite(value)) {
      throw new IllegalArgumentException("non-finite number: " + value);
    }
    i32(Float.floatToIntBits(value));
  }

  public void string(String value, int maxBytes) {
    byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
    if (encoded.length > maxBytes) {
      throw new IllegalArgumentException("string of " + encoded.length + " bytes exceeds " + maxBytes);
    }
    varInt(encoded.length);
    raw(encoded, 0, encoded.length);
  }

  public void bytes(byte[] value, int maxBytes) {
    bytes(value, 0, value.length, maxBytes);
  }

  public void bytes(byte[] value, int offset, int length, int maxBytes) {
    if (length > maxBytes) {
      throw new IllegalArgumentException("payload of " + length + " bytes exceeds " + maxBytes);
    }
    varInt(length);
    raw(value, offset, length);
  }

  public int size() {
    return size;
  }

  public byte[] toByteArray() {
    return Arrays.copyOf(buffer, size);
  }

  public static int varIntSize(int value) {
    int bytes = 1;
    int remaining = value >>> 7;
    while (remaining != 0) {
      bytes++;
      remaining >>>= 7;
    }
    return bytes;
  }

  private void raw(byte[] value, int offset, int length) {
    ensure(length);
    System.arraycopy(value, offset, buffer, size, length);
    size += length;
  }

  private void ensure(int extra) {
    if (size + extra > buffer.length) {
      buffer = Arrays.copyOf(buffer, Math.max(buffer.length * 2, size + extra));
    }
  }
}
