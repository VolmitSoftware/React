package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.LegacyTabs;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.load.LoadDimension;
import art.arcane.react.client.screen.operate.ProfilerTab;
import art.arcane.react.client.screen.operate.SnapshotsTab;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;

import java.util.List;
import java.util.function.Supplier;

/** LOAD's CALL dimension. Until it is built it hosts the Profiler and Snapshots tabs. */
public final class CallDimension implements LoadDimension {
  private final LegacyTabs tabs;
  private Route route = Route.of("load", "call");

  public CallDimension() {
    this(List.of(ProfilerTab::new, SnapshotsTab::new));
  }

  public CallDimension(List<Supplier<ConsoleTab>> factories) {
    tabs = new LegacyTabs(factories);
  }

  @Override
  public String id() {
    return "call";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.profiler";
  }

  @Override
  public void attach(PlaceHost host) {
    tabs.attach(host);
  }

  @Override
  public void opened() {
    tabs.opened();
  }

  @Override
  public void closed() {
    tabs.closed();
  }

  @Override
  public void dispose() {
    tabs.dispose();
  }

  @Override
  public void navigate(Route next) {
    boolean snapshots = "snapshots".equals(next.segment(2));
    tabs.show(snapshots ? "snapshots" : "profiler", next.param(LegacyTabs.ARGUMENT));
    route = snapshots ? Route.of("load", "call", "snapshots") : Route.of("load", "call");
  }

  @Override
  public Route route() {
    return route;
  }

  @Override
  public List<Crumb> crumbs() {
    return List.of();
  }

  @Override
  public void layout(Columns columns, int toolsX, int toolsY, int toolsW, int toolsH) {
    tabs.bounds(columns.x(), columns.y(), columns.w(), columns.h());
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    tabs.render(draw, context);
  }

  @Override
  public boolean back() {
    return false;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    return tabs.mouse(event);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return tabs.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    return tabs.key(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return tabs.character(codePoint, modifiers);
  }

  @Override
  public void index(PaletteSink sink) {
  }

  @Override
  public String qa(String command, String[] args) {
    return null;
  }
}
