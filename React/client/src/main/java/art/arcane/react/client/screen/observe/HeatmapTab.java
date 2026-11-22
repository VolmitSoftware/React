package art.arcane.react.client.screen.observe;

import art.arcane.react.api.web.dto.WorldDto;
import art.arcane.react.api.web.heatmap.HeatmapCellDto;
import art.arcane.react.api.web.heatmap.HeatmapDto;
import art.arcane.react.api.web.heatmap.HeatmapSummaryDto;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.screen.Loading;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiState;
import art.arcane.react.client.ui.kit.HeatGrid;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A server heatmap drawn natively: pick the map and the world, pan with drag or the arrow keys, zoom with the wheel or
 * the buttons. Panning and zooming ask the server for the new window; the grid never invents cells.
 */
public final class HeatmapTab extends ObserveTab {
  static final int[] RADII = {4, 8, 16, 32, 64, 128};
  static final int DEFAULT_RADIUS_INDEX = 1;
  static final int BUTTON_H = Choice.HEIGHT;
  static final int SQUARE = Choice.HEIGHT;

  private final String noMaps = label("react.client.observe.heatmap.none");
  private final String chunkLabel = label("react.client.observe.heatmap.chunk");
  private final String scoreLabel = label("react.client.observe.heatmap.score");
  private final String averageLabel = label("react.client.observe.heatmap.average");
  private final String samplesLabel = label("react.client.observe.heatmap.samples");
  private final ApiHandle<HeatmapSummaryDto[]> maps;
  private final ApiHandle<WorldDto[]> worlds;
  private final HeatGrid grid = held(new HeatGrid());
  private ApiHandle<HeatmapDto> detail;
  /** The default window of every map, fetched once so the tab opens on the one with the most active chunks. */
  private final List<ApiHandle<HeatmapDto>> probes = new ArrayList<>();
  private boolean picked;
  private HeatmapDto shown;
  private long mapsRevision = -1L;
  private long worldsRevision = -1L;
  private long detailRevision = -1L;
  private HeatmapSummaryDto[] mapList = new HeatmapSummaryDto[0];
  private WorldDto[] worldList = new WorldDto[0];
  private int mapIndex;
  private int worldIndex;
  private int radiusIndex = DEFAULT_RADIUS_INDEX;
  private boolean custom;
  private Integer centerX;
  private Integer centerZ;
  private String mapText = Tokens.MISSING;
  private String worldText = Tokens.MISSING;
  private String rangeText = "";
  private String windowText = "";
  private String cellText = "";
  private float[] values = new float[0];
  private double dragX = Double.NaN;
  private double dragY = Double.NaN;
  private int mapButtonW;
  private int worldButtonW;
  private int controlsY;
  private int infoY;

  public HeatmapTab() {
    this(Sources.live());
  }

  public HeatmapTab(Sources sources) {
    super(sources, "heatmap", Glyph.HEATMAP);
    maps = sources.api().get("/api/v1/heatmaps", HeatmapSummaryDto[].class, 30_000L);
    worlds = sources.api().get("/api/v1/worlds", WorldDto[].class, 30_000L);
    grid.onSelect(this::selectCell);
  }

  @Override
  protected void layout() {
    controlsY = y;
    mapButtonW = columnW(5);
    worldButtonW = columnW(4);
    infoY = y + h - ROW;
    int top = y + BUTTON_H + Tokens.GUTTER;
    grid.bounds(x, top, w, Math.max(0, infoY - Tokens.GRID - top));
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    refresh();
    if (!Loading.gate(draw, maps, x, y, w, h, theme, context.nowMs())) {
      return;
    }
    if (mapList.length == 0) {
      Loading.message(draw, Glyph.HEATMAP, noMaps, "", x, y, w, h, theme);
      return;
    }
    int cursor = x;
    context.skin().button(draw, cursor, controlsY, mapButtonW, BUTTON_H, theme, mapText, Glyph.HEATMAP,
        hover(context, cursor, mapButtonW));
    cursor += mapButtonW + Tokens.GRID;
    context.skin().button(draw, cursor, controlsY, worldButtonW, BUTTON_H, theme, worldText, Glyph.WORLD,
        hover(context, cursor, worldButtonW));
    int zoomX = x + w - 3 * SQUARE - 2 * Tokens.GRID;
    context.skin().button(draw, zoomX, controlsY, SQUARE, BUTTON_H, theme, "", Glyph.MINUS,
        radiusIndex == RADII.length - 1 ? UiState.DISABLED : hover(context, zoomX, SQUARE));
    context.skin().button(draw, zoomX + SQUARE + Tokens.GRID, controlsY, SQUARE, BUTTON_H, theme, "", Glyph.PLUS,
        radiusIndex == 0 ? UiState.DISABLED : hover(context, zoomX + SQUARE + Tokens.GRID, SQUARE));
    context.skin().button(draw, zoomX + 2 * (SQUARE + Tokens.GRID), controlsY, SQUARE, BUTTON_H, theme, "",
        Glyph.RESET, hover(context, zoomX + 2 * (SQUARE + Tokens.GRID), SQUARE));
    ApiHandle<HeatmapDto> waiting = picked ? detail : unfinishedProbe();
    if (waiting == null || !Loading.gate(draw, waiting, grid.x(), grid.y(), grid.w(), grid.h(), theme,
        context.nowMs()) || !picked) {
      return;
    }
    grid.render(draw, context);
    draw.text(cellText.isEmpty() ? windowText : cellText, x, infoY + 3, theme.text(), UiFont.CAPTION);
    draw.text(rangeText, x + w - draw.textWidth(rangeText, UiFont.CAPTION), infoY + 3, theme.sub(), UiFont.CAPTION);
  }

  private UiState hover(RenderContext context, int left, int width) {
    return inside(context.mouseX(), context.mouseY(), left, controlsY, width, BUTTON_H) ? UiState.HOVER : UiState.IDLE;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.PRESS && event.y() >= controlsY && event.y() < controlsY + BUTTON_H) {
      int step = event.button() == UiKeys.MOUSE_RIGHT || (event.modifiers() & UiKeys.MOD_SHIFT) != 0 ? -1 : 1;
      if (inside(event.x(), event.y(), x, controlsY, mapButtonW, BUTTON_H) && mapList.length > 0) {
        pick(Math.floorMod(mapIndex + step, mapList.length));
        selectionChanged();
        return true;
      }
      int worldX = x + mapButtonW + Tokens.GRID;
      if (inside(event.x(), event.y(), worldX, controlsY, worldButtonW, BUTTON_H) && worldList.length > 0) {
        worldIndex = Math.floorMod(worldIndex + step, worldList.length);
        centerX = null;
        centerZ = null;
        custom = true;
        selectionChanged();
        return true;
      }
      int zoomX = x + w - 3 * SQUARE - 2 * Tokens.GRID;
      if (inside(event.x(), event.y(), zoomX, controlsY, SQUARE, BUTTON_H)) {
        zoom(1);
        return true;
      }
      if (inside(event.x(), event.y(), zoomX + SQUARE + Tokens.GRID, controlsY, SQUARE, BUTTON_H)) {
        zoom(-1);
        return true;
      }
      if (inside(event.x(), event.y(), zoomX + 2 * (SQUARE + Tokens.GRID), controlsY, SQUARE, BUTTON_H)) {
        centerX = null;
        centerZ = null;
        radiusIndex = DEFAULT_RADIUS_INDEX;
        custom = false;
        selectionChanged();
        return true;
      }
    }
    if (grid.mouse(event)) {
      return true;
    }
    return drag(event);
  }

  /** Dragging the grid pans by whole cells when the button is released. */
  private boolean drag(UiMouseEvent event) {
    if (event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && grid.contains(event.x(), event.y())) {
      dragX = event.x();
      dragY = event.y();
      return true;
    }
    if (event.action() == UiMouseEvent.Action.RELEASE && !Double.isNaN(dragX)) {
      HeatmapDto dto = shown;
      double cellW = dto == null || dto.width <= 0 ? 0.0 : (double) grid.w() / dto.width;
      double cellH = dto == null || dto.height <= 0 ? 0.0 : (double) grid.h() / dto.height;
      int cellsX = cellW > 0.0 ? (int) Math.round((dragX - event.x()) / cellW) : 0;
      int cellsZ = cellH > 0.0 ? (int) Math.round((dragY - event.y()) / cellH) : 0;
      dragX = Double.NaN;
      dragY = Double.NaN;
      if (dto != null && (cellsX != 0 || cellsZ != 0)) {
        pan(cellsX * dto.cellSizeChunks, cellsZ * dto.cellSizeChunks);
      }
      return true;
    }
    return false;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (!grid.contains(mouseX, mouseY)) {
      return false;
    }
    if (!grid.scroll(mouseX, mouseY, amount)) {
      zoom(amount > 0 ? -1 : 1);
    }
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.RELEASE || shown == null) {
      return false;
    }
    int step = Math.max(1, RADII[radiusIndex] / 2);
    switch (event.key()) {
      case UiKeys.LEFT:
        pan(-step, 0);
        return true;
      case UiKeys.RIGHT:
        pan(step, 0);
        return true;
      case UiKeys.UP:
        pan(0, -step);
        return true;
      case UiKeys.DOWN:
        pan(0, step);
        return true;
      default:
        return grid.key(event);
    }
  }

  /** Moves the window by whole chunks. */
  void pan(int chunksX, int chunksZ) {
    HeatmapDto dto = shown;
    int fromX = centerX != null ? centerX : dto == null ? 0 : dto.centerChunkX;
    int fromZ = centerZ != null ? centerZ : dto == null ? 0 : dto.centerChunkZ;
    centerX = fromX + chunksX;
    centerZ = fromZ + chunksZ;
    custom = true;
    selectionChanged();
  }

  /** {@code direction} 1 widens the window, -1 narrows it. */
  void zoom(int direction) {
    int next = Math.max(0, Math.min(RADII.length - 1, radiusIndex + direction));
    if (next != radiusIndex) {
      radiusIndex = next;
      custom = true;
      selectionChanged();
    }
  }

  /**
   * The request path for the current map. Until the player moves the window the server picks world, centre and radius;
   * after that they are spelled out.
   */
  public String detailPath() {
    if (mapList.length == 0) {
      return null;
    }
    StringBuilder path = new StringBuilder("/api/v1/heatmaps/").append(encode(mapList[mapIndex].id()));
    if (!custom) {
      return path.toString();
    }
    path.append("?radius=").append(RADII[radiusIndex]);
    if (worldList.length > 0 && worldList[worldIndex].key != null) {
      path.append("&world=").append(encode(worldList[worldIndex].key));
    }
    if (centerX != null && centerZ != null) {
      path.append("&centerChunkX=").append(centerX).append("&centerChunkZ=").append(centerZ);
    }
    return path.toString();
  }

  private void selectionChanged() {
    mapText = mapList.length == 0 ? Tokens.MISSING : mapList[mapIndex].label();
    worldText = worldList.length == 0 ? Tokens.MISSING
        : worldList[worldIndex].name == null ? worldList[worldIndex].key : worldList[worldIndex].name;
    String path = detailPath();
    detail = path == null ? null : sources.api().get(path, HeatmapDto.class, 5_000L);
    detailRevision = -1L;
    cellText = "";
  }

  private void refresh() {
    boolean changed = false;
    if (maps.revision() != mapsRevision) {
      mapsRevision = maps.revision();
      HeatmapSummaryDto[] list = maps.value();
      String keep = mapList.length == 0 ? null : mapList[mapIndex].id();
      mapList = list == null ? new HeatmapSummaryDto[0] : list;
      mapIndex = indexOfMap(keep);
      changed = true;
    }
    if (worlds.revision() != worldsRevision) {
      worldsRevision = worlds.revision();
      WorldDto[] list = worlds.value();
      String keep = worldList.length == 0 ? null : worldList[worldIndex].key;
      worldList = list == null ? new WorldDto[0] : list;
      worldIndex = indexOfWorld(keep);
      changed = true;
    }
    if (changed) {
      selectionChanged();
      if (!picked) {
        probe();
      }
    }
    if (!picked && custom) {
      picked = true;
      probes.clear();
    } else if (!picked && !probes.isEmpty() && unfinishedProbe() == null) {
      pick(mostActive());
    }
    if (detail != null && detail.revision() != detailRevision) {
      detailRevision = detail.revision();
      HeatmapDto dto = detail.value();
      if (dto != null) {
        show(dto);
      }
    }
  }

  private void probe() {
    probes.clear();
    for (int index = 0; index < mapList.length; index++) {
      probes.add(sources.api().get("/api/v1/heatmaps/" + encode(mapList[index].id()), HeatmapDto.class, 5_000L));
    }
  }

  /** A probe still waiting for its first answer, or null once all of them answered. Reading each keeps it fetching. */
  private ApiHandle<HeatmapDto> unfinishedProbe() {
    ApiHandle<HeatmapDto> unfinished = null;
    for (ApiHandle<HeatmapDto> handle : probes) {
      ApiHandle.State state = handle.state();
      if (unfinished == null && (state == ApiHandle.State.IDLE || state == ApiHandle.State.LOADING)) {
        unfinished = handle;
      }
    }
    return unfinished;
  }

  /** Chunks above zero in the shown window, -1 before one arrived. */
  public int activeCells() {
    return shown == null ? -1 : active(shown);
  }

  private static int active(HeatmapDto dto) {
    if (dto.cells == null) {
      return 0;
    }
    int count = 0;
    for (HeatmapCellDto cell : dto.cells) {
      if (cell.score > 0.0) {
        count++;
      }
    }
    return count;
  }

  /** The probed map with the most chunks above zero, the higher peak breaking ties; the first map without data. */
  private int mostActive() {
    int best = mapIndex;
    int bestCells = 0;
    double bestPeak = 0.0;
    for (int index = 0; index < probes.size() && index < mapList.length; index++) {
      HeatmapDto dto = probes.get(index).value();
      if (dto == null || dto.cells == null) {
        continue;
      }
      int active = active(dto);
      if (active > bestCells || active == bestCells && active > 0 && dto.max > bestPeak) {
        best = index;
        bestCells = active;
        bestPeak = dto.max;
      }
    }
    return best;
  }

  private void pick(int index) {
    picked = true;
    probes.clear();
    mapIndex = index;
    selectionChanged();
  }

  private int indexOfMap(String id) {
    for (int index = 0; id != null && index < mapList.length; index++) {
      if (id.equals(mapList[index].id())) {
        return index;
      }
    }
    return 0;
  }

  private int indexOfWorld(String key) {
    for (int index = 0; key != null && index < worldList.length; index++) {
      if (key.equals(worldList[index].key)) {
        return index;
      }
    }
    return 0;
  }

  /** Lays the server's cells into the grid, row-major by chunk z then x. */
  void show(HeatmapDto dto) {
    shown = dto;
    if (!custom) {
      adopt(dto);
    }
    values = cells(dto);
    grid.data(Math.max(0, dto.width), Math.max(0, dto.height), values, (float) dto.min, (float) dto.max);
    rangeText = Format.number(dto.min) + " - " + Format.number(dto.max);
    windowText = chunkLabel + " " + dto.centerChunkX + ", " + dto.centerChunkZ + "   r " + dto.radius;
  }

  /** Takes the server's default window as the starting point for zoom, pan and the world button. */
  private void adopt(HeatmapDto dto) {
    int nearest = 0;
    for (int index = 0; index < RADII.length; index++) {
      if (Math.abs(RADII[index] - dto.radius) < Math.abs(RADII[nearest] - dto.radius)) {
        nearest = index;
      }
    }
    radiusIndex = nearest;
    for (int index = 0; dto.world != null && index < worldList.length; index++) {
      if (dto.world.equals(worldList[index].key)) {
        worldIndex = index;
        worldText = worldList[index].name == null ? worldList[index].key : worldList[index].name;
      }
    }
  }

  private void selectCell(int column, int row) {
    HeatmapDto dto = shown;
    if (dto == null || dto.cells == null) {
      return;
    }
    int size = Math.max(1, dto.cellSizeChunks);
    int chunkX = dto.originChunkX + column * size;
    int chunkZ = dto.originChunkZ + row * size;
    for (HeatmapCellDto cell : dto.cells) {
      if (cell.x == chunkX && cell.z == chunkZ) {
        cellText = chunkLabel + " " + chunkX + ", " + chunkZ + "   " + scoreLabel + " " + Format.number(cell.score)
            + "   " + averageLabel + " " + Format.number(cell.averageScore) + "   " + samplesLabel + " " + cell.samples;
        return;
      }
    }
    cellText = chunkLabel + " " + chunkX + ", " + chunkZ + "   " + Tokens.MISSING;
  }

  /** The cell scores row-major, {@code width * height}; NaN where the server sent no cell. */
  static float[] cells(HeatmapDto dto) {
    int columns = Math.max(0, dto.width);
    int rows = Math.max(0, dto.height);
    int size = Math.max(1, dto.cellSizeChunks);
    float[] grid = new float[columns * rows];
    Arrays.fill(grid, Float.NaN);
    if (dto.cells != null) {
      for (HeatmapCellDto cell : dto.cells) {
        int column = Math.floorDiv(cell.x - dto.originChunkX, size);
        int row = Math.floorDiv(cell.z - dto.originChunkZ, size);
        if (column >= 0 && column < columns && row >= 0 && row < rows) {
          grid[row * columns + column] = (float) cell.score;
        }
      }
    }
    return grid;
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
