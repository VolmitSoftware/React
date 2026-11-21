package art.arcane.react.client.server;

import art.arcane.react.client.link.ApiResponse;
import art.arcane.react.client.link.ApiTunnel;
import art.arcane.react.client.protocol.FrameLimits;
import org.eclipse.jetty.http.HttpTester;
import org.eclipse.jetty.server.LocalConnector;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Runs client requests through the web server's in-memory {@link LocalConnector}: the same routes, scopes, audit and
 * errors a browser gets, with no socket. Each request authenticates with a {@link ClientTokens} secret holding exactly
 * the scopes the caller passes.
 */
public final class LocalApiTunnel implements ApiTunnel {
  private static final long POLL_NANOS = TimeUnit.MILLISECONDS.toNanos(50L);

  private final Supplier<LocalConnector> connector;
  private final ClientTokens tokens;
  private final long timeoutMillis;

  public LocalApiTunnel(Supplier<LocalConnector> connector, ClientTokens tokens) {
    this(connector, tokens, FrameLimits.REQUEST_TIMEOUT_MILLIS);
  }

  LocalApiTunnel(Supplier<LocalConnector> connector, ClientTokens tokens, long timeoutMillis) {
    this.connector = Objects.requireNonNull(connector, "connector");
    this.tokens = Objects.requireNonNull(tokens, "tokens");
    this.timeoutMillis = timeoutMillis;
  }

  @Override
  public ApiResponse request(Set<String> scopes, String actor, String method, String pathAndQuery, byte[] body) {
    String refusal = ClientRequestPolicy.refusal(pathAndQuery);
    if (refusal != null) {
      return error(refusal.equals("invalid_path") ? 400 : 403, refusal, "Not available to the client");
    }
    String verb = method == null ? "" : method.toUpperCase(Locale.ROOT);
    if (!verb.equals("GET") && !verb.equals("POST") && !verb.equals("PUT") && !verb.equals("DELETE")) {
      return error(405, "method_not_allowed", "Unsupported method");
    }
    LocalConnector local = connector.get();
    if (local == null || !local.isRunning()) {
      return error(503, "unavailable", "React Web is not running");
    }
    byte[] payload = body == null ? new byte[0] : body;
    ByteBuffer response;
    LocalConnector.LocalEndPoint endpoint = null;
    try {
      endpoint = local.connect();
      endpoint.addInputAndExecute(ByteBuffer.wrap(raw(verb, pathAndQuery, tokens.secret(actor, scopes), payload)));
      ByteArrayOutputStream output = new ByteArrayOutputStream(1024);
      long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
      while (true) {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0L) {
          return error(504, "timeout", "The request took too long");
        }
        ByteBuffer chunk = endpoint.waitForOutput(Math.min(remaining, POLL_NANOS), TimeUnit.NANOSECONDS);
        append(output, chunk);
        if (!endpoint.isOpen()) {
          append(output, endpoint.takeOutput());
          break;
        }
      }
      response = ByteBuffer.wrap(output.toByteArray());
    } catch (Exception failure) {
      return error(502, "tunnel_failed", "The request did not complete");
    } finally {
      if (endpoint != null && endpoint.isOpen()) {
        endpoint.close();
      }
    }
    if (response == null || !response.hasRemaining()) {
      return error(502, "tunnel_failed", "The request did not complete");
    }
    HttpTester.Response parsed = HttpTester.parseResponse(response);
    if (parsed == null || parsed.getStatus() <= 0) {
      return error(502, "tunnel_failed", "The request did not complete");
    }
    byte[] content = parsed.getContentBytes();
    return new ApiResponse(parsed.getStatus(), content == null ? new byte[0] : content);
  }

  private static void append(ByteArrayOutputStream output, ByteBuffer chunk) {
    if (chunk == null || !chunk.hasRemaining()) {
      return;
    }
    byte[] bytes = new byte[chunk.remaining()];
    chunk.get(bytes);
    output.write(bytes, 0, bytes.length);
  }

  static byte[] raw(String method, String pathAndQuery, String secret, byte[] body) {
    ByteArrayOutputStream out = new ByteArrayOutputStream(160 + pathAndQuery.length() + body.length);
    String head = method + ' ' + pathAndQuery + " HTTP/1.1\r\n"
        + "Host: localhost\r\n"
        + ClientTokens.HEADER + ": " + secret + "\r\n"
        + "Accept: application/json\r\n"
        + (body.length > 0 || !method.equals("GET") ? "Content-Type: application/json\r\nContent-Length: " + body.length + "\r\n" : "")
        + "Connection: close\r\n\r\n";
    byte[] headBytes = head.getBytes(StandardCharsets.ISO_8859_1);
    out.write(headBytes, 0, headBytes.length);
    out.write(body, 0, body.length);
    return out.toByteArray();
  }

  static ApiResponse error(int status, String code, String message) {
    String json = "{\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}}";
    return new ApiResponse(status, json.getBytes(StandardCharsets.UTF_8));
  }
}
