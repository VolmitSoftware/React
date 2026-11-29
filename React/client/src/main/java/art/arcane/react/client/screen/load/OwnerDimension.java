package art.arcane.react.client.screen.load;

import art.arcane.react.api.web.dto.OwnerCostDto;
import art.arcane.react.client.Lang;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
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
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Facts;
import art.arcane.react.client.ui.kit.FootStrip;
import art.arcane.react.client.ui.kit.Inspector;
import art.arcane.react.client.ui.kit.Pane;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.Segments;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * LOAD by owner: every plugin or mod ranked by what it costs the server thread, the selected one's history and its
 * cost by kind of work, and the hovered one's numbers with PROFILE and PIN. The KIND segments re-rank by one kind.
 */
public final class OwnerDimension extends PaneDimension {
  public static final String ID = "owner";
  static final String PATH = "/api/v1/owners/cost";
  static final long COST_MS = 2_000L;
  static final String FEED_OWNER = "console.load.owner";
  static final String MEMORY_PANE = "owner";
  private static final int WINDOW_CELL = 28;
  private static final int FACT_ROWS = 4;
  private static final int MIN_CHART = 40;
  /** A foot strip fact cell: a short caption beside a cost such as {@code 12.34 ms/s}. */
  private static final int FACT_CELL = Reserve.text("Recent", UiFont.CAPTION) + Reserve.text("12.34 ms/s")
      + 3 * Tokens.GRID;

  private final LoadWindow.Shared window;
  private final ApiHandle<OwnerCostDto> cost;
  private final Pane nav = new Pane(PaneRole.NAV, false);
  private final Pane stage = new Pane(PaneRole.STAGE, false);
  private final Inspector<String> inspector = new Inspector<>(true);
  private final ScrollArea navScroll = new ScrollArea();
  private final PaneState navState = new PaneState();
  private final PaneState stageState = new PaneState();
  private final LoadChart chart;
  private final Segments kinds;
  private final Segments windows;
  private final Facts facts = new Facts();
  private final FootStrip strip = new FootStrip();
  private final Button profile;
  private final Button pin;
  private final TextFit fit = new TextFit();
  private final List<String> kindIds = new ArrayList<>();
  private final List<String> shownOrder = new ArrayList<>();
  private final Map<String, String> costById = new HashMap<>();
  private final String allLabel = Lang.get("react.client.load.owner.all");
  private final String unitText = Lang.get("react.client.load.unit.ms_per_second");
  private final String idleText = Lang.get("react.client.load.owner.idle");
  private final String noneText = Lang.get("react.client.load.owner.none");
  private final String kindCaption = Lang.get("react.client.load.owner.kinds").toUpperCase(Locale.ROOT);
  private final String costLabel = Lang.get("react.client.load.owner.cost");
  private final String shareLabel = Lang.get("react.client.load.owner.share");
  private final String recentLabel = Lang.get("react.client.load.owner.recent");
  private final String callsLabel = Lang.get("react.client.load.owner.calls");
  private final String noHistoryText = Lang.get("react.client.load.owner.no_history");
  private final String noKindsText = Lang.get("react.client.load.owner.no_kinds");
  private OwnerCostDto dto;
  private long costRevision = -1L;
  private boolean measuring;
  private String[] ids = new String[0];
  private String[] names = new String[0];
  private String[] samplerIds = new String[0];
  private String[] valueText = new String[0];
  private String[] shareText = new String[0];
  private String[] recentText = new String[0];
  private String[] callsText = new String[0];
  private float[] shares = new float[0];
  private Icon[] icons = new Icon[0];
  private OwnerCostDto.OwnerDto[] ranked = new OwnerCostDto.OwnerDto[0];
  private String totalText = Tokens.MISSING;
  private String navMeta = "";
  private String serverWindowText = "";
  private String selected;
  private String pendingSelect;
  private int selectedRank = -1;
  private String[] breakdownLabels = new String[0];
  private String[] breakdownValues = new String[0];
  private String[] breakdownIds = new String[0];
  private float[] breakdownShares = new float[0];
  private String stageTitle = "";
  private String stageMeta = "";
  private String inspected;
  private long inspectedRevision = -1L;
  private String refusal = "";
  private List<Crumb> crumbs = List.of();
  private Route route = Route.of("load", ID);
  private boolean open;
  private int rowsTop;
  private int rowsW;
  private int stageRowsTop;
  private int stageBottom;
  private int refusalY;

  public OwnerDimension(LoadSources sources, LoadWindow.Shared window) {
    super(sources, Columns.Split.NAV_STAGE_INSPECTOR);
    this.window = window;
    this.cost = sources.api().get(PATH, OwnerCostDto.class, COST_MS);
    this.chart = new LoadChart(sources);
    this.kinds = new Segments(List.of(allLabel), (int index) -> rank(true));
    this.windows = new Segments(LoadWindow.labels(), (int index) -> window.set(LoadWindow.values()[index]));
    this.profile = new Button(Lang.get("react.client.load.owner.profile"), Glyph.PROFILER, this::profile);
    this.pin = new Button(Lang.get("react.client.load.owner.pin"), Glyph.PIN, this::pin);
    facts.reserve(FACT_ROWS);
  }

  @Override
  public String id() {
    return ID;
  }

  @Override
  public String titleKey() {
    return "react.client.load.dimension.owner";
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
    LoadWindow named = LoadWindow.parse(next.param("window"), Motion.now());
    window.set(named);
    String owner = next.param("owner");
    if (owner != null && !owner.isEmpty()) {
      pendingSelect = owner;
      select(owner);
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

  /** Owner ids in the order shown. */
  public List<String> rankedIds() {
    return Arrays.asList(ids);
  }

  /** The committed owner, or null. */
  public String selected() {
    return selected;
  }

  /** The kind the ranking uses, null for all. */
  public String kind() {
    int index = kinds.selected();
    return index <= 0 || index > kindIds.size() ? null : kindIds.get(index - 1);
  }

  /** Selects kind segment {@code index} (0 for all). */
  public void kind(int index) {
    kinds.select(Math.max(0, Math.min(kinds.labels().size() - 1, index)));
  }

  public boolean measuring() {
    return measuring;
  }

  /** The value text of rank {@code rank}, as the list prints it. */
  public String valueAt(int rank) {
    return rank >= 0 && rank < valueText.length ? valueText[rank] : Tokens.MISSING;
  }

  @Override
  List<Component> parts() {
    return List.of(nav, navScroll, stage, kinds, inspector, profile, pin, windows);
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
      navScroll.bounds(nav.bodyX(), nav.bodyY(), nav.bodyW(), nav.bodyH());
    }
    if (visible(1)) {
      int factRows = paneW(1) >= 4 * FACT_CELL ? 1 : 2;
      int stripH = factRows * Tokens.ROW_FACT + Tokens.GRID + Tokens.ROW_CONTROL;
      int stageH = footStrip() ? height - stripH - Tokens.GRID : height;
      place(stage, 1, top, stageH);
      strip.factRows(factRows);
      strip.bounds(paneX(1), top + stageH + Tokens.GRID, paneW(1), stripH);
      int chartH = Math.max(MIN_CHART, stage.bodyH() * 3 / 8);
      chart.bounds(stage.bodyX() + Tokens.GRID, stage.bodyY() + Tokens.GRID, stage.bodyW() - 2 * Tokens.GRID, chartH);
      int kindY = stage.bodyY() + Tokens.GRID + chartH + Tokens.GRID;
      kinds.bounds(stage.bodyX() + Tokens.GRID, kindY, stage.bodyW() - 2 * Tokens.GRID, Tokens.ROW_CONTROL);
      stageRowsTop = kindY + Tokens.ROW_CONTROL + Tokens.GRID + Tokens.ROW;
      stageBottom = stage.y() + stage.h();
    }
    if (visible(2)) {
      place(inspector, 2, top, height);
      facts.bounds(inspector.bodyX(), inspector.bodyY() + Tokens.GRID, inspector.bodyW(), facts.height());
      refusalY = inspector.footY() - Tokens.ROW_FACT;
      buttons(inspector.bodyX() + Tokens.GRID, inspector.footY(), inspector.bodyW() - 2 * Tokens.GRID,
          Tokens.ROW_CONTROL);
    } else if (visible(1) && footStrip()) {
      refusalY = -1;
      buttons(strip.x() + Tokens.GRID, strip.y() + strip.h() - Tokens.ROW_CONTROL, strip.w() - 2 * Tokens.GRID,
          Tokens.ROW_CONTROL);
    } else {
      refusalY = -1;
      profile.bounds(0, 0, 0, 0);
      pin.bounds(0, 0, 0, 0);
    }
  }

  private void buttons(int x, int y, int w, int h) {
    int half = (w - Tokens.GRID) / 2;
    profile.bounds(x, y, half, h);
    pin.bounds(x + half + Tokens.GRID, y, w - half - Tokens.GRID, h);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    refresh();
    Theme theme = context.theme();
    renderTools(draw, context, theme);
    if (visible(0)) {
      renderNav(draw, context, theme);
    }
    if (visible(1)) {
      renderStage(draw, context, theme);
    }
    if (visible(2)) {
      renderInspector(draw, context, theme);
    } else if (visible(1) && footStrip()) {
      renderStrip(draw, context);
    }
  }

  private void renderTools(UiDraw draw, RenderContext context, Theme theme) {
    windows.selected(window.get().ordinal());
    if (windows.w() <= 0) {
      return;
    }
    windows.render(draw, context);
    if (!serverWindowText.isEmpty()) {
      int textW = draw.textWidth(serverWindowText, UiFont.CAPTION);
      int right = windows.x() - Tokens.PAD;
      if (right - textW >= toolsX) {
        draw.text(serverWindowText, right - textW, LoadRows.textY(draw, toolsY, toolsH, UiFont.CAPTION), theme.sub(),
            UiFont.CAPTION);
      }
    }
  }

  private void renderNav(UiDraw draw, RenderContext context, Theme theme) {
    nav.render(draw, context);
    if (!navState.ready(draw, context, cost, nav.bodyX(), nav.bodyY(), nav.bodyW(), nav.bodyH())) {
      return;
    }
    if (ids.length == 0) {
      navState.empty(draw, context, noneText, nav.bodyX(), nav.bodyY(), nav.bodyW());
      return;
    }
    navScroll.contentHeight(ids.length * Tokens.ROW);
    int width = navScroll.contentWidth();
    rowsW = width;
    rowsTop = nav.bodyY();
    boolean pointerIn = navScroll.contains(context.mouseX(), context.mouseY());
    int hovered = pointerIn ? rankAt(context.mouseY()) : -1;
    if (hovered >= 0) {
      inspector.preview(ids[hovered]);
    } else {
      inspector.leave(context.nowMs());
    }
    navScroll.begin(draw);
    int barW = width - LoadRows.INSET - LoadRows.BAR_W - Tokens.GRID - LoadRows.VALUE_W - Tokens.GRID
        - LoadRows.TEXT_X >= LoadRows.NAME_MIN ? LoadRows.BAR_W : 0;
    int barX = width - LoadRows.INSET - barW;
    int valueRight = barW > 0 ? barX - Tokens.GRID : barX;
    int nameW = Math.max(0, valueRight - LoadRows.VALUE_W - Tokens.GRID - LoadRows.TEXT_X);
    for (int rank = 0; rank < ids.length; rank++) {
      int rowY = rank * Tokens.ROW;
      if (!navScroll.visible(rowY, rowY + Tokens.ROW)) {
        continue;
      }
      boolean chosen = rank == selectedRank;
      RowState state = shares[rank] <= 0.0F ? RowState.OFF : RowState.NORMAL;
      LoadRows.row(draw, context, 0, rowY, width, rank == hovered ? 1.0F : 0.0F, chosen ? 1.0F : 0.0F, state);
      draw.icon(icons[rank], LoadRows.INSET, rowY + (Tokens.ROW - LoadRows.ICON) / 2, LoadRows.ICON, theme.sub());
      int ink = state == RowState.OFF ? theme.sub() : theme.text();
      String name = fit.fit(draw, rank, names[rank], nameW, UiFont.BODY, chosen);
      draw.text(name, LoadRows.TEXT_X, LoadRows.textY(draw, rowY, Tokens.ROW, UiFont.BODY), ink, UiFont.BODY, chosen);
      LoadRows.value(draw, valueText[rank], valueRight, rowY, Tokens.ROW, ink, context.skin().strongValues());
      if (barW > 0) {
        LoadRows.share(draw, theme, barX, rowY, Tokens.ROW, barW, shares[rank],
            rank < Tokens.SERIES_COUNT ? Tokens.series(theme, rank) : Tokens.seriesOther(theme));
      }
    }
    navScroll.end(draw);
    navScroll.render(draw, context);
  }

  private int rankAt(double mouseY) {
    int rank = (int) Math.floor((mouseY - nav.bodyY() + navScroll.offset()) / Tokens.ROW);
    return rank >= 0 && rank < ids.length ? rank : -1;
  }

  private void renderStage(UiDraw draw, RenderContext context, Theme theme) {
    stage.render(draw, context);
    if (dto == null) {
      if (cost.state() != ApiHandle.State.ERROR) {
        stageState.loading(draw, context, stage.bodyX(), stage.bodyY(), stage.bodyW(), stage.bodyH());
      }
      return;
    }
    chart.show(selectedRank < 0 ? null : samplerIds[selectedRank], window.get(), unitText);
    chart.render(draw, context);
    kinds.render(draw, context);
    int x = stage.bodyX();
    int w = stage.bodyW();
    LoadRows.section(draw, context, kindCaption, stageMeta, x, stageRowsTop - Tokens.ROW, w);
    if (breakdownLabels.length == 0) {
      draw.text(noKindsText, x + LoadRows.INSET, LoadRows.textY(draw, stageRowsTop, Tokens.ROW, UiFont.BODY),
          theme.sub(), UiFont.BODY);
      return;
    }
    String kind = kind();
    int barX = x + w - LoadRows.INSET - LoadRows.BAR_W;
    int valueRight = barX - Tokens.GRID;
    int labelW = Math.max(0, valueRight - LoadRows.VALUE_W - x - 2 * LoadRows.INSET);
    for (int index = 0; index < breakdownLabels.length; index++) {
      int rowY = stageRowsTop + index * Tokens.ROW;
      if (rowY + Tokens.ROW > stageBottom) {
        break;
      }
      boolean chosen = breakdownIds[index].equals(kind);
      LoadRows.row(draw, context, x, rowY, w, 0.0F, chosen ? 1.0F : 0.0F, RowState.NORMAL);
      String label = fit.fit(draw, 1_000 + index, breakdownLabels[index], labelW, UiFont.BODY, chosen);
      draw.text(label, x + LoadRows.INSET, LoadRows.textY(draw, rowY, Tokens.ROW, UiFont.BODY), theme.text(),
          UiFont.BODY, chosen);
      LoadRows.value(draw, breakdownValues[index], valueRight, rowY, Tokens.ROW, theme.text(),
          context.skin().strongValues());
      LoadRows.share(draw, theme, barX, rowY, Tokens.ROW, LoadRows.BAR_W, breakdownShares[index],
          Tokens.series(theme, Math.min(index, Tokens.SERIES_COUNT - 1)));
    }
  }

  private void renderInspector(UiDraw draw, RenderContext context, Theme theme) {
    inspect(context.nowMs());
    inspector.render(draw, context);
    facts.render(draw, context);
    if (!refusal.isEmpty() && refusalY > 0) {
      draw.text(refusal, inspector.bodyX() + Tokens.GRID, LoadRows.textY(draw, refusalY, Tokens.ROW_FACT,
          UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    }
    profile.render(draw, context);
    pin.render(draw, context);
  }

  private void renderStrip(UiDraw draw, RenderContext context) {
    inspect(context.nowMs());
    strip.render(draw, context);
    profile.render(draw, context);
    pin.render(draw, context);
  }

  /** Fills the inspector or the strip for the owner it shows, only when that owner or the data changed. */
  private void inspect(long nowMs) {
    String shown = inspector.shown(nowMs);
    if (shown == null) {
      shown = selected;
    }
    if (equal(shown, inspected) && inspectedRevision == costRevision) {
      return;
    }
    inspected = shown;
    inspectedRevision = costRevision;
    int rank = indexOf(shown);
    facts.clear();
    strip.clear();
    if (rank < 0) {
      inspector.title("");
      inspector.meta("");
      profile.enabled(false);
      pin.enabled(false);
      refusal = "";
      return;
    }
    inspector.title(names[rank]);
    inspector.meta("");
    String costValue = valueText[rank] + " " + unitText;
    String recentValue = recentText[rank] + " " + unitText;
    facts.add(costLabel, costValue);
    facts.add(shareLabel, shareText[rank]);
    facts.add(recentLabel, recentValue);
    facts.add(callsLabel, callsText[rank]);
    strip.add(costLabel, costValue);
    strip.add(shareLabel, shareText[rank]);
    strip.add(recentLabel, recentValue);
    strip.add(callsLabel, callsText[rank]);
    profile.enabled(true);
    boolean history = samplerIds[rank] != null;
    pin.enabled(history);
    refusal = history ? "" : noHistoryText;
  }

  private void refresh() {
    if (cost.revision() == costRevision) {
      return;
    }
    costRevision = cost.revision();
    dto = cost.value();
    String keep = kind();
    List<String> labels = new ArrayList<>();
    labels.add(allLabel);
    kindIds.clear();
    if (dto != null && dto.kinds != null) {
      for (OwnerCostDto.KindDto entry : dto.kinds) {
        if (entry != null && entry.kind != null && labels.size() < 8) {
          kindIds.add(entry.kind);
          labels.add(entry.label == null || entry.label.isEmpty() ? Format.title(entry.kind) : entry.label);
        }
      }
    }
    kinds.labels(labels);
    kinds.selected(keep == null ? 0 : kindIds.indexOf(keep) + 1);
    nav.title(nounTitle());
    serverWindowText = dto == null || dto.windowSeconds <= 0.0 ? ""
        : Lang.get("react.client.load.owner.window", Format.number(dto.windowSeconds));
    rank(false);
  }

  private String nounTitle() {
    String noun = dto != null && dto.ownerNoun != null && !dto.ownerNoun.isEmpty() ? dto.ownerNoun
        : sources.session().ownerNoun();
    return noun == null || noun.isEmpty() ? Lang.get("react.client.load.owner.owner") : noun;
  }

  /** Re-ranks for the selected kind; a kind change starts the order afresh. */
  private void rank(boolean kindChanged) {
    if (kindChanged) {
      shownOrder.clear();
    }
    if (dto == null || dto.owners == null) {
      ids = new String[0];
      totalText = Tokens.MISSING;
      navMeta = "";
      nav.meta(navMeta);
      selectedRank = -1;
      rebuildStage();
      return;
    }
    measuring = dto.measuring;
    String kind = kind();
    List<OwnerCostDto.OwnerDto> order = OwnerRanking.rank(dto.owners, kind, measuring, shownOrder);
    int count = order.size();
    double total = 0.0;
    for (OwnerCostDto.OwnerDto owner : order) {
      total += OwnerRanking.cost(owner, kind, measuring);
    }
    ranked = order.toArray(new OwnerCostDto.OwnerDto[0]);
    ids = new String[count];
    names = new String[count];
    samplerIds = new String[count];
    valueText = new String[count];
    shareText = new String[count];
    recentText = new String[count];
    callsText = new String[count];
    shares = new float[count];
    icons = new Icon[count];
    shownOrder.clear();
    costById.clear();
    for (int rank = 0; rank < count; rank++) {
      OwnerCostDto.OwnerDto owner = ranked[rank];
      double value = OwnerRanking.cost(owner, kind, measuring);
      ids[rank] = owner.id;
      shownOrder.add(owner.id);
      names[rank] = owner.name == null || owner.name.isEmpty() ? owner.id : owner.name;
      samplerIds[rank] = owner.samplerId == null || owner.samplerId.isEmpty() ? null : owner.samplerId;
      valueText[rank] = Format.number(value);
      shares[rank] = total > 0.0 ? (float) (value / total) : 0.0F;
      shareText[rank] = total > 0.0 ? Format.fraction(shares[rank]) : Tokens.MISSING;
      recentText[rank] = Format.number(owner.recentMsPerSecond);
      callsText[rank] = Format.count(owner.calls);
      icons[rank] = Icon.owner(owner.id);
      costById.put(owner.id, valueText[rank] + " " + unitText);
    }
    totalText = Format.number(total);
    navMeta = measuring ? totalText + " " + unitText : idleText + "  " + totalText + " " + unitText;
    nav.meta(navMeta);
    if (pendingSelect != null && indexOf(pendingSelect) >= 0) {
      selected = pendingSelect;
      pendingSelect = null;
    }
    if (selected == null || indexOf(selected) < 0) {
      selected = count > 0 && pendingSelect == null ? ids[0] : selected;
    }
    selectedRank = indexOf(selected);
    rebuildStage();
    subscribe();
  }

  private void rebuildStage() {
    inspectedRevision = -1L;
    if (selectedRank < 0) {
      stageTitle = "";
      stageMeta = "";
      stage.title(stageTitle);
      stage.meta(stageMeta);
      breakdownLabels = new String[0];
      breakdownValues = new String[0];
      breakdownIds = new String[0];
      breakdownShares = new float[0];
      crumbs = List.of();
      route = Route.of("load", ID);
      return;
    }
    OwnerCostDto.OwnerDto owner = ranked[selectedRank];
    stageTitle = names[selectedRank];
    stageMeta = valueText[selectedRank] + " " + unitText;
    stage.title(stageTitle);
    stage.meta(stageMeta);
    List<String> keys = new ArrayList<>();
    if (owner.kinds != null) {
      keys.addAll(owner.kinds.keySet());
    }
    keys.sort((String a, String b) -> Double.compare(value(owner, b), value(owner, a)));
    double sum = 0.0;
    for (String key : keys) {
      sum += value(owner, key);
    }
    int count = keys.size();
    breakdownIds = keys.toArray(new String[0]);
    breakdownLabels = new String[count];
    breakdownValues = new String[count];
    breakdownShares = new float[count];
    for (int index = 0; index < count; index++) {
      double value = value(owner, keys.get(index));
      breakdownLabels[index] = kindLabel(keys.get(index));
      breakdownValues[index] = Format.number(value);
      breakdownShares[index] = sum > 0.0 ? (float) (value / sum) : 0.0F;
    }
    route = Route.of("load", ID).with("owner", selected);
    crumbs = List.of(new Crumb(names[selectedRank], route));
  }

  private static double value(OwnerCostDto.OwnerDto owner, String kind) {
    Double value = owner.kinds == null ? null : owner.kinds.get(kind);
    return value == null ? 0.0 : value;
  }

  private String kindLabel(String kind) {
    if (dto != null && dto.kinds != null) {
      for (OwnerCostDto.KindDto entry : dto.kinds) {
        if (entry != null && kind.equals(entry.kind) && entry.label != null && !entry.label.isEmpty()) {
          return entry.label;
        }
      }
    }
    return Format.title(kind);
  }

  private void subscribe() {
    if (!open) {
      return;
    }
    String sampler = selectedRank < 0 ? null : samplerIds[selectedRank];
    sources.feed().subscribe(FEED_OWNER, sampler == null ? Set.of() : Set.of(sampler));
  }

  /** Commits owner {@code id}; remembered for the session. */
  public void select(String id) {
    if (id == null) {
      return;
    }
    selected = id;
    if (host != null) {
      host.memory().selection(MEMORY_PANE, id);
    }
    inspector.commit(id);
    selectedRank = indexOf(id);
    rebuildStage();
    subscribe();
  }

  private int indexOf(String id) {
    if (id == null) {
      return -1;
    }
    for (int index = 0; index < ids.length; index++) {
      if (ids[index].equals(id)) {
        return index;
      }
    }
    return -1;
  }

  private void profile() {
    String id = inspected != null ? inspected : selected;
    if (id != null) {
      go(profileRoute(id));
    }
  }

  private void pin() {
    int rank = indexOf(inspected != null ? inspected : selected);
    if (rank >= 0 && samplerIds[rank] != null) {
      go(pinRoute(samplerIds[rank]));
    }
  }

  /** The profiler narrowed to owner {@code id}. */
  static Route profileRoute(String id) {
    return Route.of("load", "call").with("owner", id);
  }

  /** HEALTH with sampler {@code samplerId} pinned as a chart row. */
  static Route pinRoute(String samplerId) {
    return Route.of("health").with("pin", samplerId);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (windows.mouse(event) || navState.mouse(event)) {
      return true;
    }
    if (visible(1) && kinds.mouse(event)) {
      return true;
    }
    if ((visible(2) || footStrip()) && (profile.mouse(event) || pin.mouse(event))) {
      return true;
    }
    if (visible(0) && navScroll.mouse(event)) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && event.button() == UiKeys.MOUSE_LEFT && visible(0)
        && navScroll.contains(event.x(), event.y())) {
      int rank = rankAt(event.y());
      if (rank >= 0) {
        select(ids[rank]);
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return visible(0) && navScroll.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() != UiKeyEvent.Action.RELEASE && ids.length > 0) {
      if (event.key() == UiKeys.UP || event.key() == UiKeys.DOWN) {
        int from = Math.max(0, selectedRank);
        int next = Math.max(0, Math.min(ids.length - 1, from + (event.key() == UiKeys.UP ? -1 : 1)));
        select(ids[next]);
        navScroll.reveal(next * Tokens.ROW, next * Tokens.ROW + Tokens.ROW);
        return true;
      }
    }
    return depthKey(event) || navScroll.key(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return false;
  }

  @Override
  public void index(PaletteSink sink) {
    OwnerCostDto latest = cost.value();
    if (latest == null || latest.owners == null) {
      return;
    }
    for (OwnerCostDto.OwnerDto owner : latest.owners) {
      if (owner == null || owner.id == null) {
        continue;
      }
      String id = owner.id;
      String name = owner.name == null || owner.name.isEmpty() ? id : owner.name;
      sink.add(new PaletteEntry(PaletteEntry.Kind.OWNER, "owner:" + id, name, () -> costById.get(id),
          () -> go(Route.of("load", ID).with("owner", id)), null));
    }
  }

  @Override
  public String qa(String command, String[] args) {
    if (!"owner-state".equals(command)) {
      return null;
    }
    return "owners=" + ids.length + " measuring=" + measuring + " kind=" + kind() + " selected=" + selected
        + " top=" + (ids.length > 0 ? ids[0] + ":" + valueText[0] : "-") + " window=" + window.get().id();
  }

  private static boolean equal(String a, String b) {
    return a == null ? b == null : a.equals(b);
  }
}
