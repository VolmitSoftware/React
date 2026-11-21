package art.arcane.react.client.link;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Runs one web API request for a client session, in process, with exactly {@code scopes}. Blocking. */
public interface ApiTunnel {
  ApiTunnel NONE = (Set<String> scopes, String actor, String method, String pathAndQuery, byte[] body) ->
      new ApiResponse(503, "{\"error\":\"unavailable\"}".getBytes(StandardCharsets.UTF_8));

  ApiResponse request(Set<String> scopes, String actor, String method, String pathAndQuery, byte[] body);
}
