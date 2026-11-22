package art.arcane.react.client.screen.load;

import art.arcane.react.api.web.dto.WorldDto;
import art.arcane.react.api.web.heatmap.HeatmapCellDto;
import art.arcane.react.api.web.heatmap.HeatmapDto;
import art.arcane.react.api.web.heatmap.HeatmapSummaryDto;
import art.arcane.react.client.data.ApiClient;
import art.arcane.react.client.data.ApiHandle;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the CHUNK dimension shows: the server's heatmaps and worlds, the window asked of the server, and the grid it
 * answered or a frozen capture. Until the player moves the window the server picks world, centre and radius, and the
 * view opens on the map with the most active chunks. Panning and zooming ask for a new window; nothing is invented.
 */
final class HeatmapView {
  static final int[] RADII = {4, 8, 16, 32, 64, 128};
  static final int DEFAULT_RADIUS_INDEX = 1;
  static final long LIST_MS = 30_000L;
  static final long DETAIL_MS = 5_000L;

  private final ApiClient api;
  private final ApiHandle<HeatmapSummaryDto[]> maps;
  private final ApiHandle<WorldDto[]> worlds;
  private final List<ApiHandle<HeatmapDto>> probes = new ArrayList<>();
  private ApiHandle<HeatmapDto> detail;
  private boolean picked;
  private HeatmapDto live;
  private HeatmapDto frozen;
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
  private String wantedMap;
  private float[] values = new float[0];
  private long revision;
  private long listRevision;

  HeatmapView(ApiClient api) {
    this.api = api;
    maps = api.get("/api/v1/heatmaps", HeatmapSummaryDto[].class, LIST_MS);
    worlds = api.get("/api/v1/worlds", WorldDto[].class, LIST_MS);
  }

  ApiHandle<HeatmapSummaryDto[]> maps() {
    return maps;
  }

  /** The handle a loading grid waits on: the detail once a map is picked, else the first probe still out. */
  ApiHandle<HeatmapDto> waiting() {
    return picked ? detail : unfinishedProbe();
  }

  boolean picked() {
    return picked;
  }

  HeatmapSummaryDto[] mapList() {
    return mapList;
  }

  WorldDto[] worldList() {
    return worldList;
  }

  int mapIndex() {
    return mapIndex;
  }

  int worldIndex() {
    return worldIndex;
  }

  int radius() {
    return RADII[radiusIndex];
  }

  boolean canWiden() {
    return radiusIndex < RADII.length - 1;
  }

  boolean canNarrow() {
    return radiusIndex > 0;
  }

  /** The grid on display: the frozen capture, else the server's last answer. */
  HeatmapDto shown() {
    return frozen != null ? frozen : live;
  }

  boolean frozen() {
    return frozen != null;
  }

  /** Cell scores of {@link #shown()}, row-major; NaN where the server sent no cell. */
  float[] values() {
    return values;
  }

  /** Moves whenever {@link #shown()} changes. */
  long revision() {
    return revision;
  }

  /** Moves whenever the map or world list or the selection in them changes. */
  long listRevision() {
    return listRevision;
  }

  /** Polls the handles; call once a frame. */
  void refresh() {
    boolean changed = false;
    if (maps.revision() != mapsRevision) {
      mapsRevision = maps.revision();
      HeatmapSummaryDto[] list = maps.value();
      String keep = wantedMap != null ? wantedMap : mapList.length == 0 ? null : mapList[mapIndex].id();
      mapList = list == null ? new HeatmapSummaryDto[0] : list;
      mapIndex = indexOfMap(keep);
      if (wantedMap != null && mapIndex >= 0) {
        picked = true;
        wantedMap = null;
      }
      mapIndex = Math.max(0, mapIndex);
      changed = true;
    } else {
      maps.state();
    }
    if (worlds.revision() != worldsRevision) {
      worldsRevision = worlds.revision();
      WorldDto[] list = worlds.value();
      String keep = worldList.length == 0 ? null : worldList[worldIndex].key;
      worldList = list == null ? new WorldDto[0] : list;
      worldIndex = Math.max(0, indexOfWorld(keep));
      changed = true;
    } else {
      worlds.state();
    }
    if (changed) {
      request();
      if (!picked) {
        probe();
      }
      listRevision++;
    }
    if (!picked && custom) {
      picked = true;
      probes.clear();
    } else if (!picked && !probes.isEmpty() && unfinishedProbe() == null) {
      pickMap(mostActive());
    }
    if (detail != null && detail.revision() != detailRevision) {
      detailRevision = detail.revision();
      HeatmapDto dto = detail.value();
      if (dto != null) {
        live(dto);
      }
    } else if (detail != null && picked) {
      detail.state();
    }
  }

  /**
   * The request path for the current map. Until the player moves the window the server picks world, centre and
   * radius; after that they are spelled out.
   */
  String detailPath() {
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

  /** The body that saves the window on display as a heatmap capture. */
  Map<String, Object> captureBody() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("kind", "heatmap");
    Map<String, Object> heatmap = new LinkedHashMap<>();
    HeatmapDto dto = live;
    heatmap.put("id", mapList.length == 0 ? null : mapList[mapIndex].id());
    if (dto != null) {
      if (dto.world != null && !dto.world.isEmpty()) {
        heatmap.put("world", dto.world);
      }
      heatmap.put("centerChunkX", dto.centerChunkX);
      heatmap.put("centerChunkZ", dto.centerChunkZ);
      heatmap.put("radius", dto.radius);
    }
    body.put("heatmap", heatmap);
    return body;
  }

  /** Shows map {@code id} as soon as the list names it. */
  void wantMap(String id) {
    int index = indexOfMap(id);
    if (index >= 0) {
      pickMap(index);
    } else {
      wantedMap = id;
    }
  }

  void pickMap(int index) {
    if (index < 0 || index >= mapList.length) {
      return;
    }
    picked = true;
    probes.clear();
    mapIndex = index;
    thaw();
    request();
    listRevision++;
  }

  void pickWorld(int index) {
    if (index < 0 || index >= worldList.length) {
      return;
    }
    worldIndex = index;
    centerX = null;
    centerZ = null;
    custom = true;
    thaw();
    request();
    listRevision++;
  }

  /** Moves the window by whole chunks. */
  void pan(int chunksX, int chunksZ) {
    HeatmapDto dto = live;
    int fromX = centerX != null ? centerX : dto == null ? 0 : dto.centerChunkX;
    int fromZ = centerZ != null ? centerZ : dto == null ? 0 : dto.centerChunkZ;
    centerX = fromX + chunksX;
    centerZ = fromZ + chunksZ;
    custom = true;
    request();
  }

  /** The step one arrow press pans: half the radius. */
  int panStep() {
    return Math.max(1, RADII[radiusIndex] / 2);
  }

  /** {@code direction} 1 widens the window, -1 narrows it. */
  void zoom(int direction) {
    int next = Math.max(0, Math.min(RADII.length - 1, radiusIndex + direction));
    if (next != radiusIndex) {
      radiusIndex = next;
      custom = true;
      request();
    }
  }

  /** Back to the server's own window. */
  void home() {
    centerX = null;
    centerZ = null;
    radiusIndex = DEFAULT_RADIUS_INDEX;
    custom = false;
    request();
  }

  /** Freezes the grid on a saved capture. */
  void freeze(HeatmapDto dto) {
    if (dto == null) {
      return;
    }
    frozen = dto;
    values = cells(dto);
    revision++;
  }

  /** Back to the live window. */
  void thaw() {
    if (frozen != null) {
      frozen = null;
      values = live == null ? new float[0] : cells(live);
      revision++;
    }
  }

  private void request() {
    String path = detailPath();
    detail = path == null ? null : api.get(path, HeatmapDto.class, DETAIL_MS);
    detailRevision = -1L;
  }

  private void live(HeatmapDto dto) {
    live = dto;
    if (!custom) {
      adopt(dto);
    }
    if (frozen == null) {
      values = cells(dto);
      revision++;
    }
  }

  private void probe() {
    probes.clear();
    for (HeatmapSummaryDto map : mapList) {
      probes.add(api.get("/api/v1/heatmaps/" + encode(map.id()), HeatmapDto.class, DETAIL_MS));
    }
  }

  /** A probe still waiting for its first answer, or null once all of them answered. Reading each keeps it fetching. */
  private ApiHandle<HeatmapDto> unfinishedProbe() {
    ApiHandle<HeatmapDto> unfinished = null;
    for (int index = 0; index < probes.size(); index++) {
      ApiHandle<HeatmapDto> handle = probes.get(index);
      ApiHandle.State state = handle.state();
      if (unfinished == null && (state == ApiHandle.State.IDLE || state == ApiHandle.State.LOADING)) {
        unfinished = handle;
      }
    }
    return unfinished;
  }

  /** Chunks above zero in the shown window, -1 before one arrived. */
  int activeCells() {
    HeatmapDto dto = shown();
    return dto == null ? -1 : active(dto);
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

  private int indexOfMap(String id) {
    for (int index = 0; id != null && index < mapList.length; index++) {
      if (id.equals(mapList[index].id())) {
        return index;
      }
    }
    return -1;
  }

  private int indexOfWorld(String key) {
    for (int index = 0; key != null && index < worldList.length; index++) {
      if (key.equals(worldList[index].key)) {
        return index;
      }
    }
    return -1;
  }

  /** Takes the server's default window as the starting point for zoom, pan and the world list. */
  private void adopt(HeatmapDto dto) {
    int nearest = 0;
    for (int index = 0; index < RADII.length; index++) {
      if (Math.abs(RADII[index] - dto.radius) < Math.abs(RADII[nearest] - dto.radius)) {
        nearest = index;
      }
    }
    radiusIndex = nearest;
    int world = indexOfWorld(dto.world);
    if (world >= 0 && world != worldIndex) {
      worldIndex = world;
      listRevision++;
    }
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

  /** The server's cell at grid {@code column, row} of {@code dto}, or null. */
  static HeatmapCellDto cell(HeatmapDto dto, int column, int row) {
    if (dto == null || dto.cells == null) {
      return null;
    }
    int size = Math.max(1, dto.cellSizeChunks);
    int chunkX = dto.originChunkX + column * size;
    int chunkZ = dto.originChunkZ + row * size;
    for (HeatmapCellDto cell : dto.cells) {
      if (cell.x == chunkX && cell.z == chunkZ) {
        return cell;
      }
    }
    return null;
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
