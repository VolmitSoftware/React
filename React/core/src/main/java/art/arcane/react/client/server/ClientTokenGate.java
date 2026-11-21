package art.arcane.react.client.server;

import art.arcane.react.api.web.WebError;
import io.javalin.http.Context;
import io.javalin.http.Handler;
import org.eclipse.jetty.server.LocalConnector;
import org.eclipse.jetty.server.Request;

import java.util.Objects;

/**
 * Authenticates tunnelled client requests before the bearer check runs: a {@link ClientTokens#HEADER} secret is
 * accepted only on a request that came through the local connector, and sets the request's token so the usual scope
 * checks apply. The header on a socket request is refused.
 */
public final class ClientTokenGate implements Handler {
  private final ClientTokens tokens;

  public ClientTokenGate(ClientTokens tokens) {
    this.tokens = Objects.requireNonNull(tokens, "tokens");
  }

  @Override
  public void handle(Context ctx) {
    String secret = ctx.header(ClientTokens.HEADER);
    if (secret == null) {
      return;
    }
    Request request = Request.getBaseRequest(ctx.req());
    if (request == null || !(request.getHttpChannel().getConnector() instanceof LocalConnector)) {
      throw WebError.unauthorized();
    }
    ctx.attribute("token", tokens.resolve(secret).orElseThrow(WebError::unauthorized));
  }
}
