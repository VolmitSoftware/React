package art.arcane.react.client.screen.maps;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.maps.MapEntry;
import art.arcane.react.client.maps.MapView;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.screen.Loading;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiState;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.UiSurfaces;
import art.arcane.react.client.ui.kit.TextField;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The renderer gallery: every server map renderer by category as a live thumbnail; a click opens it large, zoomed in
 * whole physical-pixel steps, with its megamap grid adjustable for renderers that lay out walls.
 */
public final class MapsTab implements ConsoleTab {
  static final int THUMB = 64;
  static final int LABEL = 11;
  static final int GAP = Tokens.GUTTER;
  static final int BAR = Tokens.ROW;
  static final int MAX_ZOOM_STEPS = 8;
  static final int MAX_WALL_TILES = 32;
  static final int SEARCH_W = 180;
  static final long CREATED_MS = 1500L;

  private final MapClient client;
  private final MapThumbnails thumbnails;
  private final Gallery gallery = new Gallery();
  private final List<String> visible = new ArrayList<>();
  private final Layout lastBar = new Layout();
  private int x;
  private int y;
  private int w;
  private int h;
  private int scroll;
  private int layoutRevision = -1;
  private int layoutWidth = -1;
  private int hovered = -1;
  private boolean listingRequested;

  private MapEntry selected;
  private MapView view;
  private int gridW;
  private int gridH;
  private int zoomSteps;
  private double panX;
  private double panY;
  private double dragX = Double.NaN;
  private double dragY;
  private String selectedName = "";
  private String selectedCategory = "";
  private String gridLabel = "";
  private String zoomLabel = "";
  private String backLabel = "";
  private String noneLabel = "";
  private int lastZoomFactor = -1;
  private final TextField search = new TextField("", (String value) -> {
  });
  private final List<MapEntry> filtered = new ArrayList<>();
  private String layoutQuery = "";
  private String pendingRenderer;
  private String createLabel = "";
  private String inventoryLabel = "";
  private String createdLabel = "";
  private int createX;
  private int inventoryX;
  private int createW;
  private int inventoryW;
  private long createdAtMs = Long.MIN_VALUE;

  public MapsTab() {
    this(MapClient.get(), ReactClient::surfaces);
  }

  public MapsTab(MapClient client, Supplier<UiSurfaces> surfaces) {
    this.client = client;
    this.thumbnails = new MapThumbnails(client, surfaces.get());
  }

  @Override
  public String id() {
    return "maps";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.maps";
  }

  @Override
  public Glyph glyph() {
    return Glyph.MAP;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void opened() {
    backLabel = Lang.get("react.client.maps.back");
    noneLabel = Lang.get("react.client.maps.none");
    createLabel = Lang.get("react.client.maps.create");
    inventoryLabel = Lang.get("react.client.maps.to_inventory");
    createdLabel = Lang.get("react.client.maps.created");
    search.placeholder(Lang.get("react.client.maps.search"));
    search.maxLength(64);
    listingRequested = false;
  }

  @Override
  public void closed() {
    closeDetail();
    thumbnails.pause();
  }

  @Override
  public void dispose() {
    thumbnails.close();
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    this.x = x;
    this.y = y;
    this.w = w;
    this.h = h;
  }

  @Override
  public void focus(String argument) {
    if (argument != null && !select(argument)) {
      pendingRenderer = argument;
    }
  }

  /** Shows {@code rendererId} large, as the gallery does on a click; false when the listing has no such renderer. */
  public boolean select(String rendererId) {
    for (Gallery.Cell cell : gallery.cells) {
      if (cell.entry.id().equals(rendererId)) {
        openDetail(cell.entry);
        return true;
      }
    }
    for (MapEntry entry : client.listing()) {
      if (entry.id().equals(rendererId)) {
        openDetail(entry);
        return true;
      }
    }
    return false;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (selected != null) {
      renderDetail(draw, context);
    } else {
      renderGallery(draw, context);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (selected != null) {
      return detailMouse(event);
    }
    if (event.action() == UiMouseEvent.Action.PRESS) {
      search.focused(search.contains(event.x(), event.y()));
    }
    if (search.mouse(event)) {
      return true;
    }
    int index = cellAt(event.x(), event.y());
    if (event.action() == UiMouseEvent.Action.MOVE) {
      hovered = index;
      return false;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && event.button() == UiKeys.MOUSE_LEFT && index >= 0) {
      openDetail(gallery.cells.get(index).entry);
      return true;
    }
    return false;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (!inside(mouseX, mouseY)) {
      return false;
    }
    if (selected != null) {
      zoom(amount > 0 ? 1 : -1);
      return true;
    }
    scroll = clampScroll(scroll - (int) Math.round(amount * (THUMB + LABEL + GAP) / 2.0));
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (selected == null && search.focused()) {
      if (event.action() != UiKeyEvent.Action.RELEASE && event.key() == UiKeys.ESCAPE) {
        search.focused(false);
        return true;
      }
      return search.key(event);
    }
    if (selected == null || event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.ESCAPE:
      case UiKeys.BACKSPACE:
        closeDetail();
        return true;
      case UiKeys.UP:
        zoom(1);
        return true;
      case UiKeys.DOWN:
        zoom(-1);
        return true;
      default:
        return false;
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (selected != null) {
      return false;
    }
    if (!search.focused() && !Character.isWhitespace(codePoint)) {
      search.focused(true);
    }
    return search.focused() && search.character(codePoint, modifiers);
  }

  private void renderGallery(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    if (client.ready() != listingRequested) {
      listingRequested = client.ready();
      if (listingRequested) {
        client.requestListing();
      }
    }
    search.bounds(x, y, Math.min(w, SEARCH_W), Tokens.ROW);
    search.render(draw, context);
    String query = search.value().trim().toLowerCase(Locale.ROOT);
    if (layoutRevision != client.listingRevision() || layoutWidth != w || !query.equals(layoutQuery)) {
      filter(client.listing(), query);
      gallery.layout(draw, filtered, w);
      layoutRevision = client.listingRevision();
      layoutWidth = w;
      layoutQuery = query;
      scroll = clampScroll(scroll);
      if (pendingRenderer != null && select(pendingRenderer)) {
        pendingRenderer = null;
        return;
      }
    }
    if (gallery.cells.isEmpty()) {
      if (client.ready() && client.listingRevision() > 0) {
        draw.text(noneLabel, x, y + BAR, theme.sub(), UiFont.CAPTION);
      }
      return;
    }
    int areaY = y + BAR;
    draw.pushScissor(x, areaY, x + w, y + h);
    for (Gallery.Header header : gallery.headers) {
      int top = areaY + header.y - scroll;
      if (top + Tokens.ROW < areaY || top > y + h) {
        continue;
      }
      draw.text(header.text, x, top + 2, theme.sub(), UiFont.CAPTION, true);
      context.skin().divider(draw, x + header.width + Tokens.PAD, x + w, top + Tokens.ROW / 2, theme);
    }
    visible.clear();
    for (int index = 0; index < gallery.cells.size(); index++) {
      Gallery.Cell cell = gallery.cells.get(index);
      int left = x + cell.x;
      int top = areaY + cell.y - scroll;
      if (top + THUMB + LABEL < areaY || top > y + h) {
        continue;
      }
      visible.add(cell.entry.id());
      context.skin().tile(draw, left, top, THUMB, THUMB, theme, 0);
      UiSurface picture = thumbnails.surface(cell.entry.id());
      if (picture != null) {
        draw.blit(picture, left, top, THUMB, THUMB, 1.0F);
      } else {
        Loading.pulse(draw, left, top + THUMB / 2, THUMB, theme, context.nowMs());
      }
      if (index == hovered) {
        outline(draw, left, top, THUMB, THUMB, theme.line());
      }
      draw.text(cell.label, left, top + THUMB + 2, index == hovered ? theme.text() : theme.sub(), UiFont.CAPTION);
    }
    draw.popScissor();
    thumbnails.update(visible, spareHandles(), context.nowMs());
  }

  private void renderDetail(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    Layout bar = detailBar(draw);
    bar.backHover = context.mouseY() >= y && context.mouseY() < y + Tokens.ROW && context.mouseX() >= bar.backX
        && context.mouseX() < bar.backX + bar.backW;
    context.skin().button(draw, bar.backX, y, bar.backW, Tokens.ROW, theme, backLabel, Glyph.BACK,
        bar.backHover ? UiState.HOVER : UiState.IDLE);
    int textX = bar.backX + bar.backW + Tokens.PAD;
    draw.text(selectedName, textX, y + 1, theme.text(), UiFont.BODY, true);
    int categoryX = textX + draw.textWidth(selectedName, UiFont.BODY, true) + Tokens.PAD;
    draw.text(selectedCategory, categoryX, y + 3, theme.sub(), UiFont.CAPTION);
    if (wall()) {
      context.skin().button(draw, bar.minusX, y, Tokens.ROW, Tokens.ROW, theme, "", Glyph.MINUS, UiState.IDLE);
      draw.text(gridLabel, bar.gridX, y + 3, theme.text(), UiFont.CAPTION, true);
      context.skin().button(draw, bar.plusX, y, Tokens.ROW, Tokens.ROW, theme, "", Glyph.PLUS, UiState.IDLE);
    }
    draw.text(zoomLabel, bar.zoomX, y + 3, theme.sub(), UiFont.CAPTION);

    int bodyY = y + BAR;
    int bodyH = Math.max(0, h - 2 * BAR);
    renderCreate(draw, context, y + h - Tokens.ROW);
    context.skin().tile(draw, x, bodyY, w, bodyH, theme, 0);
    MapView current = view;
    UiSurface surface = current == null ? null : current.surface();
    if (surface == null) {
      if (current != null && current.closed() && !current.closedReason().isEmpty()) {
        String reason = closedLabel(current.closedReason());
        draw.text(reason, x + (w - draw.textWidth(reason, UiFont.CAPTION)) / 2, bodyY + bodyH / 2 - 4, Tokens.WARN,
            UiFont.CAPTION);
      } else {
        Loading.pulse(draw, x, bodyY, w, theme, context.nowMs());
      }
      return;
    }
    double gui = Math.max(0.0001, draw.guiScale());
    int factor = zoomFactor(surface.pixelWidth(), surface.pixelHeight(), w, bodyH, gui, zoomSteps);
    if (factor != lastZoomFactor) {
      lastZoomFactor = factor;
      zoomLabel = factor > 0 ? factor + "×" : "1/" + (-factor) + "×";
    }
    double unit = factor > 0 ? factor / gui : 1.0 / ((-factor) * gui);
    double drawnW = surface.pixelWidth() * unit;
    double drawnH = surface.pixelHeight() * unit;
    panX = clampPan(panX, drawnW, w);
    panY = clampPan(panY, drawnH, bodyH);
    double left = x + (drawnW <= w ? (w - drawnW) / 2.0 : -panX);
    double top = bodyY + (drawnH <= bodyH ? (bodyH - drawnH) / 2.0 : -panY);
    left = Math.round(left * gui) / gui;
    top = Math.round(top * gui) / gui;
    draw.pushScissor(x, bodyY, x + w, bodyY + bodyH);
    draw.pushPose();
    draw.translate((float) left, (float) top);
    draw.scale((float) unit);
    draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), 1.0F);
    draw.popPose();
    draw.popScissor();
  }

  private boolean detailMouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.RELEASE) {
      dragX = Double.NaN;
      return false;
    }
    if (event.action() == UiMouseEvent.Action.DRAG && !Double.isNaN(dragX)) {
      panX -= event.x() - dragX;
      panY -= event.y() - dragY;
      dragX = event.x();
      dragY = event.y();
      return true;
    }
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    Layout bar = lastBar;
    if (event.y() >= y + h - Tokens.ROW && event.y() < y + h) {
      if (event.x() >= createX && event.x() < createX + createW) {
        create(false);
        return true;
      }
      if (event.x() >= inventoryX && event.x() < inventoryX + inventoryW) {
        create(true);
        return true;
      }
    }
    if (event.y() >= y && event.y() < y + Tokens.ROW) {
      if (event.x() >= bar.backX && event.x() < bar.backX + bar.backW) {
        closeDetail();
        return true;
      }
      if (wall() && event.x() >= bar.minusX && event.x() < bar.minusX + Tokens.ROW) {
        regrid(-1);
        return true;
      }
      if (wall() && event.x() >= bar.plusX && event.x() < bar.plusX + Tokens.ROW) {
        regrid(1);
        return true;
      }
    }
    if (event.y() >= y + BAR && inside(event.x(), event.y())) {
      dragX = event.x();
      dragY = event.y();
      return true;
    }
    return false;
  }

  private void renderCreate(UiDraw draw, RenderContext context, int top) {
    Theme theme = context.theme();
    createW = draw.textWidth(createLabel, UiFont.CAPTION, true) + Tokens.ROW + Tokens.PAD;
    inventoryW = draw.textWidth(inventoryLabel, UiFont.CAPTION, true) + Tokens.ROW + Tokens.PAD;
    inventoryX = x + w - inventoryW;
    createX = inventoryX - Tokens.GRID - createW;
    int mx = context.mouseX();
    int my = context.mouseY();
    boolean row = my >= top && my < top + Tokens.ROW;
    context.skin().button(draw, createX, top, createW, Tokens.ROW, theme, createLabel, Glyph.MAP,
        row && mx >= createX && mx < createX + createW ? UiState.HOVER : UiState.IDLE, 0.0F, true);
    context.skin().button(draw, inventoryX, top, inventoryW, Tokens.ROW, theme, inventoryLabel, Glyph.PLUS,
        row && mx >= inventoryX && mx < inventoryX + inventoryW ? UiState.HOVER : UiState.IDLE);
    if (context.nowMs() - createdAtMs < CREATED_MS) {
      int labelW = draw.textWidth(createdLabel, UiFont.CAPTION);
      draw.text(createdLabel, createX - Tokens.PAD - labelW, Chrome.middle(draw, top, Tokens.ROW, UiFont.CAPTION),
          Tokens.GOOD, UiFont.CAPTION);
    }
  }

  private void create(boolean inventory) {
    if (selected != null && client.create(selected.id(), gridW, gridH, inventory)) {
      createdAtMs = Motion.now();
    }
  }

  private void filter(List<MapEntry> entries, String query) {
    filtered.clear();
    for (MapEntry entry : entries) {
      if (query.isEmpty() || entry.name().toLowerCase(Locale.ROOT).contains(query)
          || entry.id().toLowerCase(Locale.ROOT).contains(query)
          || entry.category().toLowerCase(Locale.ROOT).contains(query)) {
        filtered.add(entry);
      }
    }
  }

  private Layout detailBar(UiDraw draw) {
    Layout bar = lastBar;
    bar.backX = x;
    bar.backW = draw.textWidth(backLabel, UiFont.CAPTION) + Tokens.ROW + Tokens.PAD;
    bar.zoomX = x + w - draw.textWidth("1/8×", UiFont.CAPTION);
    bar.plusX = bar.zoomX - Tokens.PAD - Tokens.ROW;
    bar.gridX = bar.plusX - Tokens.GRID - draw.textWidth("8×8", UiFont.CAPTION, true);
    bar.minusX = bar.gridX - Tokens.GRID - Tokens.ROW;
    return bar;
  }

  private void openDetail(MapEntry entry) {
    thumbnails.pause();
    selected = entry;
    selectedName = entry.name();
    selectedCategory = entry.category().toUpperCase(Locale.ROOT);
    gridW = entry.gridW();
    gridH = entry.gridH();
    zoomSteps = 0;
    panX = 0;
    panY = 0;
    lastZoomFactor = Integer.MIN_VALUE;
    reopen();
  }

  private void closeDetail() {
    if (view != null) {
      view.close();
      view = null;
    }
    selected = null;
    dragX = Double.NaN;
  }

  private void reopen() {
    if (view != null) {
      view.close();
    }
    view = client.openView(selected.id(), gridW, gridH);
    gridLabel = gridW + "×" + gridH;
    createLabel = gridW * gridH > 1 ? Lang.get("react.client.maps.create_wall", gridW, gridH)
        : Lang.get("react.client.maps.create");
  }

  private boolean wall() {
    return selected != null && (selected.maxGridW() > 1 || selected.maxGridH() > 1);
  }

  private void regrid(int delta) {
    int nextW = Math.max(1, Math.min(selected.maxGridW(), gridW + delta));
    int nextH = Math.max(1, Math.min(selected.maxGridH(), gridH + delta));
    if (nextW * nextH > MAX_WALL_TILES || (nextW == gridW && nextH == gridH)) {
      return;
    }
    gridW = nextW;
    gridH = nextH;
    zoomSteps = 0;
    reopen();
  }

  private void zoom(int delta) {
    zoomSteps = Math.max(-MAX_ZOOM_STEPS, Math.min(MAX_ZOOM_STEPS, zoomSteps + delta));
  }

  /**
   * Physical pixels per map pixel: the largest whole multiple that fits the area, moved by the zoom steps; a negative
   * factor divides instead.
   */
  static int zoomFactor(int pixelW, int pixelH, int areaW, int areaH, double gui, int steps) {
    double fit = Math.min(areaW * gui / pixelW, areaH * gui / pixelH);
    int level = (fit >= 1.0 ? (int) Math.floor(fit) : 2 - (int) Math.ceil(1.0 / fit)) + steps;
    return level >= 1 ? level : -(2 - Math.max(-MAX_ZOOM_STEPS, level));
  }

  private int spareHandles() {
    int held = client.openCount() - thumbnails.liveCount();
    return Math.max(0, MapClient.MAX_HANDLES - 1 - held - thumbnails.liveCount());
  }

  private int cellAt(double px, double py) {
    if (!inside(px, py)) {
      return -1;
    }
    for (int index = 0; index < gallery.cells.size(); index++) {
      Gallery.Cell cell = gallery.cells.get(index);
      int left = x + cell.x;
      int top = y + BAR + cell.y - scroll;
      if (px >= left && px < left + THUMB && py >= top && py < top + THUMB + LABEL) {
        return index;
      }
    }
    return -1;
  }

  private boolean inside(double px, double py) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }

  private int clampScroll(int value) {
    return Math.max(0, Math.min(Math.max(0, gallery.height - (h - BAR)), value));
  }

  private static double clampPan(double pan, double drawn, int area) {
    return drawn <= area ? 0.0 : Math.max(0.0, Math.min(drawn - area, pan));
  }

  private static void outline(UiDraw draw, int left, int top, int width, int height, int argb) {
    draw.hairlineH(left, left + width, top, argb);
    draw.hairlineH(left, left + width, top + height - 1, argb);
    draw.hairlineV(left, top, top + height, argb);
    draw.hairlineV(left + width - 1, top, top + height, argb);
  }

  private static String closedLabel(String reason) {
    return Lang.get("react.client.maps.closed." + reason);
  }

  private static final class Layout {
    private int backX;
    private int backW;
    private int minusX;
    private int gridX;
    private int plusX;
    private int zoomX;
    private boolean backHover;
  }

  /** Category headers and thumbnail cells in content coordinates, rebuilt when the listing or width changes. */
  private static final class Gallery {
    private final List<Cell> cells = new ArrayList<>();
    private final List<Header> headers = new ArrayList<>();
    private int height;

    private void layout(UiDraw draw, List<MapEntry> entries, int width) {
      cells.clear();
      headers.clear();
      int columns = Math.max(1, (width + GAP) / (THUMB + GAP));
      int top = 0;
      int column = 0;
      String category = null;
      for (MapEntry entry : entries) {
        if (!entry.category().equals(category)) {
          if (column > 0) {
            top += THUMB + LABEL + GAP;
            column = 0;
          }
          category = entry.category();
          String text = category.toUpperCase(Locale.ROOT);
          headers.add(new Header(text, top, draw.textWidth(text, UiFont.CAPTION, true)));
          top += Tokens.ROW;
        }
        cells.add(new Cell(entry, column * (THUMB + GAP), top, fit(draw, entry.name(), THUMB)));
        column++;
        if (column == columns) {
          column = 0;
          top += THUMB + LABEL + GAP;
        }
      }
      height = column > 0 ? top + THUMB + LABEL : top;
    }

    private static String fit(UiDraw draw, String text, int width) {
      if (draw.textWidth(text, UiFont.CAPTION) <= width) {
        return text;
      }
      String ellipsis = "…";
      int end = text.length();
      while (end > 1 && draw.textWidth(text.substring(0, end) + ellipsis, UiFont.CAPTION) > width) {
        end--;
      }
      return text.substring(0, end).stripTrailing() + ellipsis;
    }

    private record Cell(MapEntry entry, int x, int y, String label) {
    }

    private record Header(String text, int y, int width) {
    }
  }
}
