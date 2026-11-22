package art.arcane.react.client.screen.health;

import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.screen.LegacyPlace;
import art.arcane.react.client.screen.observe.MemoryTab;
import art.arcane.react.client.screen.observe.OverviewTab;
import art.arcane.react.client.screen.observe.TimingsTab;
import art.arcane.react.client.ui.Glyph;

import java.util.List;
import java.util.function.Supplier;

/** HEALTH. Until the place is built it hosts the Overview, Timings and Memory tabs. */
public final class HealthPlace extends LegacyPlace {
  public HealthPlace() {
    this(List.of(OverviewTab::new, TimingsTab::new, MemoryTab::new));
  }

  public HealthPlace(List<Supplier<ConsoleTab>> tabs) {
    super("health", Glyph.TPS, tabs);
  }

  public static void install() {
  }

  @Override
  protected String tabFor(String segment) {
    return "timings".equals(segment) || "memory".equals(segment) ? segment : "overview";
  }

  @Override
  protected String segmentFor(String tabId) {
    return tabId;
  }
}
