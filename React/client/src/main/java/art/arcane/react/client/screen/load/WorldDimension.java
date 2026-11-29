package art.arcane.react.client.screen.load;

import art.arcane.react.api.web.dto.OnlinePlayerDto;
import art.arcane.react.api.web.dto.WorldDto;
import art.arcane.react.client.Lang;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.data.Readable;
import art.arcane.react.client.data.Status;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Icon;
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
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Digits;
import art.arcane.react.client.ui.kit.FootStrip;
import art.arcane.react.client.ui.kit.Pane;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.Segments;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * LOAD by world: every world with its pressure mode and tick time, the selected world's tick history against its
 * budget, panic and release thresholds, entity and block entity counts with their icons, and who is online.
 */
public final class WorldDimension extends PaneDimension {
  public static final String ID = "world";
  static final String WORLD_TICK_PREFIX = "world-tick-";
  static final long LIST_MS = 5_000L;
  static final String FEED_OWNER = "console.load.world";
  static final String MEMORY_PANE = "world";
  static final Icon WORLD = Icon.glyph(Glyph.WORLD);
  static final Icon PLAYER = Icon.glyph(Glyph.PLAYER);
  /** The sampler whose value heads the entity list, and the rows under it. */
  static final Kind ENTITY_TOTAL = new Kind("entities", "entities", Icon.glyph(Glyph.ENTITY));
  static final List<Kind> ENTITIES = List.of(
      new Kind("entities-animals", "animals", Icon.entity("minecraft:cow")),
      new Kind("entities-hostile", "hostile", Icon.entity("minecraft:zombie")),
      new Kind("villagers", "villagers", Icon.entity("minecraft:villager")),
      new Kind("projectiles", "projectiles", Icon.item("minecraft:arrow")),
      new Kind("ground-items", "items", Icon.item("minecraft:bundle")),
      new Kind("physics-entities", "physics", Icon.block("minecraft:sand")));
  static final Kind CHUNK_TOTAL = new Kind("chunks", "chunks", Icon.glyph(Glyph.CHUNK));
  static final List<Kind> BLOCKS = List.of(
      new Kind("chunks-force-loaded", "forced", Icon.glyph(Glyph.PIN)),
      new Kind("block-entities", "block_entities", Icon.block("minecraft:chest")),
      new Kind("block-entities-ticking", "ticking", Icon.block("minecraft:furnace")),
      new Kind("hopper", "hoppers", Icon.block("minecraft:hopper")),
      new Kind("redstone", "redstone", Icon.block("minecraft:redstone_wire")),
      new Kind("spawner-spawns", "spawners", Icon.block("minecraft:spawner")));
  private static final int WINDOW_CELL = 28;
  private static final int MIN_CHART = 40;
  private static final int VALUE_W = LoadRows.VALUE_W - 7;
  private static final int UNIT_W = Reserve.text("/min", UiFont.CAPTION);

  private final LoadWindow.Shared window;
  private final ApiHandle<WorldDto[]> worlds;
  private final ApiHandle<OnlinePlayerDto[]> players;
  private final Pane nav = new Pane(PaneRole.NAV, false);
  private final Pane stage = new Pane(PaneRole.STAGE, false);
  private final Pane inspector = new Pane(PaneRole.INSPECTOR, false);
  private final ScrollArea playerScroll = new ScrollArea();
  private final ScrollArea kindScroll = new ScrollArea();
  private final PaneState navState = new PaneState();
  private final PaneState stageState = new PaneState();
  private final PaneState playerState = new PaneState();
  private final LoadChart chart;
  private final Segments windows;
  private final FootStrip strip = new FootStrip();
  private final TextFit fit = new TextFit();
  private final String[] entityLabels = labels(ENTITIES);
  private final String[] blockLabels = labels(BLOCKS);
  private final String[] entityUnits = new String[ENTITIES.size()];
  private final String[] blockUnits = new String[BLOCKS.size()];
  private final String[] entitySuffixes = new String[ENTITIES.size()];
  private final String[] blockSuffixes = new String[BLOCKS.size()];
  private final String entitiesCaption = caption("react.client.load.world.entities");
  private final String blocksCaption = caption("react.client.load.world.blocks");
  private final String budgetLabel = Lang.get("react.client.load.world.budget");
  private final String panicLabel = Lang.get("react.client.load.world.panic");
  private final String releaseLabel = Lang.get("react.client.load.world.release");
  private final String[] thresholdLabels = {budgetLabel, panicLabel, releaseLabel};
  private final String msUnit = Lang.get("react.client.load.unit.ms");
  private final String noWorlds = Lang.get("react.client.load.world.none");
  private final String noPlayers = Lang.get("react.client.load.world.no_players");
  private final String playersLabel = Lang.get("react.client.load.world.players");
  private final List<String> playerNames = new ArrayList<>();
  private WorldDto[] list = new WorldDto[0];
  private String[] worldKeys = new String[0];
  private String[] worldNames = new String[0];
  private String[] worldModes = new String[0];
  private int[] worldStatus = new int[0];
  private String[] tickIds = new String[0];
  private String[] thresholdText = {Tokens.MISSING, Tokens.MISSING, Tokens.MISSING};
  private long worldsRevision = -1L;
  private long playersRevision = -1L;
  private String selected;
  private String pendingSelect;
  private int selectedIndex = -1;
  private String stageTitle = "";
  private String playerCount = "";
  private Route route = Route.of("load", ID);
  private List<Crumb> crumbs = List.of();
  private boolean open;
  private int modeW = -1;
  private int factsY;
  private int listsY;

  public WorldDimension(LoadSources sources, LoadWindow.Shared window) {
    super(sources, Columns.Split.NAV_STAGE_INSPECTOR);
    this.window = window;
    this.worlds = sources.api().get("/api/v1/worlds", WorldDto[].class, LIST_MS);
    this.players = sources.api().get("/api/v1/players", OnlinePlayerDto[].class, LIST_MS);
    this.chart = new LoadChart(sources);
    this.windows = new Segments(LoadWindow.labels(), (int index) -> window.set(LoadWindow.values()[index]));
    nav.title(Lang.get("react.client.load.world.world"));
    nav.meta(Lang.get("react.client.load.world.tick").toUpperCase(Locale.ROOT));
    inspector.title(playersLabel);
  }

  @Override
  public String id() {
    return ID;
  }

  @Override
  public String titleKey() {
    return "react.client.load.dimension.world";
  }

  @Override
  public void opened() {
    open = true;
    if (selected == null && host != null) {
      selected = host.memory().selection(MEMORY_PANE);
    }
    subscribe();
  }

  @Override
  public void closed() {
    open = false;
    sources.feed().subscribe(FEED_OWNER, Set.of());
    chart.close();
  }

  @Override
  public void dispose() {
    chart.close();
  }

  @Override
  public void navigate(Route next) {
    window.set(LoadWindow.parse(next.param("window"), Motion.now()));
    String key = next.param("world");
    if (key != null && !key.isEmpty()) {
      pendingSelect = key;
      select(key);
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

  /** The stream samplers this dimension reads while it shows. */
  public Set<String> samplers() {
    Set<String> ids = new LinkedHashSet<>();
    ids.add(ENTITY_TOTAL.samplerId);
    ids.add(CHUNK_TOTAL.samplerId);
    for (Kind kind : ENTITIES) {
      ids.add(kind.samplerId);
    }
    for (Kind kind : BLOCKS) {
      ids.add(kind.samplerId);
    }
    for (String id : tickIds) {
      ids.add(id);
    }
    return ids;
  }

  /** The committed world key, or null. */
  public String selected() {
    return selected;
  }

  /** {@code minecraft:the_nether} streams as {@code world-tick-minecraft-the_nether}. */
  static String worldTickId(String key) {
    return WORLD_TICK_PREFIX + key.toLowerCase(Locale.ROOT).replace(':', '-').replace('/', '-');
  }

  @Override
  List<Component> parts() {
    return List.of(nav, stage, kindScroll, inspector, playerScroll, windows);
  }

  @Override
  protected void layout() {
    int windowW = WINDOW_CELL * LoadWindow.values().length;
    windows.bounds(toolsW >= windowW ? toolsX + toolsW - windowW : toolsX, toolsY, toolsW >= windowW ? windowW : 0,
        toolsH);
    int top = columns.y();
    int height = columns.h();
    if (visible(0)) {
      place(nav, 0, top, height);
    }
    if (visible(1)) {
      int stageH = footStrip() ? height - FootStrip.HEIGHT - Tokens.GRID : height;
      place(stage, 1, top, stageH);
      strip.bounds(paneX(1), top + stageH + Tokens.GRID, paneW(1), FootStrip.HEIGHT);
      int chartH = Math.max(MIN_CHART, stage.bodyH() * 3 / 10);
      chart.bounds(stage.bodyX() + Tokens.GRID, stage.bodyY() + Tokens.GRID, stage.bodyW() - 2 * Tokens.GRID, chartH);
      factsY = stage.bodyY() + Tokens.GRID + chartH + Tokens.GRID;
      listsY = factsY + Tokens.ROW_FACT + Tokens.GRID;
      kindScroll.bounds(stage.bodyX(), listsY, stage.bodyW(), Math.max(0, stage.y() + stage.h() - listsY));
      kindScroll.contentHeight(Tokens.ROW * (2 + ENTITIES.size() + BLOCKS.size()));
    }
    if (visible(2)) {
      place(inspector, 2, top, height);
      playerScroll.bounds(inspector.bodyX(), inspector.bodyY(), inspector.bodyW(), inspector.bodyH());
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    refresh();
    Theme theme = context.theme();
    windows.selected(window.get().ordinal());
    if (windows.w() > 0) {
      windows.render(draw, context);
    }
    if (modeW < 0) {
      modeW = modeWidth(draw);
    }
    if (visible(0)) {
      renderNav(draw, context, theme);
    }
    if (visible(1)) {
      renderStage(draw, context, theme);
    }
    if (visible(2)) {
      renderPlayers(draw, context, theme);
    } else if (visible(1) && footStrip()) {
      strip.render(draw, context);
    }
  }

  private void renderNav(UiDraw draw, RenderContext context, Theme theme) {
    nav.render(draw, context);
    if (!navState.ready(draw, context, worlds, nav.bodyX(), nav.bodyY(), nav.bodyW(), nav.bodyH())) {
      return;
    }
    if (list.length == 0) {
      navState.empty(draw, context, noWorlds, nav.bodyX(), nav.bodyY(), nav.bodyW());
      return;
    }
    int x = nav.bodyX();
    int w = nav.bodyW();
    int hovered = rowAt(context.mouseX(), context.mouseY());
    int modeRight = x + w - LoadRows.INSET;
    boolean words = modeRight - modeW - LoadRows.STATUS_GLYPH - Tokens.GRID - 2 - VALUE_W - Tokens.GRID - x
        - LoadRows.TEXT_X >= LoadRows.NAME_MIN;
    int valueRight = modeRight - (words ? modeW : 0) - LoadRows.STATUS_GLYPH - Tokens.GRID - 2;
    int nameW = Math.max(0, valueRight - VALUE_W - Tokens.GRID - x - LoadRows.TEXT_X);
    int bottom = nav.bodyY() + nav.bodyH();
    for (int index = 0; index < list.length; index++) {
      int rowY = nav.bodyY() + index * Tokens.ROW;
      if (rowY + Tokens.ROW > bottom) {
        break;
      }
      boolean chosen = index == selectedIndex;
      LoadRows.row(draw, context, x, rowY, w, index == hovered ? 1.0F : 0.0F, chosen ? 1.0F : 0.0F, RowState.NORMAL);
      draw.icon(WORLD, x + LoadRows.INSET, rowY + (Tokens.ROW - LoadRows.ICON) / 2, LoadRows.ICON, theme.sub());
      String name = fit.fit(draw, index, worldNames[index], nameW, UiFont.BODY, chosen);
      draw.text(name, x + LoadRows.TEXT_X, LoadRows.textY(draw, rowY, Tokens.ROW, UiFont.BODY), theme.text(),
          UiFont.BODY, chosen);
      HudFeed.Sample tick = sources.feed().value(tickIds[index]);
      LoadRows.value(draw, tick.display, valueRight, rowY, Tokens.ROW, theme.text(), context.skin().strongValues());
      LoadRows.status(draw, theme, words ? worldModes[index] : "", worldStatus[index], modeRight, rowY, Tokens.ROW);
    }
  }

  private int rowAt(double mouseX, double mouseY) {
    if (!visible(0) || !nav.contains(mouseX, mouseY) || mouseY < nav.bodyY()) {
      return -1;
    }
    int index = (int) Math.floor((mouseY - nav.bodyY()) / Tokens.ROW);
    return index >= 0 && index < list.length ? index : -1;
  }

  private void renderStage(UiDraw draw, RenderContext context, Theme theme) {
    HudFeed.Sample tick = selectedIndex < 0 ? null : sources.feed().value(tickIds[selectedIndex]);
    stage.render(draw, context);
    if (tick != null) {
      int right = stage.x() + stage.w() - Tokens.GRID;
      LoadRows.unit(draw, theme, msUnit, right, stage.y(), Tokens.PANE_HEAD);
      int unitW = draw.textWidth(msUnit, UiFont.CAPTION) + 2;
      Digits.draw(draw, tick.display, right - unitW, LoadRows.textY(draw, stage.y(), Tokens.PANE_HEAD, UiFont.CAPTION),
          theme.text(), UiFont.CAPTION, true);
    }
    if (worlds.value() == null) {
      if (worlds.state() != ApiHandle.State.ERROR) {
        stageState.loading(draw, context, stage.bodyX(), stage.bodyY(), stage.bodyW(), stage.bodyH());
      }
      return;
    }
    chart.show(selectedIndex < 0 ? null : tickIds[selectedIndex], window.get(), msUnit);
    chart.render(draw, context);
    renderThresholds(draw, theme);
    int width = kindScroll.contentWidth();
    kindScroll.begin(draw);
    renderKinds(draw, context, theme, entitiesCaption, ENTITY_TOTAL, ENTITIES, entityLabels, entityUnits,
        entitySuffixes, 0, width);
    renderKinds(draw, context, theme, blocksCaption, CHUNK_TOTAL, BLOCKS, blockLabels, blockUnits, blockSuffixes,
        Tokens.ROW * (1 + ENTITIES.size()), width);
    kindScroll.end(draw);
    kindScroll.render(draw, context);
  }

  private void renderThresholds(UiDraw draw, Theme theme) {
    int cellW = (stage.bodyW() - 2 * Tokens.GRID) / 3;
    for (int index = 0; index < 3; index++) {
      int cellX = stage.bodyX() + Tokens.GRID + index * cellW;
      int textY = LoadRows.textY(draw, factsY, Tokens.ROW_FACT, UiFont.CAPTION);
      draw.text(thresholdLabels[index], cellX, textY, theme.sub(), UiFont.CAPTION);
      int labelW = draw.textWidth(thresholdLabels[index], UiFont.CAPTION);
      draw.text(thresholdText[index], cellX + labelW + Tokens.GRID, LoadRows.textY(draw, factsY, Tokens.ROW_FACT,
          UiFont.BODY), Tokens.MISSING.equals(thresholdText[index]) ? theme.sub() : theme.text(), UiFont.BODY);
    }
  }

  private void renderKinds(UiDraw draw, RenderContext context, Theme theme, String title, Kind total, List<Kind> kinds,
      String[] labels, String[] units, String[] suffixes, int top, int listW) {
    HudFeed.Sample head = sources.feed().value(total.samplerId);
    if (kindScroll.visible(top, top + Tokens.ROW)) {
      LoadRows.section(draw, context, title, head.display, 0, top, listW);
    }
    int valueRight = listW - LoadRows.INSET - UNIT_W;
    int labelW = Math.max(0, valueRight - LoadRows.COUNT_W - Tokens.GRID - LoadRows.TEXT_X);
    for (int index = 0; index < kinds.size(); index++) {
      int rowY = top + Tokens.ROW + index * Tokens.ROW;
      if (!kindScroll.visible(rowY, rowY + Tokens.ROW)) {
        continue;
      }
      Kind kind = kinds.get(index);
      HudFeed.Sample sample = sources.feed().value(kind.samplerId);
      if (sample.suffix != suffixes[index]) {
        suffixes[index] = sample.suffix;
        units[index] = Readable.unit(kind.samplerId, sample.suffix, sources.feed().unit(kind.samplerId));
      }
      draw.icon(kind.icon, LoadRows.INSET, rowY + (Tokens.ROW - LoadRows.ICON) / 2, LoadRows.ICON, theme.sub());
      String label = fit.fit(draw, 100 + index + (kinds == BLOCKS ? 50 : 0), labels[index], labelW, UiFont.BODY,
          false);
      draw.text(label, LoadRows.TEXT_X, LoadRows.textY(draw, rowY, Tokens.ROW, UiFont.BODY), theme.text(),
          UiFont.BODY);
      LoadRows.value(draw, sample.display, valueRight, rowY, Tokens.ROW, theme.text(), context.skin().strongValues());
      if (units[index] != null && !units[index].isEmpty()) {
        LoadRows.unit(draw, theme, units[index], listW - LoadRows.INSET, rowY, Tokens.ROW);
      }
    }
  }

  private void renderPlayers(UiDraw draw, RenderContext context, Theme theme) {
    inspector.meta(playerCount);
    inspector.render(draw, context);
    if (!playerState.ready(draw, context, players, inspector.bodyX(), inspector.bodyY(), inspector.bodyW(),
        inspector.bodyH())) {
      return;
    }
    if (playerNames.isEmpty()) {
      playerState.empty(draw, context, noPlayers, inspector.bodyX(), inspector.bodyY(), inspector.bodyW());
      return;
    }
    playerScroll.contentHeight(playerNames.size() * Tokens.ROW);
    int width = playerScroll.contentWidth();
    playerScroll.begin(draw);
    for (int index = 0; index < playerNames.size(); index++) {
      int rowY = index * Tokens.ROW;
      if (!playerScroll.visible(rowY, rowY + Tokens.ROW)) {
        continue;
      }
      draw.icon(PLAYER, LoadRows.INSET, rowY + (Tokens.ROW - LoadRows.ICON) / 2, LoadRows.ICON, theme.sub());
      String name = fit.fit(draw, 200 + index, playerNames.get(index), width - LoadRows.TEXT_X - LoadRows.INSET,
          UiFont.BODY, false);
      draw.text(name, LoadRows.TEXT_X, LoadRows.textY(draw, rowY, Tokens.ROW, UiFont.BODY), theme.text(), UiFont.BODY);
    }
    playerScroll.end(draw);
    playerScroll.render(draw, context);
  }

  private int modeWidth(UiDraw draw) {
    int widest = 0;
    for (String mode : new String[] {"normal", "pressure", "panic"}) {
      widest = Math.max(widest, draw.textWidth(Lang.get("react.client.load.world.mode." + mode), UiFont.CAPTION));
    }
    return widest;
  }

  private void refresh() {
    if (worlds.revision() != worldsRevision) {
      worldsRevision = worlds.revision();
      rebuildWorlds(worlds.value());
    }
    if (players.revision() != playersRevision) {
      playersRevision = players.revision();
      playerNames.clear();
      OnlinePlayerDto[] online = players.value();
      if (online != null) {
        for (OnlinePlayerDto player : online) {
          if (player != null && player.name() != null) {
            playerNames.add(player.name());
          }
        }
        playerNames.sort(String.CASE_INSENSITIVE_ORDER);
      }
      playerCount = online == null ? "" : Format.count(playerNames.size());
      strip.clear();
      strip.add(playersLabel, playerCount);
      for (int index = 0; index < playerNames.size() && index < 3 * 4 - 1; index++) {
        strip.add("", playerNames.get(index));
      }
    }
  }

  private void rebuildWorlds(WorldDto[] value) {
    list = value == null ? new WorldDto[0] : value;
    int count = list.length;
    worldKeys = new String[count];
    worldNames = new String[count];
    worldModes = new String[count];
    worldStatus = new int[count];
    String[] ticks = new String[count];
    for (int index = 0; index < count; index++) {
      WorldDto world = list[index];
      worldKeys[index] = world.key == null ? "" : world.key;
      worldNames[index] = LoadRows.worldName(worldKeys[index], world.name);
      worldModes[index] = mode(world.pressureMode);
      worldStatus[index] = Status.pressureMode(world.pressureMode);
      ticks[index] = worldTickId(worldKeys[index]);
    }
    boolean changed = !Arrays.equals(ticks, tickIds);
    tickIds = ticks;
    if (pendingSelect != null && indexOf(pendingSelect) >= 0) {
      selected = pendingSelect;
      pendingSelect = null;
    }
    if ((selected == null || indexOf(selected) < 0) && pendingSelect == null && count > 0) {
      selected = worldKeys[0];
    }
    selectedIndex = indexOf(selected);
    rebuildStage();
    if (changed) {
      subscribe();
    }
  }

  private String mode(String pressureMode) {
    if (pressureMode == null) {
      return Tokens.MISSING;
    }
    String key = "react.client.load.world.mode." + pressureMode.toLowerCase(Locale.ROOT);
    String text = Lang.get(key);
    return key.equals(text) ? Format.title(pressureMode.toLowerCase(Locale.ROOT)) : text;
  }

  private void rebuildStage() {
    if (selectedIndex < 0) {
      stageTitle = "";
      stage.title(stageTitle);
      thresholdText = new String[] {Tokens.MISSING, Tokens.MISSING, Tokens.MISSING};
      route = Route.of("load", ID);
      crumbs = List.of();
      return;
    }
    WorldDto world = list[selectedIndex];
    stageTitle = worldNames[selectedIndex];
    stage.title(stageTitle);
    thresholdText = new String[] {threshold(world.budgetMs), threshold(world.panicMs), threshold(world.releaseMs)};
    route = Route.of("load", ID).with("world", selected);
    crumbs = List.of(new Crumb(worldNames[selectedIndex], route));
  }

  private String threshold(double ms) {
    return ms > 0.0 ? Format.number(ms) + " " + msUnit : Tokens.MISSING;
  }

  private void subscribe() {
    if (open) {
      sources.feed().subscribe(FEED_OWNER, samplers());
    }
  }

  /** Commits world {@code key}; remembered for the session. */
  public void select(String key) {
    if (key == null) {
      return;
    }
    selected = key;
    if (host != null) {
      host.memory().selection(MEMORY_PANE, key);
    }
    selectedIndex = indexOf(key);
    rebuildStage();
  }

  private int indexOf(String key) {
    if (key == null) {
      return -1;
    }
    for (int index = 0; index < worldKeys.length; index++) {
      if (worldKeys[index].equals(key)) {
        return index;
      }
    }
    return -1;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (windows.mouse(event) || navState.mouse(event) || playerState.mouse(event)) {
      return true;
    }
    if (visible(1) && kindScroll.mouse(event) || visible(2) && playerScroll.mouse(event)) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && event.button() == UiKeys.MOUSE_LEFT) {
      int index = rowAt(event.x(), event.y());
      if (index >= 0) {
        select(worldKeys[index]);
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return visible(1) && kindScroll.scroll(mouseX, mouseY, amount)
        || visible(2) && playerScroll.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() != UiKeyEvent.Action.RELEASE && worldKeys.length > 0
        && (event.key() == UiKeys.UP || event.key() == UiKeys.DOWN)) {
      int from = Math.max(0, selectedIndex);
      int next = Math.max(0, Math.min(worldKeys.length - 1, from + (event.key() == UiKeys.UP ? -1 : 1)));
      select(worldKeys[next]);
      return true;
    }
    return depthKey(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return false;
  }

  @Override
  public void index(PaletteSink sink) {
    WorldDto[] latest = worlds.value();
    if (latest == null) {
      return;
    }
    for (WorldDto world : latest) {
      if (world == null || world.key == null) {
        continue;
      }
      String key = world.key;
      String name = LoadRows.worldName(key, world.name);
      String tickId = worldTickId(key);
      sink.add(new PaletteEntry(PaletteEntry.Kind.WORLD, "world:" + key, name,
          () -> sources.feed().value(tickId).display, () -> go(Route.of("load", ID).with("world", key)), null));
    }
  }

  @Override
  public String qa(String command, String[] args) {
    if (!"world-state".equals(command)) {
      return null;
    }
    StringBuilder out = new StringBuilder("worlds=").append(list.length).append(" selected=").append(selected)
        .append(" players=").append(playerNames.size());
    for (int index = 0; index < list.length; index++) {
      out.append(' ').append(worldKeys[index]).append(':').append(worldModes[index]).append(':')
          .append(sources.feed().value(tickIds[index]).display);
    }
    out.append(" entities=").append(sources.feed().value(ENTITY_TOTAL.samplerId).display);
    return out.toString();
  }

  private static String[] labels(List<Kind> kinds) {
    String[] labels = new String[kinds.size()];
    for (int index = 0; index < kinds.size(); index++) {
      labels[index] = Lang.get("react.client.load.world." + kinds.get(index).labelKey);
    }
    return labels;
  }

  private static String caption(String key) {
    return Lang.get(key).toUpperCase(Locale.ROOT);
  }

  /** One counted kind: the sampler that counts it, its label, and its icon. */
  record Kind(String samplerId, String labelKey, Icon icon) {
  }
}
