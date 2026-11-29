package art.arcane.react.client.hud;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.data.HudFeed;

import java.util.List;

/** What widgets read. Live in game; replayed fixtures offscreen. No method may allocate once data is steady. */
public interface HudData {
  /** True once a server session streams HUD data. */
  boolean live();

  HudFeed.Sample sample(String samplerId);

  FloatRing history(String samplerId);

  List<HudFeed.Group> groups();

  /** The sampler's readable label in upper case; the same instance until {@link #labelsRevision()} moves. */
  String label(String samplerId);

  /** A shorter label for tight cells (for example {@code CHUNKS} for {@code LOADED CHUNKS}); the full label when none. */
  default String compactLabel(String samplerId) {
    return label(samplerId);
  }

  /** The unit printed beside the sampler's value, without chat-bar tags; empty for none. */
  default String unit(String samplerId) {
    return sample(samplerId).suffix;
  }

  long labelsRevision();

  String serverName();

  /** "Mod" or "Plugin", as the server names its owners. */
  String ownerNoun();

  OwnerBoard owners();

  AlertBoard alerts();

  /** Map renderer ids the server offers, for pickers. */
  List<MapChoice> maps();

  record MapChoice(String id, String name, int gridW, int gridH) {
  }
}
