package art.arcane.react.client.screen.load;

import art.arcane.react.client.Lang;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.LegacyTabs;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.Place;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.load.call.CallDimension;
import art.arcane.react.client.screen.observe.HeatmapTab;
import art.arcane.react.client.screen.observe.OwnersTab;
import art.arcane.react.client.screen.observe.WorldTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Segments;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * LOAD: the OWNER, WORLD, CHUNK and CALL dimensions, switched in the context bar. Until the place is built the first
 * three host the Owners, World and Heatmap tabs.
 */
public final class LoadPlace implements Place {
  private static final int SWITCH_CELL = 64;
  private final List<LoadDimension> dimensions = new ArrayList<>();
  private final Segments switcher;
  private LoadDimension current;
  private List<Crumb> crumbs = List.of();
  private boolean open;
  private Columns columns;
  private int toolsX;
  private int toolsY;
  private int toolsW;
  private int toolsH;

  public LoadPlace() {
    this(new LegacyDimension("owner", "react.client.tab.owners", OwnersTab::new),
        new LegacyDimension("world", "react.client.tab.world", WorldTab::new),
        new LegacyDimension("chunk", "react.client.tab.heatmap", HeatmapTab::new), new CallDimension());
  }

  public LoadPlace(LoadDimension... dims) {
    List<String> labels = new ArrayList<>();
    for (LoadDimension dimension : dims) {
      dimensions.add(dimension);
      labels.add(Lang.get(dimension.titleKey()));
    }
    switcher = new Segments(labels, (int index) -> select(dimensions.get(index), null));
    current = dimensions.get(0);
  }

  public static void install() {
  }

  @Override
  public String id() {
    return "load";
  }

  @Override
  public String titleKey() {
    return "react.client.place.load";
  }

  @Override
  public Glyph glyph() {
    return Glyph.OWNER;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void attach(PlaceHost host) {
    for (LoadDimension dimension : dimensions) {
      dimension.attach(host);
    }
  }

  @Override
  public void opened() {
    open = true;
    current.opened();
  }

  @Override
  public void closed() {
    current.closed();
    open = false;
  }

  @Override
  public void dispose() {
    for (LoadDimension dimension : dimensions) {
      dimension.dispose();
    }
  }

  @Override
  public void navigate(Route route) {
    String id = route.segment(1);
    LoadDimension target = dimensions.get(0);
    for (LoadDimension dimension : dimensions) {
      if (dimension.id().equals(id)) {
        target = dimension;
      }
    }
    select(target, route.depth() > 1 ? route : null);
  }

  private void select(LoadDimension target, Route route) {
    if (target != current) {
      if (open) {
        current.closed();
      }
      current = target;
      if (columns != null) {
        layoutCurrent();
      }
      if (open) {
        current.opened();
      }
    }
    switcher.selected(dimensions.indexOf(current));
    current.navigate(route == null ? Route.of("load", current.id()) : route);
    List<Crumb> next = new ArrayList<>();
    next.add(new Crumb(Lang.get(current.titleKey()), Route.of("load", current.id())));
    next.addAll(current.crumbs());
    crumbs = next;
  }

  @Override
  public Route route() {
    return current.route();
  }

  @Override
  public List<Crumb> crumbs() {
    return crumbs;
  }

  @Override
  public void layout(Columns grid, int x, int y, int w, int h) {
    columns = grid;
    toolsX = x;
    toolsY = y;
    toolsW = w;
    toolsH = h;
    layoutCurrent();
  }

  private void layoutCurrent() {
    int switchW = Math.min(toolsW, dimensions.size() * SWITCH_CELL);
    switcher.bounds(toolsX + toolsW - switchW, toolsY, switchW, toolsH);
    current.layout(columns, toolsX, toolsY, Math.max(0, toolsW - switchW), toolsH);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    switcher.render(draw, context);
    current.render(draw, context);
  }

  @Override
  public boolean back() {
    return current.back();
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    return switcher.mouse(event) || current.mouse(event);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return current.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    return current.key(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return current.character(codePoint, modifiers);
  }

  @Override
  public void index(PaletteSink sink) {
    for (LoadDimension dimension : dimensions) {
      dimension.index(sink);
    }
  }

  @Override
  public String qa(String command, String[] args) {
    return current.qa(command, args);
  }

  /** A dimension over one tab from before the console redesign, until LOAD builds the real one. */
  private static final class LegacyDimension implements LoadDimension {
    private final String id;
    private final String titleKey;
    private final LegacyTabs tabs;

    private LegacyDimension(String id, String titleKey, Supplier<ConsoleTab> tab) {
      this.id = id;
      this.titleKey = titleKey;
      this.tabs = new LegacyTabs(List.of(tab));
    }

    @Override
    public String id() {
      return id;
    }

    @Override
    public String titleKey() {
      return titleKey;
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
    public void navigate(Route route) {
      String argument = route.param(LegacyTabs.ARGUMENT);
      if (!tabs.tabs().isEmpty()) {
        tabs.show(tabs.tabs().get(0).id(), argument);
      }
    }

    @Override
    public Route route() {
      return Route.of("load", id);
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
}
