package art.arcane.react.client.server;

import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.WebMetricsSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One player's {@code Hud} stream: which samplers they subscribed, what they last received, and how often they may
 * receive more. An entry is sent only when its display text or availability changed; every subscribed entry goes out
 * after a subscribe and every {@link FrameLimits#HUD_KEYFRAME_MILLIS}. When the bytes of the last
 * {@link FrameLimits#BUDGET_WINDOW_MILLIS} exceed the budget the period doubles, and it halves back once well under.
 * A poll with nothing new allocates nothing. Not thread-safe.
 */
final class HudStream {
  static final int MAX_PERIOD_MILLIS = 8_000;
  private static final int WINDOW_SLOTS = 128;

  private List<String> requested = List.of();
  private String[] ids = new String[0];
  private int[] indexes = new int[0];
  private String[] lastDisplay = new String[0];
  private boolean[] lastAvailable = new boolean[0];
  private boolean[] delivered = new boolean[0];
  private final ArrayList<ServerFrame.HudEntry> changed = new ArrayList<>();
  private final long[] windowTimes = new long[WINDOW_SLOTS];
  private final int[] windowBytes = new int[WINDOW_SLOTS];
  private int windowCursor;
  private int requestedPeriod = FrameLimits.DEFAULT_HUD_PERIOD_MILLIS;
  private int period = FrameLimits.DEFAULT_HUD_PERIOD_MILLIS;
  private long lastSequence = Long.MIN_VALUE;
  private long lastPushMillis = Long.MIN_VALUE;
  private long lastKeyframeMillis = Long.MIN_VALUE;
  private boolean keyframeDue;
  private int seq;

  HudStream() {
    Arrays.fill(windowTimes, Long.MIN_VALUE);
  }

  /**
   * Replaces the subscription. {@code "*monitor"} expands to {@code monitorIds}; unknown and repeated ids are kept
   * once and stay unavailable until the catalog knows them. At most {@link FrameLimits#MAX_SUBSCRIBED} ids.
   */
  void subscribe(int periodMs, List<String> samplerIds, int floorMs, List<String> monitorIds, HudCatalog catalog) {
    requested = List.copyOf(samplerIds);
    requestedPeriod = Math.max(Math.max(1, floorMs), periodMs <= 0 ? FrameLimits.DEFAULT_HUD_PERIOD_MILLIS : periodMs);
    period = requestedPeriod;
    expand(monitorIds, catalog);
  }

  /** Re-resolves the subscription after the catalog or the player's monitor groups changed. */
  void expand(List<String> monitorIds, HudCatalog catalog) {
    Set<String> expanded = new LinkedHashSet<>();
    for (String id : requested) {
      if (ClientFrame.Subscribe.MONITOR.equals(id)) {
        expanded.addAll(monitorIds);
      } else {
        expanded.add(id);
      }
    }
    int count = Math.min(expanded.size(), FrameLimits.MAX_SUBSCRIBED);
    ids = new String[count];
    indexes = new int[count];
    lastDisplay = new String[count];
    lastAvailable = new boolean[count];
    delivered = new boolean[count];
    int slot = 0;
    for (String id : expanded) {
      if (slot >= count) {
        break;
      }
      ids[slot] = id;
      indexes[slot] = catalog.index(id);
      slot++;
    }
    lastSequence = Long.MIN_VALUE;
    keyframeDue = true;
  }

  boolean active() {
    return ids.length > 0;
  }

  int period() {
    return period;
  }

  int subscribed() {
    return ids.length;
  }

  /** The ids the stream reads, for demand marking. */
  String[] ids() {
    return ids;
  }

  /**
   * The frame to send now, or null when the period has not passed, the metrics did not move, or nothing changed.
   * The caller reports what it sent through {@link #sent(long, int, int)}.
   */
  ServerFrame.Hud poll(WebMetricsSource.Frame frame, HudCatalog catalog, long nowMillis) {
    if (ids.length == 0) {
      return null;
    }
    if (lastPushMillis != Long.MIN_VALUE && nowMillis - lastPushMillis < period) {
      return null;
    }
    boolean keyframe = keyframeDue || lastKeyframeMillis == Long.MIN_VALUE
        || nowMillis - lastKeyframeMillis >= FrameLimits.HUD_KEYFRAME_MILLIS;
    if (!keyframe && frame.sequence() == lastSequence) {
      return null;
    }
    lastSequence = frame.sequence();
    List<WebMetricsSource.Value> values = frame.values();
    boolean aligned = catalog.matches(values);
    changed.clear();
    for (int slot = 0; slot < ids.length; slot++) {
      int index = indexes[slot];
      WebMetricsSource.Value value = aligned && index >= 0 ? values.get(index) : null;
      boolean available = value != null && value.available();
      String display = value == null || value.display() == null ? "" : value.display();
      if (!keyframe && delivered[slot] && available == lastAvailable[slot] && display.equals(lastDisplay[slot])) {
        continue;
      }
      if (index < 0) {
        if (keyframe) {
          lastDisplay[slot] = "";
          lastAvailable[slot] = false;
          delivered[slot] = true;
        }
        continue;
      }
      lastDisplay[slot] = display;
      lastAvailable[slot] = available;
      delivered[slot] = true;
      float number = value == null || !Double.isFinite(value.value()) ? 0F : (float) value.value();
      changed.add(new ServerFrame.HudEntry(index, number, HudCatalog.clip(display, 64),
          HudCatalog.clip(value == null ? "" : value.suffix(), 32), available));
    }
    if (changed.isEmpty() && !keyframe) {
      return null;
    }
    if (keyframe) {
      keyframeDue = false;
      lastKeyframeMillis = nowMillis;
    }
    lastPushMillis = nowMillis;
    seq = (seq + 1) & 0x0FFFFFFF;
    return new ServerFrame.Hud(seq, frame.capturedAtMs(), keyframe ? ServerFrame.Hud.KEYFRAME : 0, changed);
  }

  /** Records {@code bytes} sent at {@code nowMillis} and moves the period against {@code maxBytesPerSecond}. */
  void sent(long nowMillis, int bytes, int maxBytesPerSecond) {
    windowTimes[windowCursor] = nowMillis;
    windowBytes[windowCursor] = bytes;
    windowCursor = (windowCursor + 1) % WINDOW_SLOTS;
    long rate = bytesPerSecond(nowMillis);
    long budget = Math.max(1, maxBytesPerSecond);
    if (rate > budget) {
      period = Math.min(MAX_PERIOD_MILLIS, Math.max(period, requestedPeriod) * 2);
    } else if (rate * 2 < budget && period > requestedPeriod) {
      period = Math.max(requestedPeriod, period / 2);
    }
  }

  /** Bytes per second averaged over the budget window ending at {@code nowMillis}. */
  long bytesPerSecond(long nowMillis) {
    long total = 0L;
    for (int slot = 0; slot < WINDOW_SLOTS; slot++) {
      long at = windowTimes[slot];
      if (at != Long.MIN_VALUE && nowMillis - at < FrameLimits.BUDGET_WINDOW_MILLIS) {
        total += windowBytes[slot];
      }
    }
    return total * 1000L / FrameLimits.BUDGET_WINDOW_MILLIS;
  }
}
