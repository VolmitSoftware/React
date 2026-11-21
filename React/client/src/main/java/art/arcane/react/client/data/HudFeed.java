package art.arcane.react.client.data;

import art.arcane.react.client.ui.Tokens;

import java.util.List;
import java.util.Set;

/** Live sampler values from the {@code Hud} stream, with history for graphs. Client thread only. */
public final class HudFeed {
  public static final int HISTORY = 300;

  private final Sample missing = new Sample();
  private final FloatRing empty = new FloatRing(HISTORY);

  /** Registers frame listeners; called once from {@code ReactClient.init}. */
  public void install() {
  }

  public void tick(long nowMs) {
  }

  /** Replaces the wanted sampler set; the union of every caller's set is what the server streams. */
  public void subscribe(Set<String> ids) {
  }

  /** The current value; the returned object is reused and updated in place. */
  public Sample value(String id) {
    return missing;
  }

  public FloatRing history(String id) {
    return empty;
  }

  /** The player's monitor configuration from the {@code Monitor} frame. */
  public List<Group> monitorGroups() {
    return List.of();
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
