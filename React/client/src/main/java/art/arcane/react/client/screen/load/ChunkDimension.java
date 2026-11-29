package art.arcane.react.client.screen.load;

import art.arcane.react.api.web.dto.WorldDto;
import art.arcane.react.api.web.heatmap.HeatmapCellDto;
import art.arcane.react.api.web.heatmap.HeatmapDto;
import art.arcane.react.api.web.heatmap.HeatmapSummaryDto;
import art.arcane.react.api.web.profiler.SnapshotStore;
import art.arcane.react.client.Lang;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.FootStrip;
import art.arcane.react.client.ui.kit.HeatGrid;
import art.arcane.react.client.ui.kit.Pane;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.Sheet;
import art.arcane.react.client.ui.kit.TextFit;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * LOAD by chunk: the server's heatmaps drawn natively over one world, panned and zoomed through the server, with
 * saved heatmap captures. The NAV lists the maps, the worlds and the captures; opening a capture freezes the grid on
 * it. The foot strip details the hovered cell, else the selected one, else the window.
 */
public final class ChunkDimension extends PaneDimension {
  public static final String ID = "chunk";
  static final String CAPTURES = "/api/v1/snapshots";
  static final String CAPTURE_LIST = CAPTURES + "?kind=" + SnapshotStore.HEATMAP;
  static final long CAPTURE_LIST_MS = 5_000L;
  static final long FROZEN_MS = Long.MAX_VALUE;
  private static final int RAMP_W = 48;
  private static final int RAMP_STEPS = 12;
  private static final int STEP_W = 20;
  private static final int HOME_W = 44;
  private static final int RADIUS_W = Reserve.text("r 128");
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

  private final HeatmapView view;
  private final ApiHandle<SnapshotStore.Listing> captures;
  private final Pane nav = new Pane(PaneRole.NAV, true);
  private final Pane stage = new Pane(PaneRole.STAGE, false);
  private final ScrollArea navScroll = new ScrollArea();
  private final PaneState navState = new PaneState();
  private final PaneState gridState = new PaneState();
  private final HeatGrid grid = new HeatGrid();
  private final FootStrip strip = new FootStrip();
  private final Sheet sheet = new Sheet();
  private final Button save;
  private final Button delete;
  private final Button narrow;
  private final Button widen;
  private final Button home;
  private final TextFit fit = new TextFit();
  private final String mapsCaption = caption("react.client.load.chunk.heatmaps");
  private final String worldsCaption = caption("react.client.load.chunk.worlds");
  private final String capturesCaption = caption("react.client.load.chunk.captures");
  private final String noMaps = Lang.get("react.client.load.chunk.none");
  private final String noCaptures = Lang.get("react.client.load.chunk.no_captures");
  private final String needsOperator = Lang.get("react.client.load.needs_operator");
  private final String noCaptureSelected = Lang.get("react.client.load.chunk.no_capture");
  private final String chunkLabel = Lang.get("react.client.load.chunk.chunk");
  private final String scoreLabel = Lang.get("react.client.load.chunk.score");
  private final String averageLabel = Lang.get("react.client.load.chunk.average");
  private final String samplesLabel = Lang.get("react.client.load.chunk.samples");
  private final String centreLabel = Lang.get("react.client.load.chunk.centre");
  private final String radiusLabel = Lang.get("react.client.load.chunk.radius_label");
  private final String peakLabel = Lang.get("react.client.load.chunk.peak");
  private final String activeLabel = Lang.get("react.client.load.chunk.active");
  private long listRevision = -1L;
  private long gridRevision = -1L;
  private String[] mapNames = new String[0];
  private String[] worldNames = new String[0];
  private String[] captureIds = new String[0];
  private String[] captureTimes = new String[0];
  private String[] captureMaps = new String[0];
  private String[] captureLabels = new String[0];
  private String captureCount = "";
  private int mapsTop;
  private int worldsTop;
  private int capturesTop;
  private int navContent;
  private String openCapture;
  private String openStamp;
  private ApiHandle<CaptureDocument> document;
  private long documentRevision = -1L;
  private String pendingCapture;
  private String wantedWorld;
  private ApiHandle<SnapshotStore.Meta> saving;
  private ApiHandle<SnapshotStore.Meta> deleting;
  private String deletingId;
  private String minText = "";
  private String maxText = "";
  private String radiusText = "";
  private String stageMeta = "";
  private int stripCell = Integer.MIN_VALUE;
  private long stripRevision = -1L;
  private String refusal = "";
  private Route route = Route.of("load", ID);
  private List<Crumb> crumbs = List.of();
  private int legendY;

  public ChunkDimension(LoadSources sources) {
    super(sources, Columns.Split.NAV_STAGE);
    view = new HeatmapView(sources.api());
    captures = sources.api().get(CAPTURE_LIST, SnapshotStore.Listing.class, CAPTURE_LIST_MS);
    save = new Button(Lang.get("react.client.load.chunk.save"), Glyph.CAMERA, this::save);
    delete = new Button(Lang.get("react.client.load.chunk.delete"), Glyph.DELETE, this::askDelete);
    delete.weight(ButtonWeight.DESTRUCTIVE);
    narrow = new Button("", Glyph.MINUS, () -> view.zoom(1));
    widen = new Button("", Glyph.PLUS, () -> view.zoom(-1));
    home = new Button(Lang.get("react.client.load.chunk.home"), null, this::home);
    nav.title(mapsCaption);
    grid.onSelect((int column, int row) -> stripCell = Integer.MIN_VALUE);
  }

  @Override
  public String id() {
    return ID;
  }

  @Override
  public String titleKey() {
    return "react.client.load.dimension.chunk";
  }

  @Override
  public void opened() {
  }

  @Override
  public void closed() {
    grid.close();
    sheet.dismiss();
  }

  @Override
  public void dispose() {
    grid.close();
  }

  @Override
  public void navigate(Route next) {
    String map = next.param("map");
    if (map != null && !map.isEmpty()) {
      view.wantMap(map);
    }
    String world = next.param("world");
    if (world != null && !world.isEmpty()) {
      wantedWorld = world;
    }
    String capture = next.param("capture");
    if (capture != null && !capture.isEmpty()) {
      open(capture);
    }
  }

  @Override
  public Route route() {
    return route;
  }

  @Override
  public List<Crumb> crumbs() {
    return crumbs;
  }

  /** The view this dimension draws, for checks. */
  HeatmapView view() {
    return view;
  }

  /** The capture on display, or null. */
  public String openCapture() {
    return openCapture;
  }

  @Override
  boolean modal() {
    return sheet.isOpen();
  }

  @Override
  List<Component> parts() {
    return List.of(nav, navScroll, save, delete, stage, grid, narrow, widen, home, strip);
  }

  @Override
  protected void layout() {
    int top = columns.y();
    int height = columns.h();
    if (visible(0)) {
      place(nav, 0, top, height);
      navScroll.bounds(nav.bodyX(), nav.bodyY(), nav.bodyW(), Math.max(0, nav.bodyH() - Tokens.ROW_FACT));
      int half = (nav.bodyW() - 3 * Tokens.GRID) / 2;
      save.bounds(nav.bodyX() + Tokens.GRID, nav.footY(), half, Tokens.ROW_CONTROL);
      delete.bounds(nav.bodyX() + 2 * Tokens.GRID + half, nav.footY(), nav.bodyW() - 3 * Tokens.GRID - half,
          Tokens.ROW_CONTROL);
    }
    if (visible(1)) {
      int stageH = height - FootStrip.HEIGHT - Tokens.GRID;
      place(stage, 1, top, stageH);
      strip.bounds(paneX(1), top + stageH + Tokens.GRID, paneW(1), FootStrip.HEIGHT);
      int gridH = Math.max(0, stage.bodyH() - 3 * Tokens.GRID - Tokens.ROW_CONTROL);
      grid.bounds(stage.bodyX() + Tokens.GRID, stage.bodyY() + Tokens.GRID, stage.bodyW() - 2 * Tokens.GRID, gridH);
      legendY = grid.y() + gridH + Tokens.GRID;
      int right = stage.bodyX() + stage.bodyW() - Tokens.GRID;
      home.bounds(right - HOME_W, legendY, HOME_W, Tokens.ROW_CONTROL);
      int plusX = right - HOME_W - Tokens.GRID - STEP_W;
      widen.bounds(plusX, legendY, STEP_W, Tokens.ROW_CONTROL);
      narrow.bounds(plusX - RADIUS_W - 2 * Tokens.GRID - STEP_W, legendY, STEP_W, Tokens.ROW_CONTROL);
    }
    sheet.bounds(columns.x(), columns.y(), columns.w(), columns.h());
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    view.refresh();
    finishPending();
    refreshLists();
    refreshCapture();
    refreshGrid();
    Theme theme = context.theme();
    if (visible(0)) {
      renderNav(draw, context, theme);
    }
    if (visible(1)) {
      renderStage(draw, context, theme);
    }
    sheet.render(draw, context);
  }

  private void renderNav(UiDraw draw, RenderContext context, Theme theme) {
    nav.render(draw, context);
    boolean operate = Access.operate(sources.session().role());
    boolean busy = saving != null || deleting != null;
    save.enabled(operate && !busy && view.mapList().length > 0 && view.shown() != null && !view.frozen());
    delete.enabled(operate && !busy && openCapture != null);
    refusal = !operate ? needsOperator : openCapture == null ? noCaptureSelected : "";
    if (!refusal.isEmpty()) {
      draw.text(refusal, nav.bodyX() + Tokens.GRID, LoadRows.textY(draw, nav.footY() - Tokens.ROW_FACT,
          Tokens.ROW_FACT, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    }
    save.render(draw, context);
    delete.render(draw, context);
    if (!navState.ready(draw, context, view.maps(), navScroll.x(), navScroll.y(), navScroll.w(), navScroll.h())) {
      return;
    }
    navScroll.contentHeight(navContent);
    int width = navScroll.contentWidth();
    int hovered = navScroll.contains(context.mouseX(), context.mouseY())
        ? (int) Math.floor(context.mouseY() - navScroll.y() + navScroll.offset()) : -1;
    navScroll.begin(draw);
    if (mapNames.length == 0) {
      draw.text(noMaps, LoadRows.INSET, LoadRows.textY(draw, mapsTop, Tokens.ROW, UiFont.BODY), theme.sub(),
          UiFont.BODY);
    } else {
      for (int index = 0; index < mapNames.length; index++) {
        navRow(draw, context, theme, Glyph.HEATMAP, mapNames[index], null, mapsTop + index * Tokens.ROW, width,
            hovered, index == view.mapIndex() && !view.frozen(), 300 + index);
      }
    }
    LoadRows.section(draw, context, worldsCaption, "", 0, worldsTop - Tokens.ROW, width);
    for (int index = 0; index < worldNames.length; index++) {
      navRow(draw, context, theme, Glyph.WORLD, worldNames[index], null, worldsTop + index * Tokens.ROW, width,
          hovered, index == view.worldIndex() && !view.frozen(), 400 + index);
    }
    LoadRows.section(draw, context, capturesCaption, captureCount, 0, capturesTop - Tokens.ROW, width);
    if (captureIds.length == 0) {
      draw.text(captures.value() == null && captures.state() != ApiHandle.State.ERROR ? "" : noCaptures,
          LoadRows.INSET, LoadRows.textY(draw, capturesTop, Tokens.ROW, UiFont.BODY), theme.sub(), UiFont.BODY);
    }
    for (int index = 0; index < captureIds.length; index++) {
      navRow(draw, context, theme, null, captureTimes[index], captureMaps[index], capturesTop + index * Tokens.ROW,
          width, hovered, captureIds[index].equals(openCapture), 500 + index);
    }
    navScroll.end(draw);
    navScroll.render(draw, context);
  }

  private void navRow(UiDraw draw, RenderContext context, Theme theme, Glyph glyph, String text, String right,
      int rowY, int width, int hovered, boolean chosen, int slot) {
    if (!navScroll.visible(rowY, rowY + Tokens.ROW)) {
      return;
    }
    boolean over = hovered >= rowY && hovered < rowY + Tokens.ROW;
    LoadRows.row(draw, context, 0, rowY, width, over ? 1.0F : 0.0F, chosen ? 1.0F : 0.0F, RowState.NORMAL);
    int textX = LoadRows.INSET;
    if (glyph != null) {
      draw.glyph(glyph, LoadRows.INSET + 1, rowY + (Tokens.ROW - 8) / 2, 8, theme.sub());
      textX = LoadRows.TEXT_X;
    }
    int room = Math.max(0, width - textX - 3 * Tokens.GRID);
    int rightW = right == null ? 0 : TextFit.numeric(right) ? draw.textWidth(right, UiFont.CAPTION)
        : TextFit.numeric(text) ? Math.max(0, Math.min(draw.textWidth(right, UiFont.CAPTION),
            room - draw.textWidth(text, UiFont.BODY, chosen)))
        : Math.min(width / 2, draw.textWidth(right, UiFont.CAPTION));
    String shown = fit.fit(draw, slot, text, Math.max(0, room - rightW), UiFont.BODY, chosen);
    draw.text(shown, textX, LoadRows.textY(draw, rowY, Tokens.ROW, UiFont.BODY), theme.text(), UiFont.BODY, chosen);
    if (right != null) {
      String cut = fit.fit(draw, slot + 1_000, right, rightW, UiFont.CAPTION, false);
      draw.text(cut, width - LoadRows.INSET - draw.textWidth(cut, UiFont.CAPTION),
          LoadRows.textY(draw, rowY, Tokens.ROW, UiFont.CAPTION) + 1, theme.sub(), UiFont.CAPTION);
    }
  }

  private void renderStage(UiDraw draw, RenderContext context, Theme theme) {
    stage.meta(stageMeta);
    stage.render(draw, context);
    if (!view.picked() && view.mapList().length == 0 && view.maps().value() != null) {
      gridState.empty(draw, context, noMaps, stage.bodyX(), stage.bodyY(), stage.bodyW());
      renderStrip(draw, context);
      return;
    }
    if (!gridReady(draw, context)) {
      renderStrip(draw, context);
      return;
    }
    grid.render(draw, context);
    renderLegend(draw, context, theme);
    renderStrip(draw, context);
  }

  /** True when a grid is ready to draw; otherwise draws why not: the capture or the window still loading, or failed. */
  private boolean gridReady(UiDraw draw, RenderContext context) {
    if (view.frozen()) {
      return true;
    }
    if (openCapture != null) {
      gridState.ready(draw, context, document, grid.x(), grid.y(), grid.w(), grid.h());
      return false;
    }
    if (view.picked() && view.shown() != null) {
      return true;
    }
    ApiHandle<HeatmapDto> waiting = view.waiting();
    if (waiting == null) {
      gridState.loading(draw, context, grid.x(), grid.y(), grid.w(), grid.h());
      return false;
    }
    return gridState.ready(draw, context, waiting, grid.x(), grid.y(), grid.w(), grid.h()) && view.picked()
        && view.shown() != null;
  }

  private void renderLegend(UiDraw draw, RenderContext context, Theme theme) {
    int x = stage.bodyX() + Tokens.GRID;
    int textY = LoadRows.textY(draw, legendY, Tokens.ROW_CONTROL, UiFont.CAPTION);
    draw.text(minText, x, textY, theme.sub(), UiFont.CAPTION);
    int rampX = x + draw.textWidth(minText, UiFont.CAPTION) + Tokens.GRID;
    int rampTop = legendY + (Tokens.ROW_CONTROL - 6) / 2;
    for (int step = 0; step < RAMP_STEPS; step++) {
      int left = rampX + step * RAMP_W / RAMP_STEPS;
      int right = rampX + (step + 1) * RAMP_W / RAMP_STEPS;
      draw.fill(left, rampTop, right, rampTop + 6, Motion.mix(theme.faint(), theme.line(),
          step / (float) (RAMP_STEPS - 1)));
    }
    draw.text(maxText, rampX + RAMP_W + Tokens.GRID, textY, theme.sub(), UiFont.CAPTION);
    boolean live = !view.frozen();
    narrow.enabled(live && view.canWiden());
    widen.enabled(live && view.canNarrow());
    home.enabled(live);
    narrow.render(draw, context);
    widen.render(draw, context);
    home.render(draw, context);
    int radiusW = draw.textWidth(radiusText, UiFont.BODY);
    int radiusX = narrow.x() + narrow.w() + Tokens.GRID + (RADIUS_W - radiusW) / 2;
    draw.text(radiusText, radiusX, LoadRows.textY(draw, legendY, Tokens.ROW_CONTROL, UiFont.BODY),
        live ? theme.text() : theme.sub(), UiFont.BODY);
  }

  private void renderStrip(UiDraw draw, RenderContext context) {
    int hovered = grid.w() > 0 ? grid.cellAt(context.mouseX(), context.mouseY()) : -1;
    int cell = hovered >= 0 ? hovered : grid.selected();
    if (cell != stripCell || view.revision() != stripRevision) {
      stripCell = cell;
      stripRevision = view.revision();
      fillStrip(cell);
    }
    strip.render(draw, context);
  }

  private void fillStrip(int cell) {
    strip.clear();
    HeatmapDto dto = view.shown();
    if (dto == null) {
      strip.add(centreLabel, "");
      strip.add(radiusLabel, "");
      strip.add(peakLabel, "");
      strip.add(activeLabel, "");
      return;
    }
    if (cell < 0 || dto.width <= 0) {
      strip.add(centreLabel, dto.centerChunkX + ", " + dto.centerChunkZ);
      strip.add(radiusLabel, Format.count(dto.radius));
      strip.add(peakLabel, Format.number(dto.max));
      strip.add(activeLabel, Format.count(Math.max(0, view.activeCells())));
      return;
    }
    int column = cell % dto.width;
    int row = cell / dto.width;
    int size = Math.max(1, dto.cellSizeChunks);
    int chunkX = dto.originChunkX + column * size;
    int chunkZ = dto.originChunkZ + row * size;
    HeatmapCellDto found = HeatmapView.cell(dto, column, row);
    strip.add(chunkLabel, chunkX + ", " + chunkZ);
    strip.add(scoreLabel, found == null ? "" : Format.number(found.score));
    strip.add(averageLabel, found == null ? "" : Format.number(found.averageScore));
    strip.add(samplesLabel, found == null ? "" : Format.count(found.samples));
  }

  private void refreshLists() {
    long next = view.listRevision() * 31L + captures.revision();
    if (next == listRevision) {
      captures.state();
      return;
    }
    listRevision = next;
    HeatmapSummaryDto[] maps = view.mapList();
    mapNames = new String[maps.length];
    for (int index = 0; index < maps.length; index++) {
      mapNames[index] = maps[index].label() == null || maps[index].label().isEmpty() ? maps[index].id()
          : maps[index].label();
    }
    WorldDto[] worlds = view.worldList();
    worldNames = new String[worlds.length];
    for (int index = 0; index < worlds.length; index++) {
      worldNames[index] = LoadRows.worldName(worlds[index].key, worlds[index].name);
    }
    if (wantedWorld != null) {
      for (int index = 0; index < worlds.length; index++) {
        if (wantedWorld.equals(worlds[index].key)) {
          wantedWorld = null;
          view.pickWorld(index);
        }
      }
    }
    SnapshotStore.Listing listing = captures.value();
    List<SnapshotStore.Meta> metas = new ArrayList<>();
    if (listing != null && listing.snapshots() != null) {
      for (SnapshotStore.Meta meta : listing.snapshots()) {
        if (meta != null && meta.id() != null && SnapshotStore.HEATMAP.equals(meta.kind())) {
          metas.add(meta);
        }
      }
    }
    int count = metas.size();
    captureIds = new String[count];
    captureTimes = new String[count];
    captureMaps = new String[count];
    captureLabels = new String[count];
    for (int index = 0; index < count; index++) {
      SnapshotStore.Meta meta = metas.get(index);
      captureIds[index] = meta.id();
      captureTimes[index] = TIME.format(Instant.ofEpochMilli(meta.createdAt()).atZone(sources.zone()));
      String summary = meta.summary() == null ? "" : meta.summary();
      int comma = summary.indexOf(',');
      captureMaps[index] = comma > 0 ? summary.substring(0, comma) : summary;
      captureLabels[index] = meta.label() == null || meta.label().isBlank() ? meta.id() : meta.label();
    }
    captureCount = listing == null ? "" : Format.count(count);
    nav.meta(Format.count(maps.length));
    mapsTop = 0;
    worldsTop = mapsTop + Math.max(1, mapNames.length) * Tokens.ROW + Tokens.ROW;
    capturesTop = worldsTop + worldNames.length * Tokens.ROW + Tokens.ROW;
    navContent = capturesTop + Math.max(1, count) * Tokens.ROW;
    if (pendingCapture != null && indexOfCapture(pendingCapture) >= 0) {
      String id = pendingCapture;
      pendingCapture = null;
      open(id);
    }
    rebuildCrumbs();
  }

  private void refreshCapture() {
    if (document == null) {
      return;
    }
    if (document.revision() != documentRevision) {
      documentRevision = document.revision();
      CaptureDocument value = document.value();
      if (value != null && value.data() != null && value.data().data() != null) {
        view.freeze(value.data().data());
        rebuildCrumbs();
      }
    } else {
      document.state();
    }
  }

  private void refreshGrid() {
    if (view.revision() == gridRevision) {
      return;
    }
    gridRevision = view.revision();
    HeatmapDto dto = view.shown();
    if (dto == null) {
      stage.title("");
      stageMeta = "";
      return;
    }
    grid.data(Math.max(0, dto.width), Math.max(0, dto.height), view.values(), (float) dto.min, (float) dto.max);
    minText = Format.number(dto.min);
    maxText = Format.number(dto.max);
    radiusText = Lang.get("react.client.load.chunk.radius", Format.count(dto.radius));
    stage.title(dto.label == null || dto.label.isEmpty() ? dto.id : dto.label);
    stageMeta = view.frozen() && openStamp != null ? openStamp
        : Lang.get("react.client.load.chunk.at", Integer.toString(dto.centerChunkX),
            Integer.toString(dto.centerChunkZ));
    rebuildCrumbs();
  }

  private void rebuildCrumbs() {
    List<Crumb> next = new ArrayList<>();
    HeatmapSummaryDto[] maps = view.mapList();
    WorldDto[] worlds = view.worldList();
    String mapId = maps.length == 0 ? null : maps[view.mapIndex()].id();
    Route base = Route.of("load", ID);
    HeatmapDto shown = view.shown();
    String worldName;
    if (shown != null && view.frozen()) {
      worldName = LoadRows.worldName(shown.world, null);
    } else {
      worldName = worldNames.length > view.worldIndex() ? worldNames[view.worldIndex()] : null;
    }
    if (worldName != null && !worldName.isEmpty()) {
      Route world = worlds.length == 0 ? base : base.with("world", worlds[view.worldIndex()].key);
      next.add(new Crumb(worldName, world));
    }
    String mapName = view.frozen() && shown != null ? shown.label : maps.length == 0 ? null
        : mapNames.length > view.mapIndex() ? mapNames[view.mapIndex()] : null;
    Route map = mapId == null ? base : base.with("map", mapId);
    if (mapName != null && !mapName.isEmpty()) {
      next.add(new Crumb(mapName, map));
    }
    if (openCapture != null) {
      Route capture = base.with("capture", openCapture);
      next.add(new Crumb(openStamp == null ? openCapture : openStamp, capture));
      route = capture;
    } else {
      route = map;
    }
    crumbs = next;
  }

  /** Opens capture {@code id}: the grid freezes on it once its document arrives. */
  public void open(String id) {
    int index = indexOfCapture(id);
    if (index < 0) {
      pendingCapture = id;
      return;
    }
    openCapture = id;
    openStamp = captureTimes[index];
    navScroll.reveal(capturesTop + index * Tokens.ROW, capturesTop + (index + 1) * Tokens.ROW);
    document = sources.api().get(CAPTURES + "/" + id, CaptureDocument.class, FROZEN_MS);
    documentRevision = -1L;
    rebuildCrumbs();
  }

  /** Leaves the capture for the live window. */
  public void closeCapture() {
    openCapture = null;
    openStamp = null;
    document = null;
    view.thaw();
    rebuildCrumbs();
  }

  private int indexOfCapture(String id) {
    for (int index = 0; id != null && index < captureIds.length; index++) {
      if (captureIds[index].equals(id)) {
        return index;
      }
    }
    return -1;
  }

  private void home() {
    view.home();
    grid.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.HOME, 0, 0));
  }

  /** Saves the live window as a capture; operator role. */
  public void save() {
    if (!Access.operate(sources.session().role()) || saving != null || view.mapList().length == 0) {
      return;
    }
    saving = sources.api().send(RequestMethod.POST, CAPTURES, view.captureBody(), SnapshotStore.Meta.class);
    slip(true, Lang.get("react.client.load.chunk.saving"));
  }

  private void askDelete() {
    int index = indexOfCapture(openCapture);
    if (index < 0) {
      return;
    }
    String id = openCapture;
    sheet.open(Lang.get("react.client.load.chunk.delete_title", captureLabels[index]), captureMaps[index],
        Lang.get("react.client.load.chunk.delete"), ButtonWeight.DESTRUCTIVE, () -> delete(id));
  }

  /** Deletes capture {@code id}; operator role. */
  void delete(String id) {
    if (!Access.operate(sources.session().role()) || deleting != null || id == null) {
      return;
    }
    deletingId = id;
    deleting = sources.api().send(RequestMethod.DELETE, CAPTURES + "/" + id, null, SnapshotStore.Meta.class);
    slip(true, Lang.get("react.client.load.chunk.deleting"));
  }

  private void finishPending() {
    if (saving != null && done(saving)) {
      if (saving.state() == ApiHandle.State.READY) {
        slip(false, Lang.get("react.client.load.chunk.saved"));
        captures.invalidate();
      } else {
        failed(saving);
      }
      saving = null;
    }
    if (deleting != null && done(deleting)) {
      if (deleting.state() == ApiHandle.State.READY) {
        slip(false, Lang.get("react.client.load.chunk.deleted"));
        if (deletingId != null && deletingId.equals(openCapture)) {
          closeCapture();
        }
        captures.invalidate();
      } else {
        failed(deleting);
      }
      deleting = null;
      deletingId = null;
    }
  }

  private static boolean done(ApiHandle<?> handle) {
    ApiHandle.State state = handle.state();
    return state == ApiHandle.State.READY || state == ApiHandle.State.ERROR;
  }

  private void failed(ApiHandle<?> handle) {
    if (host == null) {
      return;
    }
    if (handle.status() == ApiHandle.STATUS_UNREACHABLE) {
      host.slip().notConnected();
    } else {
      host.slip().error(handle.error().isEmpty() ? Integer.toString(handle.status()) : handle.error());
    }
  }

  private void slip(boolean pending, String text) {
    if (host != null) {
      if (pending) {
        host.slip().pending(text);
      } else {
        host.slip().ok(text);
      }
    }
  }

  @Override
  public boolean back() {
    if (sheet.isOpen()) {
      sheet.dismiss();
      return true;
    }
    if (openCapture != null) {
      closeCapture();
      return true;
    }
    return super.back();
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (sheet.mouse(event)) {
      return true;
    }
    if (navState.mouse(event) || gridState.mouse(event)) {
      return true;
    }
    if (visible(0) && (save.mouse(event) || delete.mouse(event) || navScroll.mouse(event))) {
      return true;
    }
    if (visible(1) && (narrow.mouse(event) || widen.mouse(event) || home.mouse(event) || grid.mouse(event))) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && event.button() == UiKeys.MOUSE_LEFT && visible(0)
        && navScroll.contains(event.x(), event.y())) {
      return pickRow((int) Math.floor(event.y() - navScroll.y() + navScroll.offset()));
    }
    return false;
  }

  /** Acts on the NAV row at content offset {@code offset}. */
  private boolean pickRow(int offset) {
    int map = rowIn(offset, mapsTop, mapNames.length);
    if (map >= 0) {
      view.pickMap(map);
      closeCaptureQuietly();
      return true;
    }
    int world = rowIn(offset, worldsTop, worldNames.length);
    if (world >= 0) {
      view.pickWorld(world);
      closeCaptureQuietly();
      return true;
    }
    int capture = rowIn(offset, capturesTop, captureIds.length);
    if (capture >= 0) {
      if (captureIds[capture].equals(openCapture)) {
        closeCapture();
      } else {
        open(captureIds[capture]);
      }
      return true;
    }
    return false;
  }

  private void closeCaptureQuietly() {
    if (openCapture != null) {
      openCapture = null;
      openStamp = null;
      document = null;
    }
    rebuildCrumbs();
  }

  private static int rowIn(int offset, int top, int count) {
    if (offset < top) {
      return -1;
    }
    int index = (offset - top) / Tokens.ROW;
    return index < count ? index : -1;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (sheet.scroll(mouseX, mouseY, amount)) {
      return true;
    }
    if (visible(1) && grid.contains(mouseX, mouseY)) {
      return grid.scroll(mouseX, mouseY, amount);
    }
    return visible(0) && navScroll.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (sheet.key(event)) {
      return true;
    }
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    if (!view.frozen() && view.shown() != null) {
      int step = view.panStep();
      switch (event.key()) {
        case UiKeys.LEFT:
          if (!compact() || columns.depth() > 0) {
            view.pan(-step, 0);
            return true;
          }
          break;
        case UiKeys.RIGHT:
          if (!compact() || columns.depth() > 0) {
            view.pan(step, 0);
            return true;
          }
          break;
        case UiKeys.UP:
          view.pan(0, -step);
          return true;
        case UiKeys.DOWN:
          view.pan(0, step);
          return true;
        default:
          break;
      }
    }
    if (view.frozen() && grid.key(event)) {
      return true;
    }
    return depthKey(event) || navScroll.key(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return sheet.character(codePoint, modifiers);
  }

  @Override
  public void index(PaletteSink sink) {
  }

  @Override
  public String qa(String command, String[] args) {
    switch (command) {
      case "heatmap-check": {
        int active = view.activeCells();
        return (active > 0 ? "PASS" : "FAIL") + " heatmap " + view.detailPath() + " active chunks=" + active
            + (view.frozen() ? " capture=" + openCapture : "");
      }
      case "heatmap-zoom":
        view.zoom(args.length > 0 && args[0].startsWith("-") ? -1 : 1);
        return "ok heatmap-zoom radius=" + view.radius();
      case "heatmap-pan":
        view.pan(args.length > 0 ? Integer.parseInt(args[0]) : 0, args.length > 1 ? Integer.parseInt(args[1]) : 0);
        return "ok heatmap-pan " + view.detailPath();
      case "heatmap-map":
        view.pickMap(args.length > 0 ? Integer.parseInt(args[0]) : 0);
        return "ok heatmap-map " + view.detailPath();
      case "capture-save":
        save();
        return "ok capture-save";
      case "capture-open":
        if (captureIds.length == 0) {
          return "FAIL capture-open: no captures";
        }
        open(captureIds[Math.min(captureIds.length - 1, args.length > 0 ? Integer.parseInt(args[0]) : 0)]);
        return "ok capture-open " + openCapture;
      case "capture-delete":
        if (openCapture == null) {
          return "FAIL capture-delete: no capture open";
        }
        askDelete();
        return "ok capture-delete asked " + openCapture;
      case "chunk-state":
        return "maps=" + mapNames.length + " worlds=" + worldNames.length + " captures=" + captureIds.length
            + " open=" + openCapture + " frozen=" + view.frozen() + " path=" + view.detailPath() + " active="
            + view.activeCells() + " crumbs=" + crumbs.size();
      default:
        return null;
    }
  }

  private static String caption(String key) {
    return Lang.get(key).toUpperCase(Locale.ROOT);
  }

  /** {@code GET /snapshots/{id}}: the envelope's data is the capture's meta and its heatmap. */
  public record CaptureDocument(Capture data) {
  }

  public record Capture(SnapshotStore.Meta meta, HeatmapDto data) {
  }
}
