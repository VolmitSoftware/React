package art.arcane.react.client.screen.maps;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.hud.MapProjectionChart;
import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.maps.MapEntry;
import art.arcane.react.client.maps.MapPick;
import art.arcane.react.client.maps.MapPin;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.MapPickRequest;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.Place;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.UiSurfaces;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Fade;
import art.arcane.react.client.ui.kit.FootStrip;
import art.arcane.react.client.ui.kit.Pane;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.Skeleton;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * MAPS: the server's renderers by category as live thumbnails, one opened large with labelled wall and zoom steppers,
 * map items on request, and the pick mode a HUD map widget opens through {@link MapPickRequest}.
 * Routes: {@code maps}, {@code maps/<category>}, {@code maps/<category>/<renderer>}, {@code maps?renderer=<id>},
 * {@code maps?pick=1}.
 */
public final class MapsPlace implements Place {
  static final String ID = "maps";
  static final String ALL = "all";
  static final int KEY_P = 80;
  private static final String WALL_SAMPLE = "8 x 8";
  private static final String ZOOM_SAMPLE = "x1/10";
  private static final Columns.Split SPLIT = Columns.Split.NAV_STAGE;
  private static final int COUNT_W = Reserve.digits(4, UiFont.CAPTION);
  private static final int CHECK = 10;

  private final MapClient client;
  private final MapThumbnails thumbnails;
  private final MapGallery gallery = new MapGallery();
  private final MapLarge large;
  private final Pane nav = new Pane(PaneRole.NAV, false);
  private final Pane stage = new Pane(PaneRole.STAGE, false);
  private final ScrollArea navScroll = new ScrollArea();
  private final ScrollArea galleryScroll = new ScrollArea();
  private final FootStrip foot = new FootStrip();
  private final TextFit navFit = new TextFit();
  private final TextFit headFit = new TextFit();
  private final List<String> visible = new ArrayList<>();
  private final List<String> categories = new ArrayList<>();
  private final List<String> navLabels = new ArrayList<>();
  private final List<String> navCounts = new ArrayList<>();
  private final List<Fade> navHover = new ArrayList<>();
  private final List<MapEntry> filtered = new ArrayList<>();
  private final List<Crumb> crumbs = new ArrayList<>();

  private final String allLabel;
  private final String categoriesLabel;
  private final String pickLabel;
  private final String noneLabel;
  private final String unavailableLabel;
  private final String liveLabel;
  private final String loadingLabel;
  private final String sentLabel;
  private final String pinRefusal;
  private final String noSelection;
  private final String wallCaption;
  private final String zoomCaption;
  private final Button getMap;
  private final Button toInventory;
  private final Button pin;
  private final Button use;
  private final Button wallMinus;
  private final Button wallPlus;
  private final Button zoomMinus;
  private final Button zoomPlus;

  private PlaceHost host;
  private Columns columns;
  private int toolsX;
  private int toolsY;
  private int toolsW;
  private int toolsH;
  private boolean captions;
  private int wallCaptionX;
  private int wallCellX;
  private int zoomCaptionX;
  private int zoomCellX;
  private int galleryX;
  private int galleryY;
  private int galleryW;
  private int galleryH;

  private int listingSeen = -1;
  private int requestedAt = Integer.MIN_VALUE;
  private boolean wasReady;
  private String category = "";
  private String pendingSlug;
  private String pendingRenderer;
  private int layoutRevision = -1;
  private int layoutWidth = -1;
  private String layoutCategory;
  private Style layoutStyle;
  private int hovered = -1;
  private int cursor = -1;
  private int navCursor;
  private boolean navFocus;
  private boolean keyed;
  private String scrollKey;
  private int restoreTo = -1;

  private double dragX = Double.NaN;
  private double dragY;

  private MapPickRequest picking;
  private String pickedId;
  private Route route = Route.of(ID);

  private final String[] facts = new String[5];
  private final TextFit factFit = new TextFit();
  private MapEntry factsEntry;
  private int factsKey = Integer.MIN_VALUE;
  private boolean factsLarge;

  public MapsPlace() {
    this(MapClient.get(), ReactClient::surfaces);
  }

  public MapsPlace(MapClient client, Supplier<UiSurfaces> surfaces) {
    this.client = client;
    this.thumbnails = new MapThumbnails(client, surfaces.get());
    this.large = new MapLarge(client);
    allLabel = Lang.get("react.client.maps.all");
    categoriesLabel = Lang.get("react.client.maps.categories");
    pickLabel = Lang.get("react.client.maps.pick").toUpperCase(Locale.ROOT);
    noneLabel = Lang.get("react.client.maps.none");
    unavailableLabel = Lang.get("react.client.maps.closed.unavailable");
    liveLabel = Lang.get("react.client.maps.state.live");
    loadingLabel = Lang.get("react.client.maps.state.loading");
    sentLabel = Lang.get("react.client.maps.created");
    pinRefusal = Lang.get("react.client.maps.pin_refused");
    noSelection = Lang.get("react.client.maps.no_selection");
    wallCaption = Lang.get("react.client.maps.wall").toUpperCase(Locale.ROOT);
    zoomCaption = Lang.get("react.client.maps.zoom").toUpperCase(Locale.ROOT);
    getMap = new Button(Lang.get("react.client.maps.create"), Glyph.MAP, () -> create(false));
    toInventory = new Button(Lang.get("react.client.maps.to_inventory"), Glyph.PLUS, () -> create(true));
    pin = new Button(Lang.get("react.client.maps.pin"), Glyph.PIN, this::pinOpen);
    use = new Button(Lang.get("react.client.maps.use"), Glyph.CHECK, this::confirm);
    use.weight(ButtonWeight.PRIMARY);
    wallMinus = new Button("", Glyph.MINUS, () -> large.regrid(-1));
    wallPlus = new Button("", Glyph.PLUS, () -> large.regrid(1));
    zoomMinus = new Button("", Glyph.MINUS, () -> large.zoom(-1));
    zoomPlus = new Button("", Glyph.PLUS, () -> large.zoom(1));
    nav.title(categoriesLabel);
  }

  /** Registers the {@code maps} and {@code map-pick} checks on the QA bridge. */
  public static void install() {
    Qa.register("maps", (String[] args) -> bridge("maps", args));
    Qa.register("map-pick", (String[] args) -> bridge("map-pick", args));
  }

  private static QaTask bridge(String command, String[] args) {
    UiScreen screen = Qa.screen();
    if (screen instanceof ConsoleScreen console && console.current() instanceof MapsPlace maps) {
      Qa.log(maps.qa(command, args));
    } else {
      Qa.log("FAIL " + command + " " + String.join(" ", args) + ": maps not open");
    }
    return QaTask.DONE;
  }

  @Override
  public String id() {
    return ID;
  }

  @Override
  public String titleKey() {
    return "react.client.place.maps";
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
  public void attach(PlaceHost value) {
    host = value;
  }

  @Override
  public void opened() {
    wasReady = false;
  }

  @Override
  public void closed() {
    rememberScroll();
    closeLarge();
    thumbnails.pause();
  }

  @Override
  public void dispose() {
    closeLarge();
    thumbnails.close();
  }

  @Override
  public void navigate(Route next) {
    MapPickRequest request = "1".equals(next.param("pick")) ? MapPickRequest.take() : null;
    if (request != null) {
      picking = request;
      pickedId = request.current() == null || request.current().isEmpty() ? null : request.current();
      if (pickedId != null && next.param("renderer") == null && next.depth() < 2) {
        pendingRenderer = null;
        pendingSlug = null;
        MapEntry current = find(pickedId);
        if (current != null) {
          category = current.category();
        } else {
          pendingSlug = "#" + pickedId;
        }
      }
    }
    String renderer = next.param("renderer");
    if (renderer == null) {
      renderer = next.segment(2);
    }
    String slug = next.segment(1);
    rememberScroll();
    if (slug != null) {
      String name = categoryBySlug(slug);
      if (name != null) {
        category = name;
        pendingSlug = null;
      } else if (client.listing().isEmpty()) {
        pendingSlug = slug;
      } else {
        category = "";
      }
    } else if (request == null) {
      category = "";
    }
    if (renderer != null) {
      MapEntry entry = find(renderer);
      if (entry != null) {
        if (slug == null) {
          category = entry.category();
        }
        openLarge(entry);
      } else {
        pendingRenderer = renderer;
        closeLarge();
      }
    } else {
      pendingRenderer = null;
      closeLarge();
    }
    cursor = -1;
    rebuildRoute(slug != null);
    restoreScroll();
    relayout();
  }

  @Override
  public Route route() {
    return route;
  }

  @Override
  public List<Crumb> crumbs() {
    return crumbs;
  }

  @Override
  public void layout(Columns value, int x, int y, int w, int h) {
    columns = value;
    toolsX = x;
    toolsY = y;
    toolsW = w;
    toolsH = h;
    relayout();
  }

  private void relayout() {
    if (columns == null) {
      return;
    }
    columns.depth(route.depth() >= 2 || large.entry() != null ? 1 : 0);
    columns.place(nav, SPLIT, 0);
    columns.place(stage, SPLIT, 1);
    navScroll.bounds(nav.bodyX(), nav.bodyY(), nav.bodyW(), nav.bodyH());
    int footY = stage.y() + stage.h() - (large.entry() != null || picking != null ? Tokens.ROW_CONTROL : 0);
    int stripH = columns.width() == Columns.Width.COMPACT ? 2 * Tokens.ROW_FACT : FootStrip.HEIGHT;
    foot.bounds(stage.x(), footY - stripH, stage.w(), stripH);
    galleryX = stage.bodyX();
    galleryY = stage.bodyY() + Tokens.GRID;
    galleryW = stage.bodyW();
    galleryH = Math.max(0, foot.y() - Tokens.GRID - galleryY);
    galleryScroll.bounds(galleryX, galleryY, galleryW, galleryH);
    int buttonY = footY + (Tokens.ROW_CONTROL - Tokens.ROW) / 2;
    int right = stage.x() + stage.w();
    right = place(pin, right, buttonY);
    right = place(toInventory, right - Tokens.GRID, buttonY);
    place(getMap, right - Tokens.GRID, buttonY);
    place(use, stage.x() + stage.w(), buttonY);
    int cellZoom = Reserve.text(ZOOM_SAMPLE, UiFont.BODY);
    int cellWall = Reserve.text(WALL_SAMPLE, UiFont.BODY);
    int wallCaptionW = Reserve.text(wallCaption, UiFont.CAPTION) + Tokens.GRID;
    int zoomCaptionW = Reserve.text(zoomCaption, UiFont.CAPTION) + Tokens.GRID;
    int bare = 4 * Tokens.TARGET + cellZoom + cellWall + Tokens.PAD;
    captions = bare + wallCaptionW + zoomCaptionW + Tokens.PAD <= toolsW;
    int stepY = toolsY + (toolsH - Tokens.TARGET) / 2;
    int cursorX = toolsX + toolsW;
    cursorX -= Tokens.TARGET;
    zoomPlus.bounds(cursorX, stepY, Tokens.TARGET, Tokens.TARGET);
    cursorX -= cellZoom;
    zoomCellX = cursorX;
    cursorX -= Tokens.TARGET;
    zoomMinus.bounds(cursorX, stepY, Tokens.TARGET, Tokens.TARGET);
    if (captions) {
      cursorX -= zoomCaptionW;
      zoomCaptionX = cursorX;
    }
    cursorX -= (captions ? Tokens.PAD * 2 : Tokens.PAD) + Tokens.TARGET;
    wallPlus.bounds(cursorX, stepY, Tokens.TARGET, Tokens.TARGET);
    cursorX -= cellWall;
    wallCellX = cursorX;
    cursorX -= Tokens.TARGET;
    wallMinus.bounds(cursorX, stepY, Tokens.TARGET, Tokens.TARGET);
    if (captions) {
      cursorX -= wallCaptionW;
      wallCaptionX = cursorX;
    }
    layoutWidth = -1;
  }

  private static int place(Button button, int right, int y) {
    int width = Reserve.text(button.label(), UiFont.BODY) + 2 * Tokens.PAD + 12;
    button.bounds(right - width, y, width, Tokens.ROW);
    return right - width;
  }

  /** The components whose bounds are fixed by the layout, for the parity check. */
  List<Component> components() {
    return List.of(nav, stage, navScroll, galleryScroll, foot, getMap, toInventory, pin, use, wallMinus, wallPlus,
        zoomMinus, zoomPlus);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    syncListing(draw, context.style());
    if (nav.w() > 0) {
      renderNav(draw, context, theme);
    }
    if (stage.w() <= 0) {
      return;
    }
    stage.render(draw, context);
    if (large.entry() != null) {
      renderLarge(draw, context, theme);
    } else {
      renderGallery(draw, context, theme);
    }
    refreshFacts();
    foot.render(draw, context);
    renderFacts(draw, context, theme);
    renderActions(draw, context, theme);
  }

  private void syncListing(UiDraw draw, Style style) {
    boolean ready = client.ready();
    if (ready && (!wasReady || requestedAt == Integer.MIN_VALUE)) {
      requestedAt = client.listingRevision();
      client.requestListing();
    }
    wasReady = ready;
    if (client.listingRevision() != listingSeen) {
      listingSeen = client.listingRevision();
      rebuildCategories();
      resolvePending();
    }
    if (large.entry() == null && (layoutRevision != listingSeen || layoutWidth != galleryW
        || !category.equals(layoutCategory)
        || layoutStyle != style)) {
      filtered.clear();
      for (MapEntry entry : client.listing()) {
        if (category.isEmpty() || entry.category().equals(category)) {
          filtered.add(entry);
        }
      }
      gallery.layout(draw, filtered, galleryW - ScrollArea.BAR_W - Tokens.GRID, category.isEmpty()
          && categories.size() > 1);
      galleryScroll.contentHeight(gallery.height);
      if (restoreTo >= 0) {
        galleryScroll.scrollTo(restoreTo);
        restoreTo = -1;
      }
      layoutRevision = listingSeen;
      layoutWidth = galleryW;
      layoutCategory = category;
      layoutStyle = style;
      stage.title(category.isEmpty() ? allLabel : category);
      stage.meta(arrived() ? Integer.toString(filtered.size()) : "");
      if (pickedId != null && cursor < 0) {
        int at = gallery.indexOf(pickedId);
        if (at >= 0) {
          MapGallery.Cell cell = gallery.cells.get(at);
          galleryScroll.reveal(cell.y, cell.y + MapGallery.PITCH_Y);
        }
      }
    }
  }

  private void rebuildCategories() {
    categories.clear();
    List<Integer> counts = new ArrayList<>();
    for (MapEntry entry : client.listing()) {
      int at = categories.indexOf(entry.category());
      if (at < 0) {
        categories.add(entry.category());
        counts.add(1);
      } else {
        counts.set(at, counts.get(at) + 1);
      }
    }
    navLabels.clear();
    navCounts.clear();
    if (!arrived()) {
      nav.meta("");
      navScroll.contentHeight(0);
      return;
    }
    navLabels.add(allLabel);
    navCounts.add(Integer.toString(client.listing().size()));
    for (int index = 0; index < categories.size(); index++) {
      navLabels.add(categories.get(index));
      navCounts.add(Integer.toString(counts.get(index)));
    }
    while (navHover.size() < navLabels.size()) {
      navHover.add(new Fade(Tokens.HOVER_MS));
    }
    nav.meta(Integer.toString(categories.size()));
    navScroll.contentHeight(navLabels.size() * Tokens.ROW);
    if (!category.isEmpty() && !categories.contains(category) && pendingSlug == null) {
      category = "";
    }
  }

  private void resolvePending() {
    if (client.listing().isEmpty()) {
      return;
    }
    if (pendingSlug != null) {
      String name = pendingSlug.startsWith("#") ? categoryOf(pendingSlug.substring(1)) : categoryBySlug(pendingSlug);
      category = name == null ? "" : name;
      pendingSlug = null;
    }
    if (pendingRenderer != null) {
      MapEntry entry = find(pendingRenderer);
      pendingRenderer = null;
      if (entry != null) {
        category = entry.category();
        openLarge(entry);
      }
    }
    rebuildRoute(route.depth() >= 2);
    relayout();
  }

  private void renderNav(UiDraw draw, RenderContext context, Theme theme) {
    nav.render(draw, context);
    if (navLabels.isEmpty()) {
      if (client.ready() && !arrived()) {
        Skeleton.rows(draw, nav.bodyX(), nav.bodyY(), nav.bodyW(), Math.min(nav.bodyH(), Tokens.ROW * 8), Tokens.ROW,
            theme);
      }
      return;
    }
    navScroll.begin(draw);
    int rowW = navScroll.contentWidth();
    int mouseRow = navScroll.contains(context.mouseX(), context.mouseY())
        ? (context.mouseY() - navScroll.y() + navScroll.offset()) / Tokens.ROW : -1;
    for (int row = 0; row < navLabels.size(); row++) {
      int top = row * Tokens.ROW;
      boolean picked = row == 0 ? category.isEmpty() : categories.get(row - 1).equals(category);
      float lift = navHover.get(row).update(context.nowMs(), row == mouseRow);
      if (!navScroll.visible(top, top + Tokens.ROW)) {
        continue;
      }
      context.skin().row(draw, 0, top, rowW, Tokens.ROW, theme, lift, picked ? 1.0F : 0.0F, RowState.NORMAL);
      String label = navFit.fit(draw, row, navLabels.get(row), rowW - COUNT_W - 3 * Tokens.GRID, UiFont.BODY, picked);
      int textY = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
      draw.text(label, Tokens.GRID, textY, picked ? theme.text() : theme.sub(), UiFont.BODY, picked);
      String count = navCounts.get(row);
      draw.text(count, rowW - Tokens.GRID - draw.textWidth(count, UiFont.CAPTION),
          Chrome.middle(draw, top, Tokens.ROW, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
      if (navFocus && keyed && row == navCursor) {
        context.skin().focus(draw, 0, top, rowW, Tokens.ROW, theme);
      }
    }
    navScroll.end(draw);
    navScroll.render(draw, context);
  }

  private void renderGallery(UiDraw draw, RenderContext context, Theme theme) {
    if (!client.ready()) {
      hovered = -1;
      message(draw, unavailableLabel, theme);
      return;
    }
    if (!arrived()) {
      hovered = -1;
      Skeleton.sweep(draw, stage.x(), stage.y() + Tokens.PANE_HEAD - 1, stage.w(), theme, context.nowMs());
      skeletonTiles(draw, theme);
      return;
    }
    if (gallery.cells.isEmpty()) {
      hovered = -1;
      message(draw, noneLabel, theme);
      return;
    }
    hovered = galleryScroll.contains(context.mouseX(), context.mouseY())
        ? gallery.at(context.mouseX() - galleryX, context.mouseY() - galleryY + galleryScroll.offset()) : -1;
    boolean loading = false;
    visible.clear();
    galleryScroll.begin(draw);
    int lineH = draw.lineHeight(UiFont.CAPTION);
    for (MapGallery.Head head : gallery.heads) {
      if (!galleryScroll.visible(head.y, head.y + MapGallery.HEAD)) {
        continue;
      }
      String text = headFit.fit(draw, head.y, head.text, galleryW / 2, UiFont.CAPTION, true);
      int textW = draw.textWidth(text, UiFont.CAPTION, true);
      draw.text(text, 0, head.y + (MapGallery.HEAD - lineH) / 2, theme.sub(), UiFont.CAPTION, true);
      context.skin().divider(draw, textW + Tokens.PAD, head.y + MapGallery.HEAD / 2,
          galleryW - ScrollArea.BAR_W - Tokens.GRID, head.y + MapGallery.HEAD / 2, theme);
    }
    for (int index = 0; index < gallery.cells.size(); index++) {
      MapGallery.Cell cell = gallery.cells.get(index);
      if (!galleryScroll.visible(cell.y, cell.y + MapGallery.PLATE + MapGallery.LABEL)) {
        continue;
      }
      visible.add(cell.entry.id());
      MapLarge.plate(draw, cell.x, cell.y, MapGallery.PLATE, MapGallery.PLATE, theme);
      UiSurface picture = thumbnails.surface(cell.entry.id());
      MapProjectionChart chart = thumbnails.chart(cell.entry.id());
      int thumbX = cell.x + MapGallery.INSET;
      int thumbY = cell.y + MapGallery.INSET;
      if (chart != null) {
        chart.preview(draw, theme, thumbX, thumbY, MapGallery.THUMB);
      } else if (picture != null) {
        draw.blit(picture, thumbX, thumbY, MapGallery.THUMB, MapGallery.THUMB, 1.0F);
      } else {
        loading = true;
        draw.fill(thumbX, thumbY, thumbX + MapGallery.THUMB, thumbY + MapGallery.THUMB, theme.faint());
      }
      boolean current = cell.entry.id().equals(pickedId);
      boolean over = index == hovered;
      if (current) {
        Chrome.outline(draw, cell.x, cell.y, MapGallery.PLATE, MapGallery.PLATE, theme.line());
        Chrome.outline(draw, cell.x + 1, cell.y + 1, MapGallery.PLATE - 2, MapGallery.PLATE - 2, theme.line());
        int badgeX = cell.x + MapGallery.PLATE - CHECK - 1;
        draw.fill(badgeX, cell.y + 1, badgeX + CHECK, cell.y + 1 + CHECK, theme.line());
        draw.glyph(Glyph.CHECK, badgeX + 1, cell.y + 2, CHECK - 2, Tokens.INK);
      } else if (over) {
        Chrome.outline(draw, cell.x, cell.y, MapGallery.PLATE, MapGallery.PLATE, theme.line());
      }
      if (keyed && !navFocus && index == cursor) {
        context.skin().focus(draw, cell.x, cell.y, MapGallery.PLATE, MapGallery.PLATE, theme);
      }
      int ink = current || over ? theme.text() : theme.sub();
      int labelY = cell.y + MapGallery.PLATE + 2;
      draw.text(cell.line1, cell.x, labelY, ink, UiFont.CAPTION, current);
      if (!cell.line2.isEmpty()) {
        draw.text(cell.line2, cell.x, labelY + lineH, ink, UiFont.CAPTION, current);
      }
    }
    galleryScroll.end(draw);
    galleryScroll.render(draw, context);
    if (loading) {
      Skeleton.sweep(draw, stage.x(), stage.y() + Tokens.PANE_HEAD - 1, stage.w(), theme, context.nowMs());
    }
    thumbnails.update(visible, spareHandles(), context.nowMs());
  }

  private void skeletonTiles(UiDraw draw, Theme theme) {
    int fit = MapGallery.fit(galleryW - ScrollArea.BAR_W - Tokens.GRID);
    draw.pushScissor(galleryX, galleryY, galleryX + galleryW, galleryY + galleryH);
    for (int top = 0; top < galleryH; top += MapGallery.PITCH_Y) {
      for (int column = 0; column < fit; column++) {
        int left = galleryX + column * MapGallery.PITCH_X;
        int y = galleryY + top;
        draw.fill(left, y, left + MapGallery.PLATE, y + MapGallery.PLATE, theme.faint());
        int barY = y + MapGallery.PLATE + 4;
        draw.fill(left, barY, left + MapGallery.PLATE * 3 / 4, barY + 3, theme.faint());
      }
    }
    draw.popScissor();
  }

  private void renderLarge(UiDraw draw, RenderContext context, Theme theme) {
    if (large.render(draw, theme, galleryX, galleryY, galleryW, galleryH)) {
      return;
    }
    String reason = large.closedReason();
    if (!reason.isEmpty()) {
      message(draw, Lang.get("react.client.maps.closed." + reason), theme);
      return;
    }
    Skeleton.sweep(draw, stage.x(), stage.y() + Tokens.PANE_HEAD - 1, stage.w(), theme, context.nowMs());
    int side = Math.min(galleryW, galleryH) / 2;
    int left = galleryX + (galleryW - side) / 2;
    int top = galleryY + (galleryH - side) / 2;
    draw.fill(left, top, left + side, top + side, theme.faint());
  }

  private void renderActions(UiDraw draw, RenderContext context, Theme theme) {
    int refusalY = foot.y() + foot.h() - Tokens.ROW_FACT + (Tokens.ROW_FACT - UiFont.CAPTION.size()) / 2;
    if (picking != null) {
      use.enabled(pickable() != null);
      use.render(draw, context);
      if (!use.enabled()) {
        draw.text(noSelection, foot.x() + Tokens.GRID, refusalY, theme.sub(), UiFont.CAPTION);
      }
    } else if (large.entry() != null) {
      pin.enabled(MapPin.available());
      getMap.render(draw, context);
      toInventory.render(draw, context);
      pin.render(draw, context);
      if (!pin.enabled()) {
        draw.text(pinRefusal, foot.x() + Tokens.GRID, refusalY, theme.sub(), UiFont.CAPTION);
      }
    }
    if (large.entry() == null) {
      return;
    }
    int captionY = Chrome.middle(draw, toolsY, toolsH, UiFont.CAPTION);
    int valueY = Chrome.middle(draw, toolsY, toolsH, UiFont.BODY);
    boolean strong = context.skin().strongValues();
    if (large.wall()) {
      if (captions) {
        draw.text(wallCaption, wallCaptionX, captionY, theme.sub(), UiFont.CAPTION);
      }
      wallMinus.render(draw, context);
      int textW = draw.textWidth(large.wallText(), UiFont.BODY, strong);
      draw.text(large.wallText(), wallCellX + (Reserve.text(WALL_SAMPLE, UiFont.BODY) - textW) / 2, valueY,
          theme.text(),
          UiFont.BODY, strong);
      wallPlus.render(draw, context);
    }
    if (captions) {
      draw.text(zoomCaption, zoomCaptionX, captionY, theme.sub(), UiFont.CAPTION);
    }
    zoomMinus.render(draw, context);
    int textW = draw.textWidth(large.zoomText(), UiFont.BODY, strong);
    draw.text(large.zoomText(), zoomCellX + (Reserve.text(ZOOM_SAMPLE, UiFont.BODY) - textW) / 2, valueY,
        theme.text(), UiFont.BODY, strong);
    zoomPlus.render(draw, context);
  }

  /** Rebuilds the foot strip only when what it describes changed. */
  private void refreshFacts() {
    MapEntry shown = large.entry();
    int state;
    if (large.entry() != null) {
      state = large.state() * 31 * 31 + large.gridW() * 31 + large.gridH() + large.factor() * 7919;
    } else {
      int index = hovered >= 0 ? hovered : cursor;
      if (index < 0 && pickedId != null) {
        index = gallery.indexOf(pickedId);
      }
      shown = index >= 0 && index < gallery.cells.size() ? gallery.cells.get(index).entry : null;
      state = shown != null && (thumbnails.surface(shown.id()) != null || thumbnails.chart(shown.id()) != null) ? 1 : 0;
    }
    if (shown == factsEntry && state == factsKey && factsLarge == (large.entry() != null)) {
      return;
    }
    factsEntry = shown;
    factsKey = state;
    factsLarge = large.entry() != null;
    Arrays.fill(facts, "");
    if (shown == null) {
      return;
    }
    facts[0] = shown.name();
    facts[1] = shown.category();
    if (large.entry() != null) {
      facts[2] = large.wallText();
      facts[3] = large.zoomText();
      facts[4] = large.stateLabel(liveLabel, loadingLabel);
    } else {
      facts[2] = grid(shown.gridW(), shown.gridH());
      facts[4] = state == 1 ? liveLabel : loadingLabel;
    }
  }

  /**
   * The foot strip's first row: name, category, then size, zoom and state in fixed right-aligned cells, so nothing
   * moves as the pointer crosses the gallery.
   */
  private void renderFacts(UiDraw draw, RenderContext context, Theme theme) {
    int top = foot.y() + (Tokens.ROW_FACT - UiFont.BODY.size()) / 2 + 2;
    int left = foot.x() + Tokens.GRID;
    int cell = Reserve.text("Loading", UiFont.BODY) + Tokens.PAD;
    int cellsX = foot.x() + foot.w() - Tokens.GRID;
    for (int index = 4; index >= 2; index--) {
      String value = TextFit.numeric(facts[index]) ? facts[index]
          : factFit.fit(draw, index, facts[index], cell - Tokens.PAD, UiFont.BODY, false);
      int valueW = draw.textWidth(value, UiFont.BODY);
      draw.text(value, cellsX - valueW, top, index == 4 ? theme.sub() : theme.text(), UiFont.BODY);
      cellsX -= Math.max(cell, valueW + Tokens.PAD);
    }
    int nameW = Math.max(0, (cellsX - left) * 3 / 5 - Tokens.PAD);
    int categoryX = left + nameW + Tokens.PAD;
    boolean strong = context.skin().strongValues();
    draw.text(factFit.fit(draw, 0, facts[0], nameW, UiFont.BODY, strong), left, top, theme.text(), UiFont.BODY,
        strong);
    draw.text(factFit.fit(draw, 1, facts[1], Math.max(0, cellsX - categoryX - Tokens.PAD), UiFont.BODY, false),
        categoryX, top, theme.sub(), UiFont.BODY);
  }

  private void message(UiDraw draw, String text, Theme theme) {
    int textW = draw.textWidth(text, UiFont.BODY);
    draw.text(text, galleryX + (galleryW - textW) / 2, galleryY + (galleryH - draw.lineHeight(UiFont.BODY)) / 2,
        theme.sub(), UiFont.BODY);
  }

  @Override
  public boolean back() {
    MapPickRequest request = picking;
    if (request == null) {
      return false;
    }
    if (large.entry() != null) {
      go(categoryRoute());
      return true;
    }
    picking = null;
    pickedId = null;
    request.onCancel().run();
    return true;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.MOVE) {
      keyed = false;
    }
    if (event.action() == UiMouseEvent.Action.RELEASE) {
      dragX = Double.NaN;
    }
    if (event.action() == UiMouseEvent.Action.DRAG && large.entry() != null && !Double.isNaN(dragX)) {
      large.pan(event.x() - dragX, event.y() - dragY);
      dragX = event.x();
      dragY = event.y();
      return true;
    }
    for (Button button : activeButtons()) {
      if (button.mouse(event)) {
        return true;
      }
    }
    if (nav.w() > 0 && navScroll.mouse(event)) {
      return true;
    }
    if (large.entry() == null && galleryScroll.mouse(event)) {
      return true;
    }
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    keyed = false;
    if (nav.w() > 0 && navScroll.contains(event.x(), event.y())) {
      int row = (int) ((event.y() - navScroll.y() + navScroll.offset()) / Tokens.ROW);
      if (row >= 0 && row < navLabels.size()) {
        navFocus = false;
        go(row == 0 ? Route.of(ID, ALL) : Route.of(ID, slug(categories.get(row - 1))));
      }
      return true;
    }
    if (large.entry() != null) {
      if (galleryScroll.contains(event.x(), event.y())) {
        dragX = event.x();
        dragY = event.y();
        return true;
      }
      return false;
    }
    if (galleryScroll.contains(event.x(), event.y())) {
      int index = gallery.at(event.x() - galleryX, event.y() - galleryY + galleryScroll.offset());
      if (index >= 0) {
        navFocus = false;
        cursor = index;
        go(largeRoute(gallery.cells.get(index).entry));
      }
      return true;
    }
    return false;
  }

  private List<Button> activeButtons() {
    if (large.entry() == null) {
      return picking != null ? List.of(use) : List.of();
    }
    if (picking != null) {
      return large.wall() ? List.of(use, wallMinus, wallPlus, zoomMinus, zoomPlus) : List.of(use, zoomMinus, zoomPlus);
    }
    return large.wall() ? List.of(getMap, toInventory, pin, wallMinus, wallPlus, zoomMinus, zoomPlus)
        : List.of(getMap, toInventory, pin, zoomMinus, zoomPlus);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (large.entry() != null) {
      if (galleryScroll.contains(mouseX, mouseY)) {
        large.zoom(amount > 0 ? 1 : -1);
        return true;
      }
      return false;
    }
    if (nav.w() > 0 && navScroll.contains(mouseX, mouseY)) {
      navScroll.scroll(mouseX, mouseY, amount);
      return true;
    }
    if (galleryScroll.contains(mouseX, mouseY)) {
      galleryScroll.scroll(mouseX, mouseY, amount);
      return true;
    }
    return false;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    int key = event.key();
    if (event.control() && key == KEY_P) {
      return pinFocused();
    }
    if (large.entry() != null) {
      switch (key) {
        case UiKeys.UP:
          large.zoom(1);
          return true;
        case UiKeys.DOWN:
          large.zoom(-1);
          return true;
        case UiKeys.ENTER:
        case UiKeys.KP_ENTER:
          return picking != null && confirm();
        default:
          return false;
      }
    }
    keyed = true;
    if (navFocus && nav.w() > 0) {
      return navKey(key);
    }
    switch (key) {
      case UiKeys.LEFT:
        if (cursor <= 0 || gallery.cells.isEmpty() || gallery.cells.get(cursor).x == 0) {
          if (nav.w() > 0) {
            navFocus = true;
            navCursor = selectedNavRow();
            return true;
          }
        }
        moveCursor(-1, 0);
        return true;
      case UiKeys.RIGHT:
        moveCursor(1, 0);
        return true;
      case UiKeys.UP:
        moveCursor(0, -1);
        return true;
      case UiKeys.DOWN:
        moveCursor(0, 1);
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        if (cursor >= 0 && cursor < gallery.cells.size()) {
          go(largeRoute(gallery.cells.get(cursor).entry));
          return true;
        }
        return false;
      default:
        return galleryScroll.key(event);
    }
  }

  private boolean navKey(int key) {
    switch (key) {
      case UiKeys.UP:
        navCursor = Math.max(0, navCursor - 1);
        navScroll.reveal(navCursor * Tokens.ROW, (navCursor + 1) * Tokens.ROW);
        return true;
      case UiKeys.DOWN:
        navCursor = Math.min(navLabels.size() - 1, navCursor + 1);
        navScroll.reveal(navCursor * Tokens.ROW, (navCursor + 1) * Tokens.ROW);
        return true;
      case UiKeys.RIGHT:
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        if (navCursor >= 0 && navCursor < navLabels.size()) {
          navFocus = false;
          go(navCursor == 0 ? Route.of(ID, ALL) : Route.of(ID, slug(categories.get(navCursor - 1))));
          cursor = gallery.cells.isEmpty() ? -1 : 0;
        }
        return true;
      default:
        return false;
    }
  }

  private int selectedNavRow() {
    return category.isEmpty() ? 0 : categories.indexOf(category) + 1;
  }

  private void moveCursor(int dx, int dy) {
    cursor = gallery.step(cursor, dx, dy);
    if (cursor >= 0) {
      MapGallery.Cell cell = gallery.cells.get(cursor);
      galleryScroll.reveal(cell.y, cell.y + MapGallery.PLATE + MapGallery.LABEL);
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return false;
  }

  @Override
  public void index(PaletteSink sink) {
    for (MapEntry entry : client.listing()) {
      sink.add(new PaletteEntry(PaletteEntry.Kind.MAP, entry.id(), entry.name(), null, () -> go(largeRoute(entry)),
          () -> pin(new MapPick(entry.id(), entry.gridW(), entry.gridH()))));
    }
  }

  @Override
  public String qa(String command, String[] args) {
    if ("map-pick".equals(command)) {
      boolean ok = true;
      if (args.length > 0 && "use".equals(args[0])) {
        ok = picking != null && confirm();
      }
      return (ok ? "ok" : "FAIL") + " map-pick " + String.join(" ", args) + " -> " + summary();
    }
    if (!"maps".equals(command)) {
      return null;
    }
    String verb = args.length > 0 ? args[0] : "state";
    String rest = args.length > 1 ? args[1] : "";
    boolean ok = true;
    switch (verb) {
      case "open":
        MapEntry entry = find(rest);
        ok = entry != null;
        if (ok) {
          go(largeRoute(entry));
        }
        break;
      case "create":
        ok = large.entry() != null && create(false);
        break;
      case "inventory":
        ok = large.entry() != null && create(true);
        break;
      case "pin":
        ok = large.entry() != null && pin(new MapPick(large.entry().id(), large.gridW(), large.gridH()));
        break;
      case "back":
        if (!back()) {
          go(large.entry() != null ? categoryRoute() : Route.of(ID));
        }
        break;
      case "wall":
        ok = large.entry() != null && large.wall() && large.regrid(parseStep(rest));
        break;
      case "zoom":
        ok = large.entry() != null;
        large.zoom(parseStep(rest));
        break;
      case "category":
        String name = "*".equals(rest) || rest.isEmpty() ? "" : categoryByName(rest);
        ok = name != null;
        if (ok) {
          go(name.isEmpty() ? Route.of(ID, ALL) : Route.of(ID, slug(name)));
        }
        break;
      case "use":
        ok = picking != null && confirm();
        break;
      case "state":
        break;
      default:
        ok = false;
        break;
    }
    return (ok ? "ok" : "FAIL") + " maps " + String.join(" ", args) + " -> " + summary();
  }

  private static int parseStep(String text) {
    try {
      return Integer.parseInt(text.startsWith("+") ? text.substring(1) : text);
    } catch (NumberFormatException exception) {
      return 1;
    }
  }

  /** What the place shows, for logs. */
  String summary() {
    String pick = picking == null ? "" : " pick current=" + (pickedId == null ? "none" : pickedId);
    if (large.entry() != null) {
      MapEntry shown = large.entry();
      return "large " + shown.id() + " route=" + route.format() + " wall=" + large.gridW() + "x" + large.gridH()
          + " max=" + shown.maxGridW() + "x" + shown.maxGridH() + " zoom=" + large.zoomText() + " frame="
          + large.frame() + pick;
    }
    return "gallery route=" + route.format() + " cells=" + gallery.cells.size() + " columns=" + gallery.columns
        + " listing=" + client.listing().size() + " categories=" + categories.size() + " category="
        + (category.isEmpty() ? "*" : category) + " first=" + (gallery.cells.isEmpty() ? "none"
        : gallery.cells.get(0).entry.id()) + pick;
  }

  /** Hands the open renderer and wall to the waiting pick; false outside pick mode or with nothing large.entry(). */
  boolean confirm() {
    MapPickRequest request = picking;
    MapPick pick = pickable();
    if (request == null || pick == null) {
      return false;
    }
    picking = null;
    pickedId = null;
    request.onPick().accept(pick);
    return true;
  }

  /** What USE hands back: the open renderer at its wall, else the focused gallery cell, else the current one. */
  private MapPick pickable() {
    if (picking == null) {
      return null;
    }
    if (large.entry() != null) {
      return new MapPick(large.entry().id(), large.gridW(), large.gridH());
    }
    String id = cursor >= 0 && cursor < gallery.cells.size() ? gallery.cells.get(cursor).entry.id() : pickedId;
    MapEntry entry = id == null ? null : find(id);
    if (entry == null) {
      return null;
    }
    if (entry.id().equals(pickedId)) {
      return new MapPick(entry.id(), Math.min(entry.maxGridW(), picking.gridW()),
          Math.min(entry.maxGridH(), picking.gridH()));
    }
    return new MapPick(entry.id(), entry.gridW(), entry.gridH());
  }

  private boolean create(boolean inventory) {
    if (large.entry() == null) {
      return false;
    }
    boolean sent = client.create(large.entry().id(), large.gridW(), large.gridH(), inventory);
    if (host != null) {
      if (sent) {
        host.slip().ok(sentLabel);
      } else {
        host.slip().notConnected();
      }
    }
    return sent;
  }

  private void pinOpen() {
    if (large.entry() != null) {
      pin(new MapPick(large.entry().id(), large.gridW(), large.gridH()));
    }
  }

  private boolean pinFocused() {
    if (large.entry() != null) {
      return pin(new MapPick(large.entry().id(), large.gridW(), large.gridH()));
    }
    int index = hovered >= 0 ? hovered : cursor;
    if (index < 0 || index >= gallery.cells.size()) {
      return false;
    }
    MapEntry entry = gallery.cells.get(index).entry;
    return pin(new MapPick(entry.id(), entry.gridW(), entry.gridH()));
  }

  private boolean pin(MapPick pick) {
    if (!MapPin.available()) {
      if (host != null) {
        host.slip().error(pinRefusal);
      }
      return false;
    }
    if (host != null) {
      host.closeConsole();
    }
    return MapPin.pin(pick);
  }

  private void openLarge(MapEntry entry) {
    if (large.entry() == null || !large.entry().id().equals(entry.id())) {
      stage.title(entry.name());
      stage.meta("");
      layoutCategory = null;
      thumbnails.pause();
    }
    boolean current = entry.id().equals(pickedId) && picking != null;
    large.open(entry, current ? Math.min(entry.maxGridW(), picking.gridW()) : entry.gridW(),
        current ? Math.min(entry.maxGridH(), picking.gridH()) : entry.gridH());
  }

  private void closeLarge() {
    large.close();
    dragX = Double.NaN;
  }

  static String grid(int w, int h) {
    return Lang.get("react.client.maps.grid", w, h);
  }

  /** A category name as a route segment: lower case, runs of other characters as one dash. */
  public static String slug(String name) {
    StringBuilder out = new StringBuilder(name.length());
    boolean dash = false;
    for (int index = 0; index < name.length(); index++) {
      char character = Character.toLowerCase(name.charAt(index));
      if (Character.isLetterOrDigit(character)) {
        if (dash && out.length() > 0) {
          out.append('-');
        }
        out.append(character);
        dash = false;
      } else {
        dash = true;
      }
    }
    return out.length() == 0 ? "-" : out.toString();
  }

  private String categoryBySlug(String segment) {
    if (ALL.equals(segment)) {
      return "";
    }
    for (MapEntry entry : client.listing()) {
      if (slug(entry.category()).equals(segment)) {
        return entry.category();
      }
    }
    return null;
  }

  private String categoryByName(String name) {
    for (String known : categories) {
      if (known.equalsIgnoreCase(name) || slug(known).equals(name)) {
        return known;
      }
    }
    return null;
  }

  private String categoryOf(String rendererId) {
    MapEntry entry = find(rendererId);
    return entry == null ? null : entry.category();
  }

  private MapEntry find(String rendererId) {
    for (MapEntry entry : client.listing()) {
      if (entry.id().equals(rendererId)) {
        return entry;
      }
    }
    return null;
  }

  private Route categoryRoute() {
    Route base = category.isEmpty() ? Route.of(ID, ALL) : Route.of(ID, slug(category));
    return picking != null ? base.with("pick", "1") : base;
  }

  private Route largeRoute(MapEntry entry) {
    Route base = Route.of(ID, slug(entry.category()), entry.id());
    return picking != null ? base.with("pick", "1") : base;
  }

  private void rebuildRoute(boolean categoryChosen) {
    Route next;
    if (large.entry() != null) {
      next = Route.of(ID, slug(large.entry().category()), large.entry().id());
    } else if (categoryChosen || !category.isEmpty()) {
      next = Route.of(ID, category.isEmpty() ? ALL : slug(category));
    } else {
      next = Route.of(ID);
    }
    route = picking != null ? next.with("pick", "1") : next;
    crumbs.clear();
    if (picking != null) {
      crumbs.add(new Crumb(pickLabel, Route.of(ID).with("pick", "1")));
    }
    if (next.depth() >= 2) {
      String name = category.isEmpty() ? allLabel : category;
      crumbs.add(new Crumb(name, categoryRoute()));
    }
    if (large.entry() != null) {
      crumbs.add(new Crumb(large.entry().name(), route));
    }
  }

  private void go(Route next) {
    if (host != null) {
      host.go(next);
    } else {
      navigate(next);
    }
  }

  private void rememberScroll() {
    if (host != null && scrollKey != null) {
      host.memory().scroll(scrollKey, galleryScroll.target());
    }
  }

  private void restoreScroll() {
    scrollKey = "gallery:" + (category.isEmpty() ? ALL : slug(category));
    restoreTo = host != null && large.entry() == null ? (int) host.memory().scroll(scrollKey) : -1;
    layoutWidth = -1;
  }

  private boolean arrived() {
    return !client.listing().isEmpty()
        || requestedAt != Integer.MIN_VALUE && client.listingRevision() != requestedAt;
  }

  private int spareHandles() {
    int held = client.openCount() - thumbnails.liveCount();
    return Math.max(0, MapClient.MAX_HANDLES - 1 - held - thumbnails.liveCount());
  }

  private static double clampPan(double pan, double drawn, int area) {
    return drawn <= area ? 0.0 : Math.max(0.0, Math.min(drawn - area, pan));
  }
}
