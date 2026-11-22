package art.arcane.react.client.screen;

import art.arcane.react.client.Lang;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Segments;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Hosts tabs from before the console redesign inside a stub place, so every capability stays reachable until the
 * owning lane replaces the stub. More than one tab gets a segment row at the top. Deleted at the merge sweep with
 * {@link ConsoleTab}; new code does not use it.
 */
public final class LegacyTabs {
  /** Where each old tab now lives, so a tab that opened another still lands on it. */
  private static final Map<String, String> ROUTES = Map.ofEntries(Map.entry("overview", "health/overview"),
      Map.entry("timings", "health/timings"), Map.entry("memory", "health/memory"), Map.entry("world", "load/world"),
      Map.entry("owners", "load/owner"), Map.entry("heatmap", "load/chunk"), Map.entry("profiler", "load/call"),
      Map.entry("snapshots", "load/call/snapshots"), Map.entry("maps", "maps"),
      Map.entry("controls", "controls/features"), Map.entry("config", "controls/server"));
  /** The route parameter that carries an old tab's focus argument. */
  public static final String ARGUMENT = "arg";

  private final List<ConsoleTab> tabs = new ArrayList<>();
  private final List<ConsoleTab> visible = new ArrayList<>();
  private final Segments segments;
  private PlaceHost host;
  private ConsoleTab selected;
  private ClientRole shownRole;
  private boolean open;
  private int x;
  private int y;
  private int w;
  private int h;

  public LegacyTabs(List<Supplier<ConsoleTab>> factories) {
    for (Supplier<ConsoleTab> factory : factories) {
      ConsoleTab tab = factory.get();
      tab.navigator(this::navigate);
      tabs.add(tab);
    }
    segments = new Segments(List.of(), (int index) -> show(visible.get(index).id(), null));
  }

  /** The route of old tab {@code tabId}, or null. */
  public static Route route(String tabId) {
    String route = ROUTES.get(tabId);
    return route == null ? null : Route.parse(route);
  }

  public void attach(PlaceHost value) {
    host = value;
  }

  private void navigate(String tabId, String argument) {
    Route route = route(tabId);
    if (route == null || host == null) {
      return;
    }
    host.go(argument == null ? route : route.with(ARGUMENT, argument));
  }

  public List<ConsoleTab> tabs() {
    return tabs;
  }

  public ConsoleTab selected() {
    return selected;
  }

  /** Shows tab {@code tabId} when the role sees it, focused on {@code argument} when that is not null. */
  public void show(String tabId, String argument) {
    syncRole();
    for (ConsoleTab tab : visible) {
      if (tab.id().equals(tabId)) {
        select(tab);
        if (argument != null) {
          tab.focus(argument);
        }
        return;
      }
    }
    if (selected == null && !visible.isEmpty()) {
      select(visible.get(0));
    }
  }

  private void select(ConsoleTab tab) {
    if (tab == selected) {
      return;
    }
    if (selected != null && open) {
      selected.closed();
    }
    selected = tab;
    segments.selected(visible.indexOf(tab));
    layoutTab();
    if (open) {
      tab.opened();
    }
  }

  private void syncRole() {
    ClientRole role = host == null ? ClientRole.ADMIN : host.session().role();
    if (role == shownRole) {
      return;
    }
    shownRole = role;
    visible.clear();
    List<String> labels = new ArrayList<>();
    for (ConsoleTab tab : tabs) {
      if (role.atLeast(tab.minRole())) {
        visible.add(tab);
        labels.add(Lang.get(tab.titleKey()));
      }
    }
    segments.labels(labels);
    if (selected != null && !visible.contains(selected)) {
      if (open) {
        selected.closed();
      }
      selected = null;
    }
    if (selected == null && !visible.isEmpty()) {
      select(visible.get(0));
    } else if (selected != null) {
      segments.selected(visible.indexOf(selected));
    }
    layoutTab();
  }

  public void opened() {
    open = true;
    syncRole();
    if (selected != null) {
      selected.opened();
    }
  }

  public void closed() {
    if (selected != null && open) {
      selected.closed();
    }
    open = false;
  }

  public void dispose() {
    for (ConsoleTab tab : tabs) {
      tab.dispose();
    }
  }

  public void bounds(int x, int y, int w, int h) {
    this.x = x;
    this.y = y;
    this.w = w;
    this.h = h;
    layoutTab();
  }

  private boolean segmented() {
    return visible.size() > 1;
  }

  private void layoutTab() {
    int top = y;
    if (segmented()) {
      int segmentW = Math.min(w, visible.size() * 96);
      segments.bounds(x, y, segmentW, Tokens.ROW);
      top += Tokens.ROW + Tokens.GRID;
    }
    if (selected != null) {
      selected.bounds(x, top, w, Math.max(0, y + h - top));
    }
  }

  public void render(UiDraw draw, RenderContext context) {
    syncRole();
    if (segmented()) {
      segments.render(draw, context);
    }
    if (selected != null) {
      selected.render(draw, context);
    }
  }

  public boolean mouse(UiMouseEvent event) {
    if (segmented() && segments.mouse(event)) {
      return true;
    }
    return selected != null && selected.mouse(event);
  }

  public boolean scroll(double mouseX, double mouseY, double amount) {
    return selected != null && selected.scroll(mouseX, mouseY, amount);
  }

  public boolean key(UiKeyEvent event) {
    return selected != null && selected.key(event);
  }

  public boolean character(int codePoint, int modifiers) {
    return selected != null && selected.character(codePoint, modifiers);
  }
}
