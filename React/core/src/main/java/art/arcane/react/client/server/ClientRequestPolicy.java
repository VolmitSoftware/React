package art.arcane.react.client.server;

import art.arcane.react.client.protocol.FrameLimits;

import java.util.Locale;

/**
 * Which web API paths a client may reach through the tunnel. Pairing, network registration, the console, logs and
 * exports stay browser-only. The path part must be plain: no percent escapes, path parameters, dot segments or
 * characters outside printable ASCII, so what is checked here is what the router matches.
 */
final class ClientRequestPolicy {
  private ClientRequestPolicy() {
  }

  /** Null when {@code pathAndQuery} may be requested, else the refusal code. */
  static String refusal(String pathAndQuery) {
    if (pathAndQuery == null || !pathAndQuery.startsWith(FrameLimits.API_PREFIX)) {
      return "invalid_path";
    }
    for (int index = 0; index < pathAndQuery.length(); index++) {
      char character = pathAndQuery.charAt(index);
      if (character <= 0x20 || character >= 0x7F) {
        return "invalid_path";
      }
    }
    int query = pathAndQuery.indexOf('?');
    String path = query < 0 ? pathAndQuery : pathAndQuery.substring(0, query);
    if (path.indexOf('%') >= 0 || path.indexOf(';') >= 0 || path.indexOf('\\') >= 0 || path.contains("//")
        || path.contains("/./") || path.contains("/../") || path.endsWith("/.") || path.endsWith("/..")) {
      return "invalid_path";
    }
    String normalized = path.toLowerCase(Locale.ROOT);
    while (normalized.length() > FrameLimits.API_PREFIX.length() && normalized.endsWith("/")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    if (normalized.equals("/api/v1/pair")
        || normalized.equals("/api/v1/network/register")
        || normalized.equals("/api/v1/console") || normalized.startsWith("/api/v1/console/")
        || normalized.equals("/api/v1/logs") || normalized.startsWith("/api/v1/logs/")
        || normalized.endsWith("/export")) {
      return "client_refused";
    }
    return null;
  }
}
