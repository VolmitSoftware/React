package art.arcane.react.client.screen.health;

import art.arcane.react.api.web.dto.EnvironmentDto;
import art.arcane.react.api.web.dto.IncidentContributorDto;
import art.arcane.react.api.web.dto.IncidentDto;
import art.arcane.react.api.web.dto.MetricHistoryDescriptorDto;
import art.arcane.react.api.web.dto.MetricRangeDto;
import art.arcane.react.api.web.dto.MetricRangeSeriesDto;
import art.arcane.react.api.web.dto.SummaryDto;
import art.arcane.react.api.web.dto.WorldDto;
import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiClient;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.data.Readable;
import art.arcane.react.client.data.Status;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.Place;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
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
import art.arcane.react.client.ui.kit.Digits;
import art.arcane.react.client.ui.kit.Facts;
import art.arcane.react.client.ui.kit.Fade;
import art.arcane.react.client.ui.kit.FootStrip;
import art.arcane.react.client.ui.kit.Inspector;
import art.arcane.react.client.ui.kit.Pane;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.Segments;
import art.arcane.react.client.ui.kit.Skeleton;
import art.arcane.react.client.ui.kit.TextFit;
import art.arcane.react.core.incident.IncidentRecord;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * HEALTH: is the server fine, now and over the last hours. The stage stacks charts on one time axis with the tick
 * trace as the focal row against the server's budget; the pointer scrubs one cursor through every row. The right
 * column holds the incident state and open incidents, the incident signals, and the inspector, which rests on HOST.
 */
public final class HealthPlace implements Place {
  static final String OWNER = "console.health";
  /** Keeps the default rows' stream history filling while the console is closed, so the live window opens full. */
  static final String HISTORY_OWNER = "health.history";
  static final String TICK = "tick-time";
  static final String TPS = "ticks-per-second";
  static final String HEAP = "memory-used";
  static final String HEAP_LIMIT = "jvm-heap-max";
  static final String HEAP_AFTER_GC = "memory-used-after-gc";
  static final String HEAP_COMMITTED = "jvm-heap-committed";
  static final String TICK_P95 = "tick-ms-p95";
  static final List<String> DEFAULT_ROWS = List.of(TPS, HEAP, "gc-time-percent", "entities", "chunks", "players");
  static final int ROW_H = 24;
  static final int AXIS_H = Tokens.ROW_FACT;
  static final int FACT_ROWS = 7;
  static final int MAX_INCIDENT_ROWS = 5;
  static final int KEY_P = 80;
  static final int KEY_LEFT_BRACKET = 91;
  static final int KEY_RIGHT_BRACKET = 93;
  private static final int GLYPH = 8;
  private static final int MAX_ROWS = 1 + DEFAULT_ROWS.size() + PinStore.MAX;
  static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
  static final DateTimeFormatter CLOCK_SECONDS = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);

  private final ApiClient api;
  private final HudFeed feed;
  private final ZoneId zone;
  private final PinStore pins;
  private final ApiHandle<SummaryDto> summary;
  private final ApiHandle<IncidentDto> incidents;
  private final ApiHandle<EnvironmentDto> environment;
  private final ApiHandle<WorldDto[]> worlds;
  private final ApiHandle<MetricHistoryDescriptorDto[]> catalog;
  private ApiHandle<MetricRangeDto> range;

  private final Pane stage = new Pane(PaneRole.STAGE, false);
  private final Pane incidentsPane = new Pane(PaneRole.INSPECTOR, false);
  private final Pane signalsPane = new Pane(PaneRole.INSPECTOR, false);
  private final Inspector<Object> inspector = new Inspector<>(false);
  private final Facts signalFacts = new Facts();
  private final Facts facts = new Facts();
  private final FootStrip strip = new FootStrip();
  private final ScrollArea rowsArea = new ScrollArea();
  private final Segments windows;
  private final Button add;
  private final Button retryRange;
  private final Button retryIncidents;
  private final TextFit fit = new TextFit();
  private final Fade[] rowHover = new Fade[MAX_ROWS];
  private final Fade[] incidentHover = new Fade[MAX_INCIDENT_ROWS];

  private final ChartRow tick = new ChartRow(TICK, true);
  private final List<ChartRow> rows = new ArrayList<>();
  private final Map<String, MetricHistoryDescriptorDto> metrics = new HashMap<>();
  private final List<Signal> signals = new ArrayList<>();
  private final List<Incident> open = new ArrayList<>();
  private final List<String> hostLabels = new ArrayList<>();
  private final List<String> hostValues = new ArrayList<>();

  private PlaceHost host;
  private Route route = Route.of("health");
  private HealthWindow window = HealthWindow.FIVE_MINUTES;
  private Columns.Width width = Columns.Width.WIDE;
  private boolean deep;
  private boolean stripShown;
  private boolean keyboard;
  private int focusRow = -1;
  private int focusIncident = -1;
  private boolean incidentsFocused;
  private int liveRevision;
  private int boundPeriod = -1;
  private long catalogRevision = -1L;
  private long worldsRevision = -1L;
  private long incidentsRevision = -1L;
  private long summaryRevision = -1L;
  private long environmentRevision = -1L;
  private long rangeRevision = -1L;
  private String emptyText = "";
  private String budgetText = "";
  private String pinsFullText = "";
  private String noneText = "";
  private String hostText = "";
  private float topValue = Float.NaN;
  private String topText = "";
  private int addW;
  private int ageW;
  private double pointer = Double.NaN;
  private double cursor = Double.NaN;
  private long cursorSecond = Long.MIN_VALUE;
  private String cursorText = "";
  private long axisMinute = Long.MIN_VALUE;
  private String axisStart = "";
  private String axisMiddle = "";
  private String axisEnd = "";
  private double panicMs = Double.NaN;
  private String stateText = Tokens.MISSING;
  private String stateCaption = Tokens.MISSING;
  private int stateStatus;
  private String openText = "";
  private Object factsItem;
  private long factsKey = Long.MIN_VALUE;
  private String factsMeta = "";

  private int stageX;
  private int stageY;
  private int stageW;
  private int stageH;
  private int columnX;
  private int columnY;
  private int columnW;
  private int columnH;
  private int plotX;
  private int plotW;
  private int tickY;
  private int tickH;
  private int areaY;
  private int areaH;
  private int axisY;
  private int valueW;
  private int unitW;

  public HealthPlace() {
    this(ReactClient.api(), ReactClient.feed(), configDirectory(), ZoneId.systemDefault());
  }

  public HealthPlace(ApiClient api, HudFeed feed, Path configDirectory, ZoneId zone) {
    this.api = api;
    this.feed = feed;
    this.zone = zone;
    this.pins = new PinStore(configDirectory, (String message) -> Qa.log("health " + message));
    summary = api.get("/api/v1/summary", SummaryDto.class, 5_000L);
    incidents = api.get("/api/v1/incidents", IncidentDto.class, 5_000L);
    environment = api.get("/api/v1/environment", EnvironmentDto.class, 10_000L);
    worlds = api.get("/api/v1/worlds", WorldDto[].class, 10_000L);
    catalog = api.get("/api/v1/metrics/catalog", MetricHistoryDescriptorDto[].class, 30_000L);
    for (int index = 0; index < rowHover.length; index++) {
      rowHover[index] = new Fade(Tokens.HOVER_MS);
    }
    for (int index = 0; index < incidentHover.length; index++) {
      incidentHover[index] = new Fade(Tokens.HOVER_MS);
    }
    List<String> labels = new ArrayList<>();
    for (HealthWindow each : HealthWindow.values()) {
      labels.add(Lang.get("react.client.health.window." + each.id()));
    }
    windows = new Segments(labels, (int index) -> window(HealthWindow.values()[index]));
    add = new Button(Lang.get("react.client.health.add"), Glyph.PLUS, this::openPicker);
    add.weight(ButtonWeight.QUIET);
    retryRange = new Button(Lang.get("react.client.health.retry"), Glyph.RESET, () -> {
      if (range != null) {
        range.invalidate();
      }
    });
    retryIncidents = new Button(Lang.get("react.client.health.retry"), Glyph.RESET, incidents::invalidate);
    tick.name(TICK, "", "");
    labels();
    rebuildRows();
  }

  private static Path configDirectory() {
    try {
      return ReactClient.host().configDirectory();
    } catch (RuntimeException exception) {
      return null;
    }
  }

  /** Keeps the default rows streaming and registers the {@code health} check on the scripted-run bridge. */
  public static void install() {
    Set<String> history = new LinkedHashSet<>(DEFAULT_ROWS);
    history.add(TICK);
    ReactClient.feed().subscribe(HISTORY_OWNER, history);
    Qa.register("health", (String[] args) -> {
      HealthPlace place = open();
      Qa.log(place == null ? "FAIL health: HEALTH is not open" : place.qa("health", args));
      return QaTask.DONE;
    });
  }

  private static HealthPlace open() {
    return Qa.screen() instanceof ConsoleScreen console && console.current() instanceof HealthPlace place ? place
        : null;
  }

  @Override
  public String id() {
    return "health";
  }

  @Override
  public String titleKey() {
    return "react.client.place.health";
  }

  @Override
  public Glyph glyph() {
    return Glyph.TPS;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void attach(PlaceHost value) {
    host = value;
    String remembered = value.memory().window();
    if (!remembered.isEmpty()) {
      window = HealthWindow.of(remembered);
    }
    windows.selected(window.ordinal());
    if (!window.live()) {
      requestRange();
    }
  }

  /** Reads the place's words; again on every open so a language change shows. */
  private void labels() {
    emptyText = Lang.get("react.client.health.empty");
    budgetText = Lang.get("react.client.health.budget");
    pinsFullText = Lang.get("react.client.health.pins_full");
    noneText = Lang.get("react.client.health.none");
    hostText = Lang.get("react.client.health.host");
    signalsPane.title(Lang.get("react.client.health.signals"));
    catalogRevision = -1L;
    incidentsRevision = -1L;
    factsKey = Long.MIN_VALUE;
  }

  @Override
  public void opened() {
    labels();
    subscribe();
    boundPeriod = -1;
    rangeRevision = -1L;
  }

  @Override
  public void closed() {
    feed.subscribe(OWNER, Set.of());
  }

  @Override
  public void dispose() {
    feed.subscribe(OWNER, Set.of());
    tick.close();
    for (ChartRow row : rows) {
      row.close();
    }
  }

  @Override
  public void navigate(Route next) {
    route = Route.of("health");
    String asked = next.param("window");
    if (asked != null) {
      window(HealthWindow.of(asked));
    }
    String pin = next.param("pin");
    if (pin != null && !pin.isBlank()) {
      pin(pin);
    }
  }

  @Override
  public Route route() {
    return route;
  }

  @Override
  public List<Crumb> crumbs() {
    return List.of();
  }

  @Override
  public void layout(Columns columns, int toolsX, int toolsY, int toolsW, int toolsH) {
    width = columns.width();
    int cell = 0;
    for (String label : windows.labels()) {
      cell = Math.max(cell, Reserve.text(label));
    }
    cell += 2 * Tokens.PAD;
    int segmentsW = cell * HealthWindow.values().length;
    windows.bounds(toolsX + toolsW - segmentsW, toolsY + 1, segmentsW, toolsH - 2);
    if (width == Columns.Width.WIDE) {
      stageX = columns.paneX(Columns.Split.STAGE_INSPECTOR, 0);
      stageW = columns.paneW(Columns.Split.STAGE_INSPECTOR, 0);
      columnX = columns.paneX(Columns.Split.STAGE_INSPECTOR, 1);
      columnW = columns.paneW(Columns.Split.STAGE_INSPECTOR, 1);
    } else {
      stageX = columns.x();
      stageW = columns.w();
      columnX = columns.x();
      columnW = columns.w();
    }
    stageY = columns.y();
    stageH = columns.h();
    columnY = columns.y();
    columnH = columns.h();
    stage.bounds(stageX, stageY, stageW, stageH);
    int bodyY = stage.bodyY();
    stripShown = width != Columns.Width.WIDE
        && stage.bodyH() - FootStrip.HEIGHT - Tokens.GRID >= 32 + ROW_H + AXIS_H + 3 * Tokens.GRID;
    int bodyH = stage.bodyH() - (stripShown ? FootStrip.HEIGHT + Tokens.GRID : 0);
    strip.bounds(stageX, stageY + stageH - FootStrip.HEIGHT, stageW, FootStrip.HEIGHT);
    valueW = Reserve.text("0000.00 / 0000.00", UiFont.BODY);
    unitW = Reserve.text("ms/s", UiFont.CAPTION) + 2;
    addW = Reserve.text(add.label(), UiFont.BODY) + GLYPH + 4 * Tokens.GRID;
    ageW = Reserve.text("00:00", UiFont.CAPTION);
    plotX = stageX + Tokens.GRID;
    plotW = Math.max(0, stageW - 2 * Tokens.GRID - ScrollArea.BAR_W - 2);
    axisY = bodyY + bodyH - AXIS_H;
    int charts = Math.max(0, bodyH - AXIS_H - Tokens.GRID);
    tickY = bodyY + Tokens.GRID;
    tickH = Math.max(32, Math.min(120, charts * 2 / 5 / Tokens.GRID * Tokens.GRID));
    areaY = tickY + tickH + Tokens.GRID;
    areaH = Math.max(0, axisY - areaY - Tokens.GRID);
    rowsArea.bounds(stageX, areaY, stageW, areaH);
    rowsArea.contentHeight(rows.size() * ROW_H + Tokens.ROW + Tokens.GRID);
    layoutColumn();
  }

  /** The right column: incidents take what the signals and the reserved inspector leave, from two to five rows. */
  private void layoutColumn() {
    int signalRows = Math.max(1, Math.min(10, signals.size() == 0 ? 8 : signals.size()));
    int signalsH = Tokens.PANE_HEAD + signalRows * Tokens.ROW_FACT;
    int inspectorH = Tokens.PANE_HEAD + FACT_ROWS * Tokens.ROW_FACT;
    int incidentsH = columnH - signalsH - inspectorH - 2 * Tokens.GRID;
    int incidentRows = Math.max(2, Math.min(MAX_INCIDENT_ROWS, (incidentsH - Tokens.PANE_HEAD) / Tokens.ROW));
    incidentsH = Math.max(incidentsH, Tokens.PANE_HEAD + incidentRows * Tokens.ROW);
    incidentsPane.bounds(columnX, columnY, columnW, incidentsH);
    signalsPane.bounds(columnX, columnY + incidentsH + Tokens.GRID, columnW, signalsH);
    signalFacts.bounds(columnX, signalsPane.bodyY(), columnW, signalRows * Tokens.ROW_FACT);
    signalFacts.reserve(signalRows);
    int inspectorY = columnY + columnH - inspectorH;
    inspector.bounds(columnX, inspectorY, columnW, inspectorH);
    boolean edge = width == Columns.Width.WIDE;
    incidentsPane.edges(edge, false);
    signalsPane.edges(edge, false);
    inspector.edges(edge, false);
    facts.bounds(columnX, inspector.bodyY(), columnW, FACT_ROWS * Tokens.ROW_FACT);
    facts.reserve(FACT_ROWS);
  }

  /** The components whose bounds the layout parity check compares. */
  List<Component> components() {
    List<Component> list = new ArrayList<>(List.of(stage, windows, rowsArea, add));
    if (width == Columns.Width.WIDE) {
      list.addAll(List.of(incidentsPane, signalsPane, signalFacts, inspector, facts));
    } else if (stripShown) {
      list.add(strip);
    }
    return list;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    long now = context.nowMs();
    refresh(now);
    windows.render(draw, context);
    boolean showColumn = width == Columns.Width.WIDE || deep;
    boolean showStage = width == Columns.Width.WIDE || !deep;
    if (showStage) {
      renderStage(draw, context, theme, now);
    }
    if (showColumn) {
      renderColumn(draw, context, theme, now);
    }
  }

  private void renderStage(UiDraw draw, RenderContext context, Theme theme, long now) {
    stage.render(draw, context);
    int headY = Chrome.middle(draw, stageY, Tokens.PANE_HEAD, UiFont.BODY);
    int right = stageX + stageW - Tokens.GRID;
    boolean scrubbing = !Double.isNaN(cursor);
    String tickValue = scrubbing ? tick.cursorValue : tick.value;
    String tickUnit = scrubbing ? tick.cursorUnit : tick.unit;
    int status = scrubbing ? 0 : tick.status;
    draw.text(tickUnit, right - unitW + 2, headY + 2, theme.sub(), UiFont.CAPTION);
    Digits.draw(draw, tickValue, right - unitW, headY, status != 0 ? status : theme.text(), UiFont.BODY, true);
    if (status != 0) {
      draw.glyph(statusGlyph(status), right - unitW - Digits.width(tickValue, UiFont.BODY) - GLYPH - 2,
          stageY + (Tokens.PANE_HEAD - GLYPH) / 2, GLYPH, status);
    }
    boolean ranged = !window.live();
    if (ranged && (range == null || range.value() == null)) {
      Skeleton.sweep(draw, stageX, stageY + Tokens.PANE_HEAD - 1, stageW, theme, now);
      if (!PaneState.gate(draw, range, stageX, tickY, stageW, axisY - tickY, ROW_H, theme, retryRange, now)) {
        retryRange.render(draw, context);
        return;
      }
    } else if (!ranged && tick.series.size() == 0) {
      PaneState.line(draw, Glyph.TPS, emptyText, plotX - Tokens.GRID,
          tickY + tickH / 2 - Tokens.ROW_FACT / 2, theme.sub());
    }
    renderTick(draw, context, theme);
    renderRows(draw, context, theme, now);
    renderAxis(draw, theme);
    if (stripShown) {
      strip.render(draw, context);
    }
  }

  private void renderTick(UiDraw draw, RenderContext context, Theme theme) {
    tick.scale(Float.NaN);
    tick.trace.render(draw, plotX, tickY, plotW, tickH, tick.series, spanMs(), theme, tick.low, tick.high,
        true, tick.budget);
    if (tick.high != topValue) {
      topValue = tick.high;
      topText = Readable.value(TICK, tick.high);
    }
    draw.text(topText, plotX + 1, tickY + 1, theme.sub(), UiFont.CAPTION);
    draw.text("0", plotX + 1, tickY + tickH - UiFont.CAPTION.size() - 1, theme.sub(), UiFont.CAPTION);
    if (!Float.isNaN(tick.budget) && tick.high > 0.0F) {
      String budget = budgetText;
      int budgetY = tickY + Math.round((1.0F - tick.budget / tick.high) * (tickH - 2));
      draw.text(budget, plotX + plotW - draw.textWidth(budget, UiFont.CAPTION) - 1,
          Math.max(tickY + 1, budgetY - UiFont.CAPTION.size() - 1), theme.sub(), UiFont.CAPTION);
    }
    for (int at = 0; at < open.size(); at++) {
      Incident incident = open.get(at);
      double position = position(incident.startedAtMs, clockEnd(), spanMs());
      if (position >= 0.0 && position <= 1.0) {
        int markX = plotX + (int) Math.round(position * (plotW - 1));
        draw.fill(markX, tickY + tickH - 6, markX + 1, tickY + tickH, incident.status != 0 ? incident.status
            : theme.text());
        draw.fill(markX - 1, tickY + tickH - 2, markX + 2, tickY + tickH, incident.status != 0 ? incident.status
            : theme.text());
      }
    }
    if (!Double.isNaN(cursor)) {
      int cursorX = plotX + (int) Math.round(cursor * (plotW - 1));
      draw.hairlineV(cursorX, tickY, axisY, theme.dim());
    }
  }

  private void renderRows(UiDraw draw, RenderContext context, Theme theme, long now) {
    rowsArea.step(now);
    int offset = rowsArea.offset();
    draw.pushScissor(stageX, areaY, stageX + stageW, areaY + areaH);
    int mouseX = context.mouseX();
    int mouseY = context.mouseY();
    boolean scrubbing = !Double.isNaN(cursor);
    int valueRight = plotX + plotW - unitW;
    for (int index = 0; index < rows.size(); index++) {
      ChartRow row = rows.get(index);
      int top = areaY + index * ROW_H - offset;
      if (top + ROW_H < areaY || top > areaY + areaH) {
        continue;
      }
      boolean over = mouseY >= Math.max(top, areaY) && mouseY < Math.min(top + ROW_H, areaY + areaH)
          && mouseX >= stageX && mouseX < stageX + stageW;
      float hover = rowHover[index + 1].update(now, over);
      boolean selected = inspector.committed() == row;
      context.skin().row(draw, stageX, top, stageW - ScrollArea.BAR_W - 2, ROW_H, theme, hover,
          selected ? 1.0F : 0.0F, RowState.NORMAL);
      draw.text(fit.fit(draw, index, row.caption, plotW - valueW - unitW - Tokens.ROW, UiFont.CAPTION, false), plotX,
          top + 2, theme.sub(), UiFont.CAPTION);
      String shown = scrubbing ? row.cursorValue : row.value;
      String unit = scrubbing ? row.cursorUnit : row.unit;
      Digits.draw(draw, shown, valueRight, top + 1, theme.text(), UiFont.BODY, context.skin().strongValues());
      draw.text(unit, valueRight + 2, top + 3, theme.sub(), UiFont.CAPTION);
      if (row.pinned && over) {
        draw.glyph(Glyph.CLOSE, removeX(), top + 2, GLYPH, theme.sub());
      }
      row.scale(TPS.equals(row.id) ? Tokens.TPS_MAX : Float.NaN);
      row.trace.render(draw, plotX, top + 12, plotW, ROW_H - 14, row.series, spanMs(), theme, row.low,
          row.high, false, Float.NaN);
      if (keyboard && !incidentsFocused && focusRow == index) {
        context.skin().focus(draw, stageX + 1, top + 1, stageW - ScrollArea.BAR_W - 4, ROW_H - 2, theme);
      }
    }
    int addTop = areaY + rows.size() * ROW_H - offset + Tokens.GRID;
    add.bounds(plotX, addTop, addW, Tokens.ROW);
    boolean full = pins.pins().size() >= PinStore.MAX;
    add.state(full ? ControlState.DISABLED : ControlState.NORMAL);
    add.render(draw, context);
    if (full) {
      draw.text(pinsFullText, add.x() + add.w() + Tokens.PAD,
          Chrome.middle(draw, addTop, Tokens.ROW, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    }
    if (keyboard && !incidentsFocused && focusRow == rows.size()) {
      context.skin().focus(draw, add.x(), add.y(), add.w(), add.h(), theme);
    }
    draw.popScissor();
    rowsArea.render(draw, context);
    if (scrubbing) {
      int cursorX = plotX + (int) Math.round(cursor * (plotW - 1));
      draw.hairlineV(cursorX, areaY, areaY + areaH, theme.dim());
    }
  }

  private void renderAxis(UiDraw draw, Theme theme) {
    int textY = axisY + (AXIS_H - UiFont.CAPTION.size()) / 2;
    if (!Double.isNaN(cursor)) {
      int cursorX = plotX + (int) Math.round(cursor * (plotW - 1));
      int textW = draw.textWidth(cursorText, UiFont.CAPTION);
      int left = Math.max(plotX, Math.min(plotX + plotW - textW, cursorX - textW / 2));
      draw.text(cursorText, left, textY, theme.text(), UiFont.CAPTION);
      return;
    }
    draw.text(axisStart, plotX, textY, theme.sub(), UiFont.CAPTION);
    draw.text(axisMiddle, plotX + (plotW - draw.textWidth(axisMiddle, UiFont.CAPTION)) / 2, textY, theme.sub(),
        UiFont.CAPTION);
    draw.text(axisEnd, plotX + plotW - draw.textWidth(axisEnd, UiFont.CAPTION), textY, theme.sub(), UiFont.CAPTION);
  }

  private void renderColumn(UiDraw draw, RenderContext context, Theme theme, long now) {
    incidentsPane.render(draw, context);
    int stateX = columnX + Tokens.GRID;
    if (stateStatus != 0) {
      draw.glyph(statusGlyph(stateStatus), stateX, columnY + (Tokens.PANE_HEAD - GLYPH) / 2, GLYPH, stateStatus);
      stateX += GLYPH + Tokens.GRID;
    }
    draw.text(stateCaption, stateX, Chrome.middle(draw, columnY, Tokens.PANE_HEAD, UiFont.BODY),
        stateStatus != 0 ? stateStatus : theme.text(), UiFont.BODY, true);
    int bodyY = incidentsPane.bodyY();
    int bodyH = incidentsPane.bodyH();
    if (PaneState.gate(draw, incidents, columnX, bodyY, columnW, bodyH, Tokens.ROW, theme, retryIncidents, now)) {
      renderIncidents(draw, context, theme, now, bodyY, bodyH);
    } else {
      retryIncidents.render(draw, context);
    }
    signalsPane.render(draw, context);
    if (incidents.value() == null) {
      Skeleton.rows(draw, columnX, signalsPane.bodyY(), columnW, signalsPane.bodyH(), Tokens.ROW_FACT, theme);
    } else {
      signalFacts.render(draw, context);
    }
    Object shown = inspector.shown(now);
    refreshFacts(shown);
    inspector.render(draw, context);
    if (shown == null && environment.value() == null) {
      Skeleton.rows(draw, columnX, facts.y(), columnW, facts.h(), Tokens.ROW_FACT, theme);
    } else {
      facts.render(draw, context);
    }
  }

  private void renderIncidents(UiDraw draw, RenderContext context, Theme theme, long now, int bodyY, int bodyH) {
    if (open.isEmpty()) {
      draw.text(noneText, columnX + Tokens.GRID,
          Chrome.middle(draw, bodyY, Tokens.ROW, UiFont.BODY), theme.sub(), UiFont.BODY);
      return;
    }
    int rows = Math.min(open.size(), Math.min(MAX_INCIDENT_ROWS, bodyH / Tokens.ROW));
    for (int index = 0; index < rows; index++) {
      Incident incident = open.get(index);
      int top = bodyY + index * Tokens.ROW;
      boolean over = context.mouseX() >= columnX && context.mouseX() < columnX + columnW && context.mouseY() >= top
          && context.mouseY() < top + Tokens.ROW;
      float hover = incidentHover[index].update(now, over);
      context.skin().row(draw, columnX, top, columnW, Tokens.ROW, theme, hover,
          inspector.committed() == incident ? 1.0F : 0.0F, RowState.NORMAL);
      int textY = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
      int glyphX = columnX + Tokens.GRID;
      draw.glyph(statusGlyph(incident.status != 0 ? incident.status : Tokens.WARN), glyphX,
          top + (Tokens.ROW - GLYPH) / 2, GLYPH, incident.status != 0 ? incident.status : theme.sub());
      draw.text(incident.age, columnX + columnW - Tokens.GRID - draw.textWidth(incident.age, UiFont.CAPTION),
          Chrome.middle(draw, top, Tokens.ROW, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
      draw.text(fit.fit(draw, 100 + index, incident.title, columnW - 4 * Tokens.GRID - GLYPH - ageW, UiFont.BODY,
          false), glyphX + GLYPH + Tokens.GRID, textY, theme.text(), UiFont.BODY);
      if (keyboard && incidentsFocused && focusIncident == index) {
        context.skin().focus(draw, columnX + 1, top + 1, columnW - 2, Tokens.ROW - 2, theme);
      }
    }
  }

  /** Rebuilds derived values when a source moved; on a steady frame this only compares revisions. */
  private void refresh(long now) {
    if (catalog.revision() != catalogRevision) {
      catalogRevision = catalog.revision();
      rebuildCatalog();
    }
    if (worlds.revision() != worldsRevision) {
      worldsRevision = worlds.revision();
      rebuildBudget();
    }
    if (incidents.revision() != incidentsRevision || summary.revision() != summaryRevision) {
      incidentsRevision = incidents.revision();
      summaryRevision = summary.revision();
      rebuildIncidents(now);
    }
    if (environment.revision() != environmentRevision) {
      environmentRevision = environment.revision();
      rebuildHost();
      factsKey = Long.MIN_VALUE;
    }
    if (window.live()) {
      if (feed.periodMs() != boundPeriod) {
        boundPeriod = feed.periodMs();
        bindLive();
      }
    } else if (range != null && range.revision() != rangeRevision) {
      rangeRevision = range.revision();
      bindRange(range.value());
    }
    readings();
    cursor(now);
    axis(now);
  }

  private void readings() {
    HudFeed.Sample tickSample = feed.value(TICK);
    tick.suffix = tickSample.available ? tickSample.suffix : tick.suffix;
    tick.reading(tickSample.available ? tickSample.value : Float.NaN, Float.NaN);
    tick.status = tickSample.available ? Status.tickMs(tickSample.value, tick.budget, panicMs) : 0;
    HudFeed.Sample limit = feed.value(HEAP_LIMIT);
    for (int index = 0; index < rows.size(); index++) {
      ChartRow row = rows.get(index);
      HudFeed.Sample sample = feed.value(row.id);
      if (sample.available) {
        row.suffix = sample.suffix;
      }
      float second = HEAP.equals(row.id) && limit.available ? limit.value : Float.NaN;
      row.reading(sample.available ? sample.value : row.series.latest(), second);
    }
  }

  private void cursor(long now) {
    cursor = pointer;
    if (Double.isNaN(cursor)) {
      return;
    }
    tick.cursor(tick.series.index(cursor, spanMs()));
    for (int index = 0; index < rows.size(); index++) {
      ChartRow row = rows.get(index);
      row.cursor(row.series.index(cursor, spanMs()));
    }
    long at = clockEnd() - Math.round((1.0 - cursor) * spanMs());
    long second = at / 1000L;
    if (second != cursorSecond) {
      cursorSecond = second;
      cursorText = CLOCK_SECONDS.format(Instant.ofEpochMilli(at).atZone(zone));
      factsKey = Long.MIN_VALUE;
    }
  }

  private void axis(long now) {
    long end = clockEnd();
    long span = spanMs();
    boolean seconds = span < 600_000L;
    long step = seconds ? 1_000L : 60_000L;
    long tickAt = end / step;
    if (tickAt == axisMinute) {
      return;
    }
    axisMinute = tickAt;
    DateTimeFormatter format = seconds ? CLOCK_SECONDS : CLOCK;
    axisStart = format.format(Instant.ofEpochMilli(end - span).atZone(zone));
    axisMiddle = format.format(Instant.ofEpochMilli(end - span / 2).atZone(zone));
    axisEnd = format.format(Instant.ofEpochMilli(end).atZone(zone));
  }

  /**
   * The axis span: the stored windows their full length, the live window what the stream history holds at the
   * player's stream period, at most five minutes.
   */
  long spanMs() {
    return window.live() ? Math.min(window.spanMs(), (long) HudFeed.HISTORY * Math.max(1, feed.periodMs()))
        : window.spanMs();
  }

  /** The time at the right edge of the axis: now for the live window, the range's end otherwise. */
  private long clockEnd() {
    if (!window.live() && range != null && range.value() != null) {
      return range.value().toMs();
    }
    return Motion.now();
  }

  private void rebuildCatalog() {
    metrics.clear();
    MetricHistoryDescriptorDto[] list = catalog.value();
    if (list != null) {
      for (MetricHistoryDescriptorDto metric : list) {
        metrics.put(metric.id(), metric);
      }
    }
    name(tick);
    stage.title(tick.label);
    for (ChartRow row : rows) {
      name(row);
    }
    factsKey = Long.MIN_VALUE;
  }

  private void name(ChartRow row) {
    MetricHistoryDescriptorDto metric = metrics.get(row.id);
    String serverName = metric != null && metric.name() != null ? metric.name() : feed.name(row.id);
    String unit = metric != null && metric.unit() != null ? metric.unit() : feed.unit(row.id);
    String suffix = metric != null && metric.suffix() != null ? metric.suffix() : row.suffix;
    row.name(serverName, unit, suffix);
  }

  private void rebuildBudget() {
    double budget = Double.NaN;
    double panic = Double.NaN;
    WorldDto[] list = worlds.value();
    if (list != null) {
      for (WorldDto world : list) {
        budget = Double.isNaN(budget) ? world.budgetMs : Math.min(budget, world.budgetMs);
        panic = Double.isNaN(panic) ? world.panicMs : Math.min(panic, world.panicMs);
      }
    }
    tick.budget = budget > 0.0 ? (float) budget : Float.NaN;
    panicMs = panic;
    factsKey = Long.MIN_VALUE;
  }

  private void rebuildIncidents(long now) {
    IncidentDto dto = incidents.value();
    SummaryDto summaryDto = summary.value();
    String state = dto != null ? dto.state
        : summaryDto != null && summaryDto.incident != null ? summaryDto.incident.state : null;
    stateText = state == null ? Tokens.MISSING : known("react.client.health.state.", state);
    stateStatus = Status.incidentState(state);
    open.clear();
    if (dto != null && dto.incidents != null) {
      for (IncidentRecord record : dto.incidents) {
        open.add(new Incident(record, Status.severity(record.severity()), zone));
      }
      open.sort((Incident a, Incident b) -> Long.compare(b.startedAtMs, a.startedAtMs));
    }
    int count = summaryDto != null && summaryDto.incident != null ? summaryDto.incident.open : open.size();
    openText = dto == null && summaryDto == null ? "" : Lang.get("react.client.health.open", count);
    stateCaption = stateText.toUpperCase(Locale.ROOT);
    incidentsPane.meta(openText);
    strip.clear();
    strip.add(Lang.get("react.client.health.incidents"), stateText + (openText.isEmpty() ? "" : ", " + openText));
    signals.clear();
    signalFacts.clear();
    if (dto != null && dto.contributors != null) {
      for (IncidentContributorDto contributor : dto.contributors) {
        Signal signal = new Signal(contributor, metricUnit(contributor.id));
        signals.add(signal);
        signalFacts.add(signal.label, signal.shown, signal.status);
      }
      List<Signal> ranked = new ArrayList<>(signals);
      ranked.sort((Signal a, Signal b) -> Double.compare(b.rank, a.rank));
      for (int index = 0; index < Math.min(2, ranked.size()); index++) {
        strip.add(ranked.get(index).label, ranked.get(index).compact, ranked.get(index).shown);
      }
    }
    layoutColumn();
    factsKey = Long.MIN_VALUE;
  }

  private String metricUnit(String id) {
    MetricHistoryDescriptorDto metric = metrics.get(id);
    return metric != null && metric.unit() != null ? metric.unit() : feed.unit(id);
  }

  private void rebuildHost() {
    hostLabels.clear();
    hostValues.clear();
    EnvironmentDto dto = environment.value();
    if (dto == null) {
      return;
    }
    if (dto.server != null) {
      host("uptime", dto.server.uptimeSeconds > 0L
          ? Format.durationSeconds(dto.server.uptimeSeconds) : "");
    }
    if (dto.jvm != null) {
      host("java", dto.jvm.javaVersion);
      host("heap", dto.jvm.heapMax > 0L ? Format.bytes(dto.jvm.heapUsed) + " / "
          + Format.bytes(dto.jvm.heapMax) : "");
    }
    if (dto.cpu != null) {
      host("cpu", dto.cpu.cores > 0 ? Lang.get("react.client.health.fact.cores_value", dto.cpu.cores,
          dto.cpu.model == null ? "" : dto.cpu.model).trim() : dto.cpu.model);
    }
    if (dto.memory != null && dto.memory.physicalTotal > 0L) {
      host("host_memory", Format.bytes(dto.memory.physicalUsed) + " / "
          + Format.bytes(dto.memory.physicalTotal));
    }
    if (dto.mounts != null && dto.mounts.length > 0 && dto.mounts[0].totalBytes > 0L) {
      host("disk", Format.bytes(dto.mounts[0].usableBytes) + " / "
          + Format.bytes(dto.mounts[0].totalBytes));
    }
  }

  private void host(String key, String value) {
    hostLabels.add(Lang.get("react.client.health.fact." + key));
    hostValues.add(value == null || value.isBlank() ? Tokens.MISSING : value);
  }

  /** A value with its unit: rates and percentages attach, other units follow a space. */
  static String measure(String value, String unit) {
    if (unit == null || unit.isEmpty()) {
      return value;
    }
    return unit.startsWith("/") || unit.equals("%") ? value + unit : value + " " + unit;
  }

  private static String join(String first, String second) {
    String a = first == null ? "" : first.trim();
    String b = second == null ? "" : second.trim();
    return a.isEmpty() ? b : b.isEmpty() ? a : a + " " + b;
  }

  /** Sets the inspector facts for {@code shown} when it or its data changed. */
  private void refreshFacts(Object shown) {
    long key = System.identityHashCode(shown) * 31L + revisionOf(shown);
    if (shown == factsItem && key == factsKey) {
      return;
    }
    factsItem = shown;
    factsKey = key;
    facts.clear();
    factsMeta = "";
    inspector.title(shown == null ? hostText : factsTitle(shown));
    if (shown instanceof ChartRow row) {
      chartFacts(row);
    } else if (shown instanceof Signal signal) {
      signalFacts(signal);
    } else if (shown instanceof Incident incident) {
      incidentFacts(incident);
    } else {
      for (int index = 0; index < hostLabels.size() && index < FACT_ROWS; index++) {
        facts.add(hostLabels.get(index), hostValues.get(index));
      }
    }
    inspector.meta(factsMeta);
  }

  private long revisionOf(Object shown) {
    if (shown instanceof ChartRow row) {
      return row.series.revision() * 17L + row.value.hashCode() + (Double.isNaN(cursor) ? 0L : cursorSecond * 7L)
          + row.cursorValue.hashCode() * 3L;
    }
    return incidentsRevision * 13L + environmentRevision;
  }

  private String factsTitle(Object shown) {
    if (shown instanceof ChartRow row) {
      return row.label;
    }
    if (shown instanceof Signal signal) {
      return signal.label;
    }
    return shown instanceof Incident incident ? incident.title : "";
  }

  private void chartFacts(ChartRow row) {
    boolean scrubbing = !Double.isNaN(cursor);
    factsMeta = scrubbing ? Lang.get("react.client.health.fact.at", cursorText)
        : Lang.get("react.client.health.fact.now");
    fact("value", scrubbing ? measure(row.cursorValue, row.cursorUnit) : measure(row.value, row.unit),
        scrubbing || row != tick ? 0 : row.status);
    fact("min", row.format(row.series.min()), 0);
    fact("max", row.format(row.series.max()), 0);
    fact("average", row.format(row.series.average()), 0);
    if (row == tick) {
      fact("budget", Float.isNaN(tick.budget) ? "" : row.format(tick.budget), 0);
      fact("panic", Double.isNaN(panicMs) ? "" : row.format((float) panicMs), 0);
      fact("p95", liveFormat(row, TICK_P95), 0);
    } else if (HEAP.equals(row.id)) {
      fact("limit", liveFormat(row, HEAP_LIMIT), 0);
      fact("after_gc", liveFormat(row, HEAP_AFTER_GC), 0);
      fact("committed", liveFormat(row, HEAP_COMMITTED), 0);
    }
  }

  private String liveFormat(ChartRow row, String id) {
    HudFeed.Sample sample = feed.value(id);
    return sample.available ? row.format(sample.value) : "";
  }

  private void signalFacts(Signal signal) {
    fact("value", signal.shown, signal.status);
    fact("starts_at", signal.minimum, 0);
    fact("full_at", signal.maximum, 0);
    fact("pressure", signal.pressure, signal.status);
    fact("weight", signal.weight, 0);
  }

  private void incidentFacts(Incident incident) {
    factsMeta = incident.age;
    fact("severity", incident.severity, incident.status);
    fact("kind", incident.kind, 0);
    fact("phase", incident.phase, 0);
    fact("started", incident.started, 0);
    fact("source", incident.source, 0);
    fact("cause", incident.cause, 0);
  }

  private void fact(String key, String value, int status) {
    if (facts.size() < FACT_ROWS) {
      facts.add(Lang.get("react.client.health.fact." + key), value, status);
    }
  }

  private void subscribe() {
    Set<String> ids = new LinkedHashSet<>();
    ids.add(TICK);
    for (ChartRow row : rows) {
      ids.add(row.id);
    }
    ids.add(HEAP_LIMIT);
    ids.add(HEAP_AFTER_GC);
    ids.add(HEAP_COMMITTED);
    ids.add(TICK_P95);
    feed.subscribe(OWNER, ids);
  }

  /** The default rows, then the pins that are not already shown. */
  private void rebuildRows() {
    List<ChartRow> previous = new ArrayList<>(rows);
    rows.clear();
    Set<String> seen = new LinkedHashSet<>(DEFAULT_ROWS);
    for (String id : DEFAULT_ROWS) {
      rows.add(reuse(previous, id, false));
    }
    for (String id : pins.pins()) {
      if (seen.add(id) && !TICK.equals(id)) {
        rows.add(reuse(previous, id, true));
      }
    }
    for (ChartRow old : previous) {
      if (!rows.contains(old)) {
        old.close();
      }
    }
    for (ChartRow row : rows) {
      name(row);
    }
    rowsArea.contentHeight(rows.size() * ROW_H + Tokens.ROW + Tokens.GRID);
    liveRevision++;
    boundPeriod = -1;
    rangeRevision = -1L;
    if (!window.live()) {
      requestRange();
    }
    if (host != null) {
      subscribe();
    }
    factsKey = Long.MIN_VALUE;
  }

  private static ChartRow reuse(List<ChartRow> previous, String id, boolean pinned) {
    for (ChartRow row : previous) {
      if (row.id.equals(id)) {
        row.pinned = pinned;
        return row;
      }
    }
    ChartRow row = new ChartRow(id, false);
    row.pinned = pinned;
    return row;
  }

  private void bindLive() {
    int period = feed.periodMs();
    tick.series.live(feed.history(TICK), period);
    for (ChartRow row : rows) {
      row.series.live(feed.history(row.id), period);
    }
  }

  private void bindRange(MetricRangeDto dto) {
    bindRange(tick, dto);
    for (ChartRow row : rows) {
      bindRange(row, dto);
    }
  }

  private static void bindRange(ChartRow row, MetricRangeDto dto) {
    MetricRangeSeriesDto found = null;
    if (dto != null && dto.series() != null) {
      for (MetricRangeSeriesDto series : dto.series()) {
        if (row.id.equals(series.id())) {
          found = series;
        }
      }
    }
    if (found == null) {
      row.series.clear();
    } else {
      row.series.range(found.values(), dto.fromMs(), dto.stepMs(), dto.toMs());
    }
  }

  private void requestRange() {
    StringBuilder ids = new StringBuilder(TICK);
    for (ChartRow row : rows) {
      ids.append(',').append(row.id);
    }
    range = api.get("/api/v1/metrics/range?range=" + window.id() + "&ids=" + ids, MetricRangeDto.class,
        window.maxAgeMs());
    rangeRevision = -1L;
  }

  /** Switches the chart window; the live window rebinds the stream history, the others fetch stored history. */
  void window(HealthWindow next) {
    if (next == window && (next.live() || range != null)) {
      return;
    }
    window = next;
    windows.selected(next.ordinal());
    if (host != null) {
      host.memory().window(next.id());
    }
    axisMinute = Long.MIN_VALUE;
    cursorSecond = Long.MIN_VALUE;
    if (next.live()) {
      range = null;
      boundPeriod = -1;
    } else {
      requestRange();
    }
    factsKey = Long.MIN_VALUE;
  }

  HealthWindow window() {
    return window;
  }

  /** Pins {@code id} to the stack; false when it is shown already or the pins are full. */
  boolean pin(String id) {
    if (DEFAULT_ROWS.contains(id) || TICK.equals(id) || !pins.pin(id)) {
      return false;
    }
    rebuildRows();
    return true;
  }

  boolean unpin(String id) {
    if (!pins.unpin(id)) {
      return false;
    }
    if (inspector.committed() instanceof ChartRow row && row.id.equals(id)) {
      inspector.clear();
    }
    rebuildRows();
    return true;
  }

  private void openPicker() {
    if (host != null && pins.pins().size() < PinStore.MAX) {
      host.palette(PaletteEntry.Kind.METRIC.name(), (PaletteEntry entry) -> pin(entry.id()));
    }
  }

  /** Opens LOAD on the window that reaches back to the start of {@code incident}, in epoch milliseconds. */
  private void openIncident(Incident incident) {
    inspector.commit(incident);
    if (host != null) {
      host.go(Route.of("load", "owner").with("window", Long.toString(incident.startedAtMs)));
    }
  }

  @Override
  public boolean back() {
    if (deep) {
      deep = false;
      return true;
    }
    if (inspector.committed() != null) {
      inspector.clear();
      return true;
    }
    return false;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.MOVE) {
      keyboard = false;
      hover(event.x(), event.y());
      return false;
    }
    if (windows.mouse(event)) {
      return true;
    }
    boolean stageShown = width == Columns.Width.WIDE || !deep;
    boolean columnShown = width == Columns.Width.WIDE || deep;
    if (stageShown && (retryRange.mouse(event) || add.mouse(event) || rowsArea.mouse(event))) {
      return true;
    }
    if (columnShown && retryIncidents.mouse(event)) {
      return true;
    }
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    if (stageShown) {
      int index = rowAt(event.x(), event.y());
      if (index >= 0) {
        ChartRow row = rows.get(index);
        if (row.pinned && event.x() >= removeX() - 4 && event.x() < removeX() + GLYPH + 4) {
          unpin(row.id);
          return true;
        }
        inspector.commit(row);
        focusRow = index;
        return true;
      }
      if (inside(event.x(), event.y(), stageX, tickY, stageW, tickH)) {
        inspector.commit(tick);
        return true;
      }
      if (stripShown && inside(event.x(), event.y(), strip.x(), strip.y(), strip.w(), strip.h())) {
        deep = true;
        return true;
      }
    }
    if (columnShown) {
      int incident = incidentAt(event.x(), event.y());
      if (incident >= 0) {
        openIncident(open.get(incident));
        return true;
      }
    }
    return false;
  }

  private void hover(double x, double y) {
    boolean stageShown = width == Columns.Width.WIDE || !deep;
    boolean columnShown = width == Columns.Width.WIDE || deep;
    Object item = null;
    boolean inPlot = stageShown && x >= plotX && x < plotX + plotW && y >= tickY && y < axisY;
    pointer = inPlot ? Math.max(0.0, Math.min(1.0, (x - plotX) / Math.max(1, plotW - 1))) : Double.NaN;
    if (stageShown) {
      int index = rowAt(x, y);
      if (index >= 0) {
        item = rows.get(index);
      } else if (inside(x, y, stageX, tickY, stageW, tickH)) {
        item = tick;
      }
    }
    if (item == null && columnShown) {
      int incident = incidentAt(x, y);
      if (incident >= 0) {
        item = open.get(incident);
      } else if (inside(x, y, columnX, signalFacts.y(), columnW, signalFacts.h())) {
        int signal = (int) ((y - signalFacts.y()) / Tokens.ROW_FACT);
        item = signal >= 0 && signal < signals.size() ? signals.get(signal) : null;
      }
    }
    if (item != null) {
      inspector.preview(item);
    } else {
      inspector.leave(Motion.now());
    }
  }

  private int rowAt(double x, double y) {
    if (!inside(x, y, stageX, areaY, stageW - ScrollArea.BAR_W - 2, areaH)) {
      return -1;
    }
    int index = (int) ((y - areaY + rowsArea.offset()) / ROW_H);
    return index >= 0 && index < rows.size() ? index : -1;
  }

  private int incidentAt(double x, double y) {
    if (!inside(x, y, columnX, incidentsPane.bodyY(), columnW, incidentsPane.bodyH())) {
      return -1;
    }
    int index = (int) ((y - incidentsPane.bodyY()) / Tokens.ROW);
    return index >= 0 && index < Math.min(open.size(), MAX_INCIDENT_ROWS) ? index : -1;
  }

  private int removeX() {
    return plotX + plotW - unitW - valueW - Tokens.ROW;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return rowsArea.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    keyboard = true;
    int key = event.key();
    if (key == KEY_LEFT_BRACKET || key == KEY_RIGHT_BRACKET) {
      window(window.step(key == KEY_LEFT_BRACKET ? -1 : 1));
      return true;
    }
    if (rowsArea.key(event)) {
      return true;
    }
    if (key == UiKeys.TAB && !event.control()) {
      incidentsFocused = !incidentsFocused && !open.isEmpty();
      if (incidentsFocused) {
        focusIncident = Math.max(0, Math.min(focusIncident, open.size() - 1));
        inspector.preview(open.get(focusIncident));
      }
      return true;
    }
    if (incidentsFocused) {
      return incidentKey(key);
    }
    switch (key) {
      case UiKeys.UP:
        focus(focusRow - 1);
        return true;
      case UiKeys.DOWN:
        focus(focusRow + 1);
        return true;
      case UiKeys.RIGHT:
        if (width != Columns.Width.WIDE && !deep) {
          deep = true;
          return true;
        }
        return false;
      case UiKeys.LEFT:
        if (deep) {
          deep = false;
          return true;
        }
        return false;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        if (focusRow == rows.size()) {
          return add.activate();
        }
        if (focusRow >= 0 && focusRow < rows.size()) {
          inspector.commit(rows.get(focusRow));
          return true;
        }
        if (width != Columns.Width.WIDE && !deep) {
          deep = true;
          return true;
        }
        return false;
      case UiKeys.DELETE:
        if (focusRow >= 0 && focusRow < rows.size() && rows.get(focusRow).pinned) {
          unpin(rows.get(focusRow).id);
          focus(Math.min(focusRow, rows.size() - 1));
          return true;
        }
        return false;
      default:
        return false;
    }
  }

  private boolean incidentKey(int key) {
    switch (key) {
      case UiKeys.UP:
      case UiKeys.DOWN:
        focusIncident = Math.max(0, Math.min(open.size() - 1, focusIncident + (key == UiKeys.UP ? -1 : 1)));
        inspector.preview(open.get(focusIncident));
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        if (focusIncident >= 0 && focusIncident < open.size()) {
          openIncident(open.get(focusIncident));
          return true;
        }
        return false;
      default:
        return false;
    }
  }

  private void focus(int index) {
    focusRow = Math.max(-1, Math.min(rows.size(), index));
    if (focusRow == -1) {
      inspector.preview(tick);
      return;
    }
    rowsArea.reveal(focusRow * ROW_H, focusRow * ROW_H + (focusRow == rows.size() ? Tokens.ROW : ROW_H));
    if (focusRow < rows.size()) {
      inspector.preview(rows.get(focusRow));
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (codePoint == '[' || codePoint == ']') {
      window(window.step(codePoint == '[' ? -1 : 1));
      return true;
    }
    return false;
  }

  @Override
  public void index(PaletteSink sink) {
    MetricHistoryDescriptorDto[] list = catalog.value();
    if (list == null) {
      return;
    }
    for (MetricHistoryDescriptorDto metric : list) {
      if (!metric.available()) {
        continue;
      }
      String id = metric.id();
      String unit = metric.unit();
      sink.add(new PaletteEntry(PaletteEntry.Kind.METRIC, id, Readable.label(id, metric.name()), () -> {
        HudFeed.Sample sample = feed.value(id);
        return sample.available ? measure(sample.display, Readable.unit(id, sample.suffix, unit)) : null;
      }, () -> {
        pin(id);
        if (host != null) {
          host.go(Route.of("health"));
        }
      }, null));
    }
  }

  @Override
  public String qa(String command, String[] args) {
    if (!"health".equals(command)) {
      return null;
    }
    String verb = args.length > 0 ? args[0] : "state";
    String argument = args.length > 1 ? args[1] : "";
    boolean ok = true;
    switch (verb) {
      case "window":
        window(HealthWindow.of(argument));
        ok = window.id().equals(argument);
        break;
      case "pin":
        ok = pin(argument);
        break;
      case "unpin":
        ok = unpin(argument);
        break;
      case "scrub":
        pointer = "off".equals(argument) ? Double.NaN : Double.parseDouble(argument);
        hoverItem(args.length > 2 ? args[2] : "");
        break;
      case "names":
        return names();
      case "incident":
        ok = !open.isEmpty();
        if (ok) {
          openIncident(open.get(0));
        }
        break;
      case "state":
        break;
      default:
        ok = false;
        break;
    }
    return (ok ? "ok" : "FAIL") + " health " + String.join(" ", args) + " -> " + summaryLine();
  }

  /** Points the inspector at row {@code id} as a hover would, for scripted shots. */
  private void hoverItem(String id) {
    if (id.isEmpty()) {
      return;
    }
    if (TICK.equals(id)) {
      inspector.preview(tick);
      return;
    }
    for (ChartRow row : rows) {
      if (row.id.equals(id)) {
        inspector.preview(row);
      }
    }
  }

  private String summaryLine() {
    StringBuilder out = new StringBuilder();
    out.append("window=").append(window.id()).append(" tick=").append(tick.value).append(' ').append(tick.unit)
        .append(" budget=").append(tick.budget).append(" points=").append(tick.series.size()).append(" state=")
        .append(stateText).append(" open=").append(open.size()).append(" rows=");
    for (ChartRow row : rows) {
      out.append(row.id).append(row.pinned ? "*" : "").append('[').append(row.label).append('=').append(row.value)
          .append(row.unit.isEmpty() ? "" : " " + row.unit).append(" n=").append(row.series.size()).append("] ");
    }
    out.append("signals=");
    for (Signal signal : signals) {
      out.append(signal.label).append('=').append(signal.shown).append("; ");
    }
    out.append("cursor=").append(Double.isNaN(cursor) ? "off" : cursorText);
    return out.toString();
  }

  /** Every catalog id with its label and unit; fall-throughs to a cleaned server name are counted. */
  private String names() {
    MetricHistoryDescriptorDto[] list = catalog.value();
    if (list == null) {
      return "FAIL health names: catalog not loaded";
    }
    int fallThrough = 0;
    for (MetricHistoryDescriptorDto metric : list) {
      String label = Readable.label(metric.id(), metric.name());
      boolean named = !Lang.get("react.client.metric." + metric.id()).equals("react.client.metric." + metric.id());
      if (!named) {
        fallThrough++;
      }
      Qa.log("name " + metric.id() + " | " + metric.name() + " | " + label + " | "
          + Readable.unit(metric.id(), metric.suffix(), metric.unit()) + (named ? "" : " | family"));
    }
    return "ok health names count=" + list.length + " unnamed=" + fallThrough;
  }

  private static String known(String prefix, String value) {
    String key = prefix + value.toLowerCase(Locale.ROOT);
    String text = Lang.get(key);
    return key.equals(text) ? Readable.clean(value) : text;
  }

  /** Where time {@code atMs} sits on an axis of {@code spanMs} ending at {@code endMs}: 0 at the left, 1 at the right. */
  static double position(long atMs, long endMs, long spanMs) {
    return 1.0 - (double) (endMs - atMs) / Math.max(1L, spanMs);
  }

  private static Glyph statusGlyph(int status) {
    return status == Tokens.BAD ? Glyph.BAD : status == Tokens.WARN ? Glyph.WARN : Glyph.GOOD;
  }

  private static boolean inside(double px, double py, int x, int y, int w, int h) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }
}
