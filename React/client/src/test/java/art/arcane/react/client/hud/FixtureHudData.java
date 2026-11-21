package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.ui.Tokens;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Offscreen HUD data built from a test sequence of {@code Catalog}, {@code Monitor} and {@code Hud} frames, with
 * display strings shaped like the server samplers' own. Test fixture values, never shown in game.
 */
final class FixtureHudData implements HudData {
  private final Map<Integer, String> ids = new HashMap<>();
  private final Map<String, String> names = new HashMap<>();
  private final Map<String, HudFeed.Sample> samples = new HashMap<>();
  private final Map<String, FloatRing> rings = new HashMap<>();
  private final Map<String, String> labels = new HashMap<>();
  private final HudFeed.Sample missing = new HudFeed.Sample();
  private final FloatRing empty = new FloatRing(HudFeed.HISTORY);
  private final OwnerBoard owners = new OwnerBoard();
  private final AlertBoard alerts = new AlertBoard();
  private final List<HudFeed.Group> groups = new ArrayList<>();
  private boolean live = true;
  private String serverName = "fixture";

  /** Puts the bundled English strings back, in case another test installed its own translator. */
  static void bundledLang() {
    Map<String, String> strings = Lang.bundledStrings();
    Lang.install((String key, Object[] args) -> {
      String pattern = strings.getOrDefault(key, key);
      return args.length == 0 ? pattern : String.format(pattern, args);
    });
  }

  void apply(ServerFrame frame) {
    if (frame instanceof ServerFrame.Catalog catalog) {
      for (ServerFrame.CatalogEntry entry : catalog.entries()) {
        ids.put(entry.index(), entry.id());
        names.put(entry.id(), entry.name());
      }
      labels.clear();
    } else if (frame instanceof ServerFrame.Monitor monitor) {
      groups.clear();
      for (ServerFrame.MonitorGroup group : monitor.groups()) {
        List<String> members = new ArrayList<>();
        for (int index : group.indexes()) {
          members.add(ids.get(index));
        }
        groups.add(new HudFeed.Group(group.name(), 0xFF000000 | Integer.parseInt(group.colorHex().substring(1), 16),
            members));
      }
    } else if (frame instanceof ServerFrame.Hud hud) {
      for (ServerFrame.HudEntry entry : hud.entries()) {
        String id = ids.get(entry.index());
        HudFeed.Sample sample = samples.computeIfAbsent(id, (String key) -> new HudFeed.Sample());
        sample.value = entry.value();
        sample.display = entry.display();
        sample.suffix = entry.suffix();
        sample.available = entry.available();
        sample.atMs = hud.capturedAtMs();
        if (entry.available()) {
          rings.computeIfAbsent(id, (String key) -> new FloatRing(HudFeed.HISTORY)).push(entry.value());
        }
      }
    }
  }

  void live(boolean value) {
    live = value;
  }

  void serverName(String value) {
    serverName = value;
  }

  @Override
  public boolean live() {
    return live;
  }

  @Override
  public HudFeed.Sample sample(String samplerId) {
    HudFeed.Sample sample = samples.get(samplerId);
    return sample == null ? missing : sample;
  }

  @Override
  public FloatRing history(String samplerId) {
    FloatRing ring = rings.get(samplerId);
    return ring == null ? empty : ring;
  }

  @Override
  public List<HudFeed.Group> groups() {
    return groups;
  }

  @Override
  public String label(String samplerId) {
    String label = labels.get(samplerId);
    if (label == null) {
      label = LiveHudData.shortLabel(samplerId, names.get(samplerId));
      labels.put(samplerId, label);
    }
    return label;
  }

  @Override
  public long labelsRevision() {
    return 0L;
  }

  @Override
  public String serverName() {
    return serverName;
  }

  @Override
  public String ownerNoun() {
    return "Mod";
  }

  @Override
  public OwnerBoard owners() {
    return owners;
  }

  @Override
  public AlertBoard alerts() {
    return alerts;
  }

  @Override
  public List<String> samplerIds() {
    return new ArrayList<>(names.keySet());
  }

  @Override
  public List<MapChoice> maps() {
    return List.of();
  }

  /** A deterministic five-minute test sequence at 250 ms with one tick-time spike over budget. */
  static FixtureHudData sequence() {
    bundledLang();
    FixtureHudData data = new FixtureHudData();
    String[] samplerIds = {"ticks-per-second", "tick-time", "memory-used-after-gc", "memory-used", "memory-free",
        "chunks", "entities", "players"};
    String[] samplerNames = {"Ticks per second", "Tick time", "Memory after GC", "Memory used", "Memory free",
        "Chunks", "Entities", "Players"};
    List<ServerFrame.CatalogEntry> catalog = new ArrayList<>();
    for (int index = 0; index < samplerIds.length; index++) {
      catalog.add(new ServerFrame.CatalogEntry(index, samplerIds[index], samplerNames[index], "", 1));
    }
    data.apply(new ServerFrame.Catalog(1, catalog));
    data.apply(new ServerFrame.Monitor(List.of(
        new ServerFrame.MonitorGroup("Tick", "#4ADE80", List.of(0, 1)),
        new ServerFrame.MonitorGroup("Memory", "#FFB547", List.of(2)),
        new ServerFrame.MonitorGroup("World", "#5CE1FF", List.of(5, 6, 7)))));
    long start = 1_700_000_000_000L;
    for (int step = 0; step < HudFeed.HISTORY; step++) {
      double phase = step / 9.0;
      double mspt = 21.0 + 6.0 * Math.sin(phase) + 3.0 * Math.sin(phase * 3.7) + (step == 236 ? 46.0 : 0.0)
          + (step == 237 ? 18.0 : 0.0);
      double tps = Math.min(20.0, 1000.0 / Math.max(50.0, mspt)) - (step >= 236 && step < 244 ? 0.6 : 0.0);
      double used = 3.4e9 + 1.2e9 * ((step % 120) / 120.0);
      double free = 8.0e9 - used;
      double chunks = 1850 + step / 3;
      double entities = 930 + 40 * Math.sin(phase / 2.0);
      List<ServerFrame.HudEntry> entries = new ArrayList<>();
      entries.add(entry(0, tps, tps > 19.98 ? "20" : Long.toString(Math.round(tps)), "TPS"));
      entries.add(entry(1, mspt, String.format(Locale.ROOT, "%.2f", mspt), "ms"));
      entries.add(entry(2, used * 0.92, gigabytes(used * 0.92), "GB"));
      entries.add(entry(3, used, gigabytes(used), "GB"));
      entries.add(entry(4, free, gigabytes(free), "GB"));
      entries.add(entry(5, chunks, String.format(Locale.ROOT, "%,d", Math.round(chunks)), "CHK"));
      entries.add(entry(6, entities, String.format(Locale.ROOT, "%,d", Math.round(entities)), "ENT"));
      entries.add(entry(7, 3, "3", "PLR"));
      data.apply(new ServerFrame.Hud(step, start + step * 250L, step == 0 ? 1 : 0, entries));
    }
    data.owners.set(new String[] {"minecraft", "create", "ae2", "mekanism", "react"},
        new String[] {"Minecraft", "Create", "Applied Energistics 2", "Mekanism", "React"},
        new double[] {212.0, 118.4, 67.1, 50.9, 16.2});
    data.alerts.set(new int[] {Tokens.BAD}, new String[] {"Tick spike"},
        new String[] {String.format(Locale.ROOT, "Tick time %.0f ms, over the %.0f ms budget", 67.0,
            Tokens.MSPT_BUDGET)});
    return data;
  }

  private static String gigabytes(double bytes) {
    return String.format(Locale.ROOT, "%.1f", bytes / (1024.0 * 1024.0 * 1024.0));
  }

  private static ServerFrame.HudEntry entry(int index, double value, String display, String suffix) {
    return new ServerFrame.HudEntry(index, (float) value, display, suffix, true);
  }
}
