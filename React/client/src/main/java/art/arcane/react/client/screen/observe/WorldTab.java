package art.arcane.react.client.screen.observe;

import art.arcane.react.api.web.dto.OnlinePlayerDto;
import art.arcane.react.api.web.dto.WorldDto;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.data.Status;
import art.arcane.react.client.screen.Loading;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.Table;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Worlds with their pressure mode and tick time, entity and block entity counts by kind, and who is online. */
public final class WorldTab extends ObserveTab {
  static final String WORLD_TICK_PREFIX = "world-tick-";
  static final int MAX_WORLD_ROWS = 5;
  static final Icon WORLD = Icon.glyph(Glyph.WORLD);
  static final Icon PLAYER = Icon.glyph(Glyph.PLAYER);
  /** Entity rows: sampler id, label key, and the entity whose icon stands for the kind. */
  static final List<Kind> ENTITIES = List.of(
      new Kind("entities", "total", Icon.glyph(Glyph.ENTITY)),
      new Kind("entities-animals", "animals", Icon.entity("minecraft:cow")),
      new Kind("entities-hostile", "hostile", Icon.entity("minecraft:zombie")),
      new Kind("villagers", "villagers", Icon.entity("minecraft:villager")),
      new Kind("projectiles", "projectiles", Icon.item("minecraft:arrow")),
      new Kind("ground-items", "items", Icon.item("minecraft:bundle")),
      new Kind("physics-entities", "physics", Icon.block("minecraft:sand")));
  /** Chunk and block entity rows: sampler id, label key, and the block whose icon stands for the kind. */
  static final List<Kind> BLOCKS = List.of(
      new Kind("chunks", "chunks", Icon.glyph(Glyph.CHUNK)),
      new Kind("chunks-force-loaded", "forced", Icon.glyph(Glyph.PIN)),
      new Kind("block-entities", "block_entities", Icon.block("minecraft:chest")),
      new Kind("block-entities-ticking", "ticking", Icon.block("minecraft:furnace")),
      new Kind("hopper", "hoppers", Icon.block("minecraft:hopper")),
      new Kind("redstone", "redstone", Icon.block("minecraft:redstone_wire")),
      new Kind("spawner-spawns", "spawners", Icon.block("minecraft:spawner")));

  private final String entitiesLabel = caption("react.client.observe.world.entities");
  private final String blocksLabel = caption("react.client.observe.world.blocks");
  private final String playersLabel = caption("react.client.observe.world.players");
  private final String noPlayers = label("react.client.observe.world.no_players");
  private final String[] entityLabels = labels(ENTITIES);
  private final String[] blockLabels = labels(BLOCKS);
  private final ApiHandle<WorldDto[]> worlds;
  private final ApiHandle<OnlinePlayerDto[]> players;
  private final Table table = held(new Table(List.of(
      new Table.Column(caption("react.client.observe.world.world"), 3, 0, Table.Align.LEFT),
      new Table.Column(caption("react.client.observe.world.mode"), 2, 0, Table.Align.LEFT),
      new Table.Column(caption("react.client.observe.world.budget"), 1, 0, Table.Align.RIGHT),
      new Table.Column(caption("react.client.observe.world.tick"), 1, 0, Table.Align.RIGHT))));
  private final List<String> playerNames = new ArrayList<>();
  private final Table.Cells cells;
  private String[][] worldCells = new String[0][];
  private int[] worldStatus = new int[0];
  private String[] worldTickIds = new String[0];
  private long worldsRevision = -1L;
  private long playersRevision = -1L;
  private int listsY;
  private int columnWidth;

  public WorldTab() {
    this(Sources.live());
  }

  public WorldTab(Sources sources) {
    super(sources, "world", Glyph.WORLD);
    worlds = sources.api().get("/api/v1/worlds", WorldDto[].class, 5_000L);
    players = sources.api().get("/api/v1/players", OnlinePlayerDto[].class, 5_000L);
    cells = new Table.Cells() {
      @Override
      public String text(int row, int column) {
        if (column == 3) {
          HudFeed.Sample sample = feed().value(worldTickIds[row]);
          return sample.display;
        }
        return worldCells[row][column];
      }

      @Override
      public int status(int row, int column) {
        return column == 1 ? worldStatus[row] : 0;
      }

      @Override
      public Icon icon(int row, int column) {
        return column == 0 ? WORLD : null;
      }
    };
  }

  @Override
  protected Set<String> samplers() {
    Set<String> ids = new LinkedHashSet<>();
    for (Kind kind : ENTITIES) {
      ids.add(kind.samplerId);
    }
    for (Kind kind : BLOCKS) {
      ids.add(kind.samplerId);
    }
    for (String id : worldTickIds) {
      ids.add(id);
    }
    return ids;
  }

  @Override
  protected void layout() {
    layoutTable();
  }

  private void layoutTable() {
    int rows = Math.max(1, Math.min(MAX_WORLD_ROWS, worldCells.length));
    table.bounds(x, y, w, (rows + 1) * ROW);
    listsY = y + (rows + 1) * ROW + Tokens.GUTTER;
    columnWidth = columnW(4);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    refresh();
    if (Loading.gate(draw, worlds, x, y, w, table.h(), theme, context.nowMs())) {
      table.render(draw, context);
    }
    renderKinds(draw, context, theme, entitiesLabel, ENTITIES, entityLabels, x);
    renderKinds(draw, context, theme, blocksLabel, BLOCKS, blockLabels, columnX(4));
    renderPlayers(draw, context, theme, columnX(8));
  }

  private void renderKinds(UiDraw draw, RenderContext context, Theme theme, String title, List<Kind> kinds,
      String[] labels, int left) {
    section(draw, title, left, listsY, columnWidth, context.skin(), theme);
    int rowY = listsY + ROW + 2;
    for (int index = 0; index < kinds.size() && rowY + ROW <= y + h + 1; index++) {
      Kind kind = kinds.get(index);
      HudFeed.Sample sample = feed().value(kind.samplerId);
      iconRow(draw, kind.icon, labels[index], sample.display, sample.suffix, 0, left, rowY, columnWidth, theme);
      rowY += ROW;
    }
  }

  private void renderPlayers(UiDraw draw, RenderContext context, Theme theme, int left) {
    int width = x + w - left;
    section(draw, playersLabel, left, listsY, width, context.skin(), theme);
    if (!Loading.gate(draw, players, left, listsY + ROW, width, y + h - listsY - ROW, theme, context.nowMs())) {
      return;
    }
    int rowY = listsY + ROW + 2;
    if (playerNames.isEmpty()) {
      draw.text(noPlayers, left, rowY + 3, theme.sub(), UiFont.CAPTION);
      return;
    }
    for (int index = 0; index < playerNames.size() && rowY + ROW <= y + h + 1; index++) {
      draw.icon(PLAYER, left, rowY + (ROW - ICON) / 2, ICON, theme.sub());
      draw.text(playerNames.get(index), left + ICON + 5, rowY + (ROW - draw.lineHeight(UiFont.BODY)) / 2,
          theme.text(), UiFont.BODY);
      rowY += ROW;
    }
  }

  private void refresh() {
    if (worlds.revision() != worldsRevision) {
      worldsRevision = worlds.revision();
      rebuildWorlds(worlds.value());
    }
    if (players.revision() != playersRevision) {
      playersRevision = players.revision();
      playerNames.clear();
      OnlinePlayerDto[] list = players.value();
      if (list != null) {
        for (OnlinePlayerDto player : list) {
          playerNames.add(player.name());
        }
        playerNames.sort(String.CASE_INSENSITIVE_ORDER);
      }
    }
  }

  private void rebuildWorlds(WorldDto[] list) {
    WorldDto[] rows = list == null ? new WorldDto[0] : list;
    String[][] text = new String[rows.length][];
    int[] status = new int[rows.length];
    String[] tickIds = new String[rows.length];
    for (int index = 0; index < rows.length; index++) {
      WorldDto world = rows[index];
      String mode = world.pressureMode == null ? Tokens.MISSING
          : known("react.client.observe.world.mode.", world.pressureMode);
      text[index] = new String[] {world.name == null ? world.key : world.name, mode,
          world.budgetMs > 0.0 ? Format.number(world.budgetMs) : Tokens.MISSING, null};
      status[index] = Status.pressureMode(world.pressureMode);
      tickIds[index] = worldTickId(world.key == null ? "" : world.key);
    }
    worldCells = text;
    worldStatus = status;
    boolean idsChanged = !Arrays.equals(tickIds, worldTickIds);
    worldTickIds = tickIds;
    table.rows(rows.length, cells);
    layoutTable();
    if (idsChanged) {
      feed().subscribe(owner(), samplers());
    }
  }

  /** {@code minecraft:the_nether} streams as {@code world-tick-minecraft-the_nether}. */
  static String worldTickId(String key) {
    return WORLD_TICK_PREFIX + key.toLowerCase(Locale.ROOT).replace(':', '-').replace('/', '-');
  }

  private static String[] labels(List<Kind> kinds) {
    String[] labels = new String[kinds.size()];
    for (int index = 0; index < kinds.size(); index++) {
      labels[index] = label("react.client.observe.world." + kinds.get(index).labelKey);
    }
    return labels;
  }

  /** One counted kind: the sampler that counts it, its label, and its icon. */
  record Kind(String samplerId, String labelKey, Icon icon) {
  }
}
