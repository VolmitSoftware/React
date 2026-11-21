package art.arcane.react.client.protocol;

import java.io.ByteArrayOutputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Deflate for {@code Response} bodies and {@code MapFrame} indices. */
public final class BodyCodec {
  private BodyCodec() {
  }

  public static boolean worthDeflating(int length) {
    return length > FrameLimits.DEFLATE_THRESHOLD_BYTES;
  }

  public static byte[] deflate(byte[] data) {
    Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
    try {
      deflater.setInput(data);
      deflater.finish();
      ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, data.length / 4));
      byte[] chunk = new byte[8192];
      while (!deflater.finished()) {
        int written = deflater.deflate(chunk);
        out.write(chunk, 0, written);
      }
      return out.toByteArray();
    } finally {
      deflater.end();
    }
  }

  /** Inflates {@code data}, refusing output larger than {@code maxBytes} and truncated or corrupt input. */
  public static byte[] inflate(byte[] data, int maxBytes) throws ClientProtocolException {
    Inflater inflater = new Inflater();
    try {
      inflater.setInput(data);
      ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxBytes, Math.max(64, data.length * 4)));
      byte[] chunk = new byte[8192];
      while (!inflater.finished()) {
        int read = inflater.inflate(chunk);
        if (read == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
          throw new ClientProtocolException("truncated deflate body");
        }
        if (out.size() + read > maxBytes) {
          throw new ClientProtocolException("inflated body exceeds " + maxBytes + " bytes");
        }
        out.write(chunk, 0, read);
      }
      if (inflater.getRemaining() > 0) {
        throw new ClientProtocolException(inflater.getRemaining() + " bytes after the deflate body");
      }
      return out.toByteArray();
    } catch (DataFormatException exception) {
      throw new ClientProtocolException("corrupt deflate body", exception);
    } finally {
      inflater.end();
    }
  }

  /** The plain body of a frame with {@code encoding}. */
  public static byte[] decode(BodyEncoding encoding, byte[] body, int maxBytes) throws ClientProtocolException {
    return encoding == BodyEncoding.DEFLATE ? inflate(body, maxBytes) : body;
  }
}
