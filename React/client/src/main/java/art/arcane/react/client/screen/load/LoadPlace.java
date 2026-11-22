package art.arcane.react.client.screen.load;

import art.arcane.react.client.Lang;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.Place;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.load.call.CallDimension;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.FocusChain;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.Segments;

import java.util.ArrayList;
import java.util.List;

/**
 * LOAD: what costs the tick, where, and in which code. Four dimensions, OWNER, WORLD, CHUNK and CALL, switched at the
 * left of the context bar's tools; each dimension owns the rest of the tools and the content grid. OWNER and WORLD
 * share the chart window, stepped with {@code [} and {@code ]}.
 */
public final class LoadPlace implements Place {
  private static final int LOAD_TOOLS = 9;
  private final List<LoadDimension> dimensions = new ArrayList<>();
  private final LoadWindow.Shared window;
  private final Segments switcher;
  private LoadDimension current;
  private PlaceHost host;
  private boolean open;
  private Columns columns;
  private int toolsX;
  private int toolsY;
  private int toolsW;
  private int toolsH;

  public LoadPlace() {
    this(LoadSources.live());
  }

  public LoadPlace(LoadSources sources) {
    this(new LoadWindow.Shared(), sources);
  }

  private LoadPlace(LoadWindow.Shared window, LoadSources sources) {
    this(window, new OwnerDimension(sources, window), new WorldDimension(sources, window),
        new ChunkDimension(sources), new CallDimension());
  }

  public LoadPlace(LoadWindow.Shared window, LoadDimension... dims) {
    this.window = window;
    List<String> labels = new ArrayList<>();
    for (LoadDimension dimension : dims) {
      dimensions.add(dimension);
      labels.add(Lang.get(dimension.titleKey()));
    }
    switcher = new Segments(labels, (int index) -> go(dimensions.get(index)));
    current = dimensions.get(0);
  }

  /** Registers LOAD's scripted checks on the QA bridge. */
  public static void install() {
    Qa.register("heatmap-check", (String[] args) -> {
      UiScreen screen = Qa.screen();
      if (screen instanceof ConsoleScreen console && console.current() instanceof LoadPlace load) {
        String answer = load.dimension(ChunkDimension.ID).qa("heatmap-check", args);
        Qa.log(load.current.id().equals(ChunkDimension.ID) ? answer : "FAIL heatmap-check: chunk not shown");
      } else {
        Qa.log("FAIL heatmap-check: load not open");
      }
      return QaTask.DONE;
    });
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
  public void attach(PlaceHost value) {
    host = value;
    window.set(LoadWindow.parse(value.memory().window(), Motion.now()));
    for (LoadDimension dimension : dimensions) {
      dimension.attach(value);
    }
  }

  @Override
  public void opened() {
    open = true;
    if (columns != null) {
      columns.depth(0);
    }
    current.opened();
    chain();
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

  /** The dimension with route segment {@code id}, or the first. */
  LoadDimension dimension(String id) {
    for (LoadDimension dimension : dimensions) {
      if (dimension.id().equals(id)) {
        return dimension;
      }
    }
    return dimensions.get(0);
  }

  /** The dimension on display. */
  public LoadDimension current() {
    return current;
  }

  /** The shared chart window. */
  public LoadWindow window() {
    return window.get();
  }

  @Override
  public void navigate(Route route) {
    String id = route.segment(1);
    LoadDimension target = id == null || id.isEmpty() ? current : dimension(id);
    show(target);
    current.navigate(route.depth() > 1 ? route : Route.of("load", current.id()));
  }

  private void go(LoadDimension target) {
    if (host != null) {
      host.go(target.route());
    } else {
      show(target);
    }
  }

  private void show(LoadDimension target) {
    if (target != current) {
      if (open) {
        current.closed();
      }
      current = target;
      if (columns != null) {
        columns.depth(0);
        layoutCurrent();
      }
      if (open) {
        current.opened();
      }
    }
    switcher.selected(dimensions.indexOf(current));
    chain();
  }

  /** Hands the shell's focus chain the switch and the shown dimension's controls, in visual order. */
  private void chain() {
    if (host == null) {
      return;
    }
    FocusChain focus = host.focus();
    focus.clear();
    focus.add(switcher);
    if (current instanceof PaneDimension) {
      List<Component> parts = ((PaneDimension) current).parts();
      for (int index = 0; index < parts.size(); index++) {
        focus.add(parts.get(index));
      }
    }
  }

  @Override
  public Route route() {
    return current.route();
  }

  @Override
  public List<Crumb> crumbs() {
    return current.crumbs();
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
    int cell = 0;
    for (String label : switcher.labels()) {
      cell = Math.max(cell, Reserve.text(label));
    }
    int switchW = Math.min(toolsW, dimensions.size() * (cell + 2 * Tokens.PAD));
    switcher.bounds(toolsX, toolsY, switchW, toolsH);
    int gap = switchW + 8;
    current.layout(columns, toolsX + gap, toolsY, Math.max(0, toolsW - gap), toolsH);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (host != null && !window.get().id().equals(host.memory().window())) {
      host.memory().window(window.get().id());
    }
    switcher.render(draw, context);
    current.render(draw, context);
  }

  @Override
  public boolean back() {
    if (current.back()) {
      return true;
    }
    if (host != null) {
      host.closeConsole();
      return true;
    }
    return false;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (host != null) {
      host.focus().mouse(event);
    }
    return current.mouse(event) || switcher.mouse(event);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return current.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (current instanceof PaneDimension && ((PaneDimension) current).modal()) {
      return current.key(event);
    }
    if (!(current instanceof PaneDimension)) {
      return ownChainKey(event);
    }
    if (host != null && event.action() != UiKeyEvent.Action.RELEASE) {
      FocusChain focus = host.focus();
      if (focus.current() != null && focus.current().showsFocus() && focus.current().key(event)) {
        return true;
      }
      int key = event.key();
      boolean activate = key == UiKeys.ENTER || key == UiKeys.KP_ENTER || key == UiKeys.SPACE;
      if (key == UiKeys.TAB && !event.control() || activate && focus.current() != null) {
        return focus.key(event);
      }
    }
    return current.key(event);
  }

  /**
   * Keys for a dimension that keeps its own focus chain: Tab walks the switch, then the dimension's controls, then back
   * to the switch.
   */
  private boolean ownChainKey(UiKeyEvent event) {
    if (host == null) {
      return current.key(event);
    }
    boolean tab = event.key() == UiKeys.TAB && !event.control() && event.action() != UiKeyEvent.Action.RELEASE;
    FocusChain focus = host.focus();
    if (focus.current() == switcher) {
      if (tab) {
        focus.blur();
        if (!current.key(event)) {
          focus.focus(switcher, true);
        }
        return true;
      }
      if (focus.key(event)) {
        return true;
      }
      focus.blur();
      return current.key(event);
    }
    if (current.key(event)) {
      return true;
    }
    if (tab) {
      focus.focus(switcher, true);
      return true;
    }
    return false;
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (current.character(codePoint, modifiers)) {
      return true;
    }
    if (codePoint == '[' || codePoint == ']') {
      window.set(window.get().step(codePoint == '[' ? -1 : 1));
      return true;
    }
    return false;
  }

  @Override
  public void index(PaletteSink sink) {
    for (LoadDimension dimension : dimensions) {
      dimension.index(sink);
    }
  }

  @Override
  public int toolsColumns() {
    return LOAD_TOOLS;
  }

  @Override
  public String qa(String command, String[] args) {
    if ("load-state".equals(command)) {
      return "dimension=" + current.id() + " route=" + current.route().format() + " window=" + window.get().id();
    }
    String answer = current.qa(command, args);
    if (answer != null) {
      return answer;
    }
    for (LoadDimension dimension : dimensions) {
      if (dimension != current) {
        answer = dimension.qa(command, args);
        if (answer != null) {
          return answer;
        }
      }
    }
    return null;
  }
}
