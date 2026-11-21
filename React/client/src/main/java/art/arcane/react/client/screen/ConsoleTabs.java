package art.arcane.react.client.screen;

import art.arcane.react.client.screen.maps.MapsTab;
import art.arcane.react.client.screen.observe.HeatmapTab;
import art.arcane.react.client.screen.observe.MemoryTab;
import art.arcane.react.client.screen.observe.OverviewTab;
import art.arcane.react.client.screen.observe.OwnersTab;
import art.arcane.react.client.screen.observe.TimingsTab;
import art.arcane.react.client.screen.observe.WorldTab;
import art.arcane.react.client.screen.operate.ConfigTab;
import art.arcane.react.client.screen.operate.ControlsTab;
import art.arcane.react.client.screen.operate.ProfilerTab;
import art.arcane.react.client.screen.operate.SnapshotsTab;

import java.util.List;
import java.util.function.Supplier;

/** Every console tab, in display order. */
public final class ConsoleTabs {
  public static final List<Supplier<ConsoleTab>> ALL = List.of(OverviewTab::new, TimingsTab::new, MemoryTab::new,
      WorldTab::new, OwnersTab::new, HeatmapTab::new, MapsTab::new, ProfilerTab::new, SnapshotsTab::new,
      ControlsTab::new, ConfigTab::new);

  private ConsoleTabs() {
  }
}
