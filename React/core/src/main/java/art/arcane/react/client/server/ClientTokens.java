package art.arcane.react.client.server;

import art.arcane.react.api.web.WebRole;
import art.arcane.react.api.web.pairing.WebToken;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory credentials of tunnelled client requests: one secret per actor and scope set, issuer {@code client},
 * never written to {@code web/tokens.json} and never listed with the pairings. The web server accepts a secret only
 * on a request that arrived through its local connector.
 */
public final class ClientTokens {
  /** The header a tunnelled request carries its secret in. */
  public static final String HEADER = "X-React-Client";
  public static final String ISSUER = "client";
  private static final Duration LIFETIME = Duration.ofDays(1);

  private final SecureRandom random = new SecureRandom();
  private final Map<String, WebToken> bySecret = new ConcurrentHashMap<>();
  private final Map<String, String> secretByKey = new ConcurrentHashMap<>();

  /** The secret for {@code actor} holding exactly {@code scopes}. */
  public String secret(String actor, Set<String> scopes) {
    List<String> ordered = WebRole.ordered(scopes);
    String key = actor + '|' + String.join(",", ordered);
    return secretByKey.computeIfAbsent(key, (String ignored) -> {
      String secret = newSecret();
      Instant now = Instant.now();
      bySecret.put(secret, new WebToken(actor, "", actor, ordered, ISSUER, now, now.plus(LIFETIME), LIFETIME,
          Optional.empty(), Optional.of(ISSUER)));
      return secret;
    });
  }

  /** The token of {@code secret}, or empty. */
  public Optional<WebToken> resolve(String secret) {
    return secret == null || secret.isEmpty() ? Optional.empty() : Optional.ofNullable(bySecret.get(secret));
  }

  /** Forgets every secret of {@code actor}, as when the player leaves. */
  public void forget(String actor) {
    String prefix = actor + '|';
    secretByKey.entrySet().removeIf((Map.Entry<String, String> entry) -> {
      if (!entry.getKey().startsWith(prefix)) {
        return false;
      }
      bySecret.remove(entry.getValue());
      return true;
    });
  }

  public void clear() {
    bySecret.clear();
    secretByKey.clear();
  }

  private String newSecret() {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
