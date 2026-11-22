package art.arcane.react.client.screen;

import art.arcane.react.client.Lang;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;

import java.util.List;
import java.util.function.Supplier;

/**
 * A stub place over tabs from before the console redesign: route segment 1 picks the tab, the crumb names it. Deleted
 * at the merge sweep; each lane replaces its stub with the real place.
 */
public abstract class LegacyPlace implements Place {
  private final String id;
  private final Glyph glyph;
  private final LegacyTabs tabs;
  private Route route;
  private List<Crumb> crumbs = List.of();
  private ConsoleTab shownTab;

  protected LegacyPlace(String id, Glyph glyph, List<Supplier<ConsoleTab>> factories) {
    this.id = id;
    this.glyph = glyph;
    this.tabs = new LegacyTabs(factories);
    this.route = Route.of(id);
  }

  /** The old tab id route segment 1 names; {@code segment} is null for the place route. */
  protected abstract String tabFor(String segment);

  /** The route segment that shows old tab {@code tabId}. */
  protected abstract String segmentFor(String tabId);

  protected LegacyTabs tabs() {
    return tabs;
  }

  @Override
  public String id() {
    return id;
  }

  @Override
  public String titleKey() {
    return "react.client.place." + id;
  }

  @Override
  public Glyph glyph() {
    return glyph;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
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
    tabs.show(tabFor(next.segment(1)), next.param(LegacyTabs.ARGUMENT));
    ConsoleTab shown = tabs.selected();
    shownTab = shown;
    if (shown == null) {
      route = Route.of(id);
      crumbs = List.of();
      return;
    }
    route = Route.of(id, segmentFor(shown.id()));
    crumbs = List.of(new Crumb(Lang.get(shown.titleKey()), route));
  }

  @Override
  public Route route() {
    ConsoleTab shown = tabs.selected();
    if (shown != null && shown != shownTab) {
      navigate(Route.of(id, segmentFor(shown.id())));
    }
    return route;
  }

  @Override
  public List<Crumb> crumbs() {
    route();
    return crumbs;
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
