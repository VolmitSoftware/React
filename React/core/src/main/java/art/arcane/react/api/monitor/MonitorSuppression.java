package art.arcane.react.api.monitor;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Players whose React client draws the monitor itself. Their {@link ActionBarMonitor} keeps running but leaves the
 * action bar and title alone until the client withdraws, quits or stops taking frames.
 */
public final class MonitorSuppression {
  private static final Set<UUID> SUPPRESSED = ConcurrentHashMap.newKeySet();

  private MonitorSuppression() {
  }

  public static boolean suppressed(UUID playerId) {
    return playerId != null && !SUPPRESSED.isEmpty() && SUPPRESSED.contains(playerId);
  }

  public static void suppress(UUID playerId, boolean suppressed) {
    if (playerId == null) {
      return;
    }
    if (suppressed) {
      SUPPRESSED.add(playerId);
    } else {
      SUPPRESSED.remove(playerId);
    }
  }

  public static void clear() {
    SUPPRESSED.clear();
  }
}
