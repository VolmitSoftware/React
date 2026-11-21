package art.arcane.react.client.data;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.ui.Tokens;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

/**
 * Live sampler values from the {@code Hud} stream, with history for graphs. Client thread only. Every caller owns one
 * wanted set; the server streams their union. History takes one point per {@link #periodMs()} for each wanted sampler
 * that has a value, so its time axis stays even while delta frames skip unchanged samplers.
 */
public final class HudFeed {
  public static final int HISTORY = 300;
  /** The owner of the set {@link #subscribe(Set)} replaces. */
  public static final String DEFAULT_OWNER = "hud";

  private final Predicate<ClientFrame> sender;
  private final BooleanSupplier ready;
  private final Sample missing = new Sample();
  private final Map<String, Sample> samples = new HashMap<>();
  private final Map<String, FloatRing> history = new HashMap<>();
  private final Map<String, ServerFrame.CatalogEntry> catalog = new HashMap<>();
  private final Map<String, Set<String>> wanted = new LinkedHashMap<>();
  private final List<String> union = new ArrayList<>();
  private String[] byIndex = new String[0];
  private List<String> subscribed = List.of();
  private List<Group> groups = List.of();
  private List<ServerFrame.MonitorGroup> rawGroups = List.of();
  private final IntSupplier period;
  private int sentPeriodMs;
  private boolean dirty;
  private boolean wasReady;
  private long nextPointMs = Long.MIN_VALUE;
  private long lastPointMs = Long.MIN_VALUE;

  public HudFeed() {
    this(ReactClient::send, () -> ReactClient.session().has(ClientCapabilities.HUD),
        () -> ReactClient.hud().periodMs());
  }

  /** {@code period} is the stream period the player chose; a change resubscribes on the next tick. */
  HudFeed(Predicate<ClientFrame> sender, BooleanSupplier ready, IntSupplier period) {
    this.sender = sender;
    this.ready = ready;
    this.period = period;
  }

  /** Registers frame listeners; called once from {@code ReactClient.init}. */
  public void install() {
    ReactClient.listen(ServerFrame.Catalog.class, this::catalog);
    ReactClient.listen(ServerFrame.Monitor.class, this::monitor);
    ReactClient.listen(ServerFrame.Hud.class, this::hud);
    ReactClient.onSession((ClientSession session) -> sessionChanged());
  }

  public void tick(long nowMs) {
    boolean isReady = ready.getAsBoolean();
    int period = period();
    if (isReady && (dirty || !wasReady || period != sentPeriodMs)) {
      if (sender.test(new ClientFrame.Subscribe(period, union))) {
        subscribed = List.copyOf(union);
        sentPeriodMs = period;
        dirty = false;
      }
    }
    wasReady = isReady;
    if (!isReady) {
      return;
    }
    if (nextPointMs == Long.MIN_VALUE || nowMs >= nextPointMs) {
      boolean gap = lastPointMs != Long.MIN_VALUE && nowMs - lastPointMs > 4L * period;
      for (int index = 0; index < union.size(); index++) {
        String id = union.get(index);
        Sample sample = samples.get(id);
        if (sample != null && sample.available) {
          FloatRing ring = ring(id);
          if (gap) {
            ring.clear();
          }
          ring.push(sample.value);
        }
      }
      lastPointMs = nowMs;
      nextPointMs = nowMs + period;
    }
  }

  /** Replaces the wanted sampler set of {@link #DEFAULT_OWNER}, the HUD's. */
  public void subscribe(Set<String> ids) {
    subscribe(DEFAULT_OWNER, ids);
  }

  /** Replaces {@code owner}'s wanted set; an empty set drops the owner. */
  public void subscribe(String owner, Set<String> ids) {
    Set<String> previous = wanted.get(owner);
    if (ids.isEmpty()) {
      if (previous == null) {
        return;
      }
      wanted.remove(owner);
    } else {
      if (ids.equals(previous)) {
        return;
      }
      wanted.put(owner, new LinkedHashSet<>(ids));
    }
    Set<String> merged = new LinkedHashSet<>();
    for (Set<String> set : wanted.values()) {
      for (String id : set) {
        if (merged.size() < FrameLimits.MAX_SUBSCRIBED) {
          merged.add(id);
        }
      }
    }
    if (!merged.equals(new LinkedHashSet<>(union))) {
      union.clear();
      union.addAll(merged);
      dirty = true;
    }
  }

  /** The sampler ids the server was last asked to stream. */
  public List<String> subscribed() {
    return subscribed;
  }

  public int periodMs() {
    return period();
  }

  /** The HUD settings own the period; the server applies its own floor. */
  private int period() {
    return Math.max(50, period.getAsInt());
  }

  /** The current value; the returned object is reused and updated in place. */
  public Sample value(String id) {
    Sample sample = samples.get(id);
    return sample == null ? missing : sample;
  }

  /** The sampler's history; the ring is created on first ask and kept, so a graph can hold it. */
  public FloatRing history(String id) {
    return ring(id);
  }

  /** The sampler's display name from the catalog, or its id before the catalog names it. */
  public String name(String id) {
    ServerFrame.CatalogEntry entry = catalog.get(id);
    return entry == null ? id : entry.name();
  }

  /** The sampler's unit from the catalog, empty when unknown. */
  public String unit(String id) {
    ServerFrame.CatalogEntry entry = catalog.get(id);
    return entry == null ? "" : entry.unit();
  }

  /** The player's monitor configuration from the {@code Monitor} frame. */
  public List<Group> monitorGroups() {
    return groups;
  }

  void catalog(ServerFrame.Catalog frame) {
    int size = byIndex.length;
    for (ServerFrame.CatalogEntry entry : frame.entries()) {
      size = Math.max(size, entry.index() + 1);
    }
    if (size > byIndex.length) {
      byIndex = Arrays.copyOf(byIndex, Math.min(size, FrameLimits.MAX_CATALOG));
    }
    for (ServerFrame.CatalogEntry entry : frame.entries()) {
      if (entry.index() >= 0 && entry.index() < byIndex.length) {
        byIndex[entry.index()] = entry.id();
        catalog.put(entry.id(), entry);
      }
    }
    if (!rawGroups.isEmpty()) {
      groups = resolve(rawGroups);
    }
  }

  void monitor(ServerFrame.Monitor frame) {
    rawGroups = frame.groups();
    groups = resolve(rawGroups);
  }

  void hud(ServerFrame.Hud frame) {
    if (frame.keyframe()) {
      for (String id : union) {
        Sample sample = samples.get(id);
        if (sample != null) {
          sample.available = false;
        }
      }
    }
    for (ServerFrame.HudEntry entry : frame.entries()) {
      int index = entry.index();
      String id = index >= 0 && index < byIndex.length ? byIndex[index] : null;
      if (id == null) {
        continue;
      }
      Sample sample = samples.get(id);
      if (sample == null) {
        sample = new Sample();
        samples.put(id, sample);
      }
      sample.value = entry.value();
      sample.display = entry.available() ? entry.display() : Tokens.MISSING;
      sample.suffix = entry.available() ? Units.shown(entry.suffix(), unit(id)) : "";
      sample.available = entry.available();
      sample.atMs = frame.capturedAtMs();
    }
  }

  void sessionChanged() {
    samples.clear();
    for (FloatRing ring : history.values()) {
      ring.clear();
    }
    catalog.clear();
    byIndex = new String[0];
    groups = List.of();
    rawGroups = List.of();
    subscribed = List.of();
    wasReady = false;
    nextPointMs = Long.MIN_VALUE;
    lastPointMs = Long.MIN_VALUE;
  }

  private FloatRing ring(String id) {
    FloatRing ring = history.get(id);
    if (ring == null) {
      ring = new FloatRing(HISTORY);
      history.put(id, ring);
    }
    return ring;
  }

  private List<Group> resolve(List<ServerFrame.MonitorGroup> source) {
    List<Group> resolved = new ArrayList<>(source.size());
    for (ServerFrame.MonitorGroup group : source) {
      List<String> ids = new ArrayList<>(group.indexes().size());
      for (int index : group.indexes()) {
        if (index >= 0 && index < byIndex.length && byIndex[index] != null) {
          ids.add(byIndex[index]);
        }
      }
      resolved.add(new Group(group.name(), parseColor(group.colorHex()), ids));
    }
    return Collections.unmodifiableList(resolved);
  }

  /** {@code #RRGGBB} or {@code RRGGBB} as opaque ARGB; anything else is 0. */
  static int parseColor(String hex) {
    String digits = hex.startsWith("#") ? hex.substring(1) : hex;
    if (digits.length() != 6) {
      return 0;
    }
    try {
      return 0xFF000000 | Integer.parseInt(digits, 16);
    } catch (NumberFormatException exception) {
      return 0;
    }
  }

  public static final class Sample {
    public float value;
    public String display = Tokens.MISSING;
    public String suffix = "";
    public boolean available;
    public long atMs;
  }

  public record Group(String name, int argb, List<String> samplerIds) {
    public Group {
      samplerIds = List.copyOf(samplerIds);
    }
  }
}
