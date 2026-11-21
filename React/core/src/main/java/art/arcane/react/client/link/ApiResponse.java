package art.arcane.react.client.link;

import java.util.Objects;

/** A status and JSON body, as the web API produced them. */
public record ApiResponse(int status, byte[] body) {
  public ApiResponse {
    Objects.requireNonNull(body, "body");
  }
}
