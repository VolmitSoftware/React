package art.arcane.react.api.web.resource;

import art.arcane.react.api.web.WebError;
import art.arcane.react.api.web.network.NetworkProtocol;
import art.arcane.react.api.web.pairing.WebToken;
import art.arcane.react.api.web.pairing.WebTokens;
import io.javalin.http.Context;

import java.io.IOException;

/**
 * {@code DELETE /api/v1/token}: a browser ends its own pairing. It needs no {@code X-React-Counter}, since a repeat changes
 * nothing and gets the same empty answer.
 */
public final class TokenResource {
    /** Revokes the token and closes its sockets. */
    @FunctionalInterface
    public interface Ending {
        void end(WebToken token) throws IOException;
    }

    private final WebTokens tokens;
    private final Ending ending;

    public TokenResource(WebTokens tokens, Ending ending) {
        this.tokens = tokens;
        this.ending = ending;
    }

    public void end(Context ctx) throws IOException {
        String authorization = ctx.header("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw WebError.unauthorized();
        }
        WebToken token;
        try {
            token = tokens.authenticate(authorization.substring(7));
        } catch (WebError refused) {
            if (!"token_revoked".equals(refused.code())) {
                throw refused;
            }
            ctx.status(204);
            return;
        }
        if (NetworkProtocol.TOKEN_ISSUER.equals(token.issuer())) {
            throw new WebError(403, "forbidden", "The proxy holds this token, not a browser");
        }
        ending.end(token);
        ctx.status(204);
    }
}
