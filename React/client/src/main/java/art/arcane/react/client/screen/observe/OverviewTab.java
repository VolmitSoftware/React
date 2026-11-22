package art.arcane.react.client.screen.observe;

import art.arcane.react.api.web.dto.EnvironmentDto;
import art.arcane.react.api.web.dto.IncidentContributorDto;
import art.arcane.react.api.web.dto.IncidentDto;
import art.arcane.react.api.web.dto.SummaryDto;
import art.arcane.react.api.web.dto.WorldDto;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.data.Status;
import art.arcane.react.client.screen.Loading;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.AreaGraph;
import art.arcane.react.client.ui.kit.StatChip;
import art.arcane.react.core.incident.IncidentRecord;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Headline values, TPS and MSPT over the stream window, and incident mode with what drives it. */
public final class OverviewTab extends ObserveTab {
  static final String TPS = "ticks-per-second";
  static final String MSPT = "tick-time";
  static final String PLAYERS = "players";
  static final String CHUNKS = "chunks";
  static final String ENTITIES = "entities";
  static final String MEMORY = "memory-used";
  static final int CHIP_H = 30;
  static final int ENV_H = 12;
  static final int MAX_ROWS = 8;

  private final String incidentsLabel = caption("react.client.observe.overview.incidents");
  private final String openLabel = label("react.client.observe.overview.open");
  private final String noIncidents = label("react.client.observe.overview.none");
  private final String tpsLabel = caption("react.client.observe.overview.tps");
  private final String msptLabel = caption("react.client.observe.overview.mspt");
  private final StatChip tpsChip = held(new StatChip(tpsLabel, Glyph.TPS));
  private final StatChip msptChip = held(new StatChip(msptLabel, Glyph.MSPT));
  private final StatChip playersChip =
      held(new StatChip(caption("react.client.observe.overview.players"), Glyph.PLAYER));
  private final StatChip chunksChip =
      held(new StatChip(caption("react.client.observe.overview.chunks"), Glyph.CHUNK));
  private final StatChip entitiesChip =
      held(new StatChip(caption("react.client.observe.overview.entities"), Glyph.ENTITY));
  private final StatChip memoryChip =
      held(new StatChip(caption("react.client.observe.overview.memory"), Glyph.MEMORY));
  private final StatChip[] chips = {tpsChip, msptChip, playersChip, chunksChip, entitiesChip, memoryChip};
  private final AreaGraph tpsGraph = held(new AreaGraph());
  private final AreaGraph msptGraph = held(new AreaGraph());
  private final ApiHandle<SummaryDto> summary;
  private final ApiHandle<IncidentDto> incidents;
  private final ApiHandle<EnvironmentDto> environment;
  private final ApiHandle<WorldDto[]> worlds;
  private long incidentsRevision = -1L;
  private long environmentRevision = -1L;
  private long summaryRevision = -1L;
  private long worldsRevision = -1L;
  private String stateText = Tokens.MISSING;
  private int stateStatus;
  private String openText = "";
  private String environmentText = "";
  private final List<String> rowText = new ArrayList<>();
  private final List<String> rowValue = new ArrayList<>();
  private final List<Integer> rowStatus = new ArrayList<>();
  private double budgetMs = Double.NaN;
  private double panicMs = Double.NaN;
  private int panelX;
  private int panelW;
  private int graphsY;
  private int graphsH;

  public OverviewTab() {
    this(Sources.live());
  }

  public OverviewTab(Sources sources) {
    super(sources, "overview", Glyph.TPS);
    summary = sources.api().get("/api/v1/summary", SummaryDto.class, 5_000L);
    incidents = sources.api().get("/api/v1/incidents", IncidentDto.class, 5_000L);
    environment = sources.api().get("/api/v1/environment", EnvironmentDto.class, 10_000L);
    worlds = sources.api().get("/api/v1/worlds", WorldDto[].class, 10_000L);
    tpsGraph.unit(label("react.client.observe.unit.tps"));
    msptGraph.unit(label("react.client.observe.unit.ms"));
  }

  @Override
  protected Set<String> samplers() {
    return Set.of(TPS, MSPT, PLAYERS, CHUNKS, ENTITIES, MEMORY);
  }

  @Override
  public void opened() {
    super.opened();
    tpsGraph.series(0, feed().history(TPS), tpsLabel);
    msptGraph.series(0, feed().history(MSPT), msptLabel);
  }

  @Override
  protected void layout() {
    int chipW = (w - (chips.length - 1) * Tokens.GUTTER) / chips.length;
    for (int index = 0; index < chips.length; index++) {
      chips[index].bounds(x + index * (chipW + Tokens.GUTTER), y, chipW, CHIP_H);
    }
    graphsY = y + CHIP_H + Tokens.GUTTER;
    graphsH = Math.max(0, h - CHIP_H - Tokens.GUTTER - ENV_H - Tokens.GRID);
    int graphW = columnW(8);
    int half = (graphsH - Tokens.GUTTER) / 2;
    tpsGraph.bounds(x, graphsY, graphW, half);
    msptGraph.bounds(x, graphsY + half + Tokens.GUTTER, graphW, graphsH - half - Tokens.GUTTER);
    panelX = columnX(8);
    panelW = x + w - panelX;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    refresh();
    HudFeed.Sample mspt = feed().value(MSPT);
    int tickStatus = mspt.available ? Status.tickMs(mspt.value, budgetMs, panicMs) : 0;
    chip(tpsChip, feed().value(TPS), tickStatus);
    chip(msptChip, mspt, tickStatus);
    chip(playersChip, feed().value(PLAYERS), 0);
    chip(chunksChip, feed().value(CHUNKS), 0);
    chip(entitiesChip, feed().value(ENTITIES), 0);
    chip(memoryChip, feed().value(MEMORY), 0);
    for (StatChip chip : chips) {
      chip.render(draw, context);
    }
    tpsGraph.render(draw, context);
    msptGraph.render(draw, context);
    renderIncidents(draw, context, theme);
    if (Loading.gate(draw, environment, x, y + h - ENV_H, w, ENV_H, theme, context.nowMs())) {
      draw.text(environmentText, x, y + h - ENV_H + 2, theme.sub(), UiFont.CAPTION);
    }
  }

  private void renderIncidents(UiDraw draw, RenderContext context, Theme theme) {
    int top = graphsY;
    section(draw, incidentsLabel, panelX, top, panelW, context.skin(), theme);
    if (!Loading.gate(draw, incidents, panelX, top + ROW, panelW, graphsH - ROW, theme, context.nowMs())) {
      return;
    }
    int lineY = top + ROW + 2;
    draw.text(stateText, panelX, lineY, stateStatus != 0 ? stateStatus : theme.text(), UiFont.BODY, true);
    if (!openText.isEmpty()) {
      valueRight(draw, openText, openLabel, panelX + panelW, lineY, 0, theme, UiFont.BODY);
    }
    lineY += ROW + 2;
    if (rowText.isEmpty()) {
      draw.text(noIncidents, panelX, lineY, theme.sub(), UiFont.CAPTION);
      return;
    }
    int bottom = graphsY + graphsH;
    for (int index = 0; index < rowText.size() && lineY + ROW <= bottom; index++) {
      draw.text(rowText.get(index), panelX, lineY + 2, theme.text(), UiFont.CAPTION);
      int status = rowStatus.get(index);
      String value = rowValue.get(index);
      draw.text(value, panelX + panelW - draw.textWidth(value, UiFont.CAPTION, true), lineY + 2,
          status != 0 ? status : theme.sub(), UiFont.CAPTION, true);
      lineY += ROW;
    }
  }

  private static void chip(StatChip chip, HudFeed.Sample sample, int status) {
    if (sample.available) {
      chip.value(sample.display, sample.suffix, status);
    } else {
      chip.missing();
    }
  }

  /** Rebuilds derived text when a handle's value moved; nothing happens on a steady frame. */
  private void refresh() {
    if (worlds.revision() != worldsRevision) {
      worldsRevision = worlds.revision();
      budgetMs = Double.NaN;
      panicMs = Double.NaN;
      WorldDto[] list = worlds.value();
      if (list != null) {
        for (WorldDto world : list) {
          budgetMs = Double.isNaN(budgetMs) ? world.budgetMs : Math.min(budgetMs, world.budgetMs);
          panicMs = Double.isNaN(panicMs) ? world.panicMs : Math.min(panicMs, world.panicMs);
        }
      }
    }
    if (summary.revision() != summaryRevision || incidents.revision() != incidentsRevision) {
      summaryRevision = summary.revision();
      incidentsRevision = incidents.revision();
      rebuildIncidents(summary.value(), incidents.value());
    }
    if (environment.revision() != environmentRevision) {
      environmentRevision = environment.revision();
      environmentText = environmentLine(environment.value());
    }
  }

  private void rebuildIncidents(SummaryDto summaryDto, IncidentDto incidentDto) {
    rowText.clear();
    rowValue.clear();
    rowStatus.clear();
    String state = incidentDto != null ? incidentDto.state
        : summaryDto != null && summaryDto.incident != null ? summaryDto.incident.state : null;
    stateText = state == null ? Tokens.MISSING : known("react.client.observe.overview.state.", state);
    stateStatus = Status.incidentState(state);
    openText = summaryDto != null && summaryDto.incident != null ? Integer.toString(summaryDto.incident.open) : "";
    if (incidentDto == null) {
      return;
    }
    if (incidentDto.incidents != null) {
      IncidentRecord[] records = incidentDto.incidents.clone();
      Arrays.sort(records, Comparator.comparingLong(IncidentRecord::occurredAtMs).reversed());
      for (IncidentRecord record : records) {
        if (rowText.size() >= MAX_ROWS) {
          break;
        }
        rowText.add(record.title() == null ? record.kind() : record.title());
        rowValue.add(record.severity() == null ? "" : record.severity());
        rowStatus.add(Status.severity(record.severity()));
      }
    }
    if (incidentDto.contributors != null) {
      IncidentContributorDto[] contributors = incidentDto.contributors.clone();
      Arrays.sort(contributors, Comparator.comparingDouble((IncidentContributorDto c) -> c.pressure).reversed());
      for (IncidentContributorDto contributor : contributors) {
        if (rowText.size() >= MAX_ROWS) {
          break;
        }
        if (!contributor.available) {
          continue;
        }
        rowText.add(contributor.label);
        rowValue.add(contributor.display == null ? Tokens.MISSING : contributor.display);
        rowStatus.add(Status.pressure(contributor.pressure));
      }
    }
  }

  static String environmentLine(EnvironmentDto dto) {
    if (dto == null) {
      return "";
    }
    List<String> parts = new ArrayList<>();
    if (dto.server != null) {
      if (dto.server.brand != null && !dto.server.brand.isEmpty()) {
        parts.add(dto.server.version == null || dto.server.version.isEmpty() ? dto.server.brand
            : dto.server.brand + " " + dto.server.version);
      }
      if (dto.server.uptimeSeconds > 0L) {
        parts.add(label("react.client.observe.overview.uptime") + " " + Format.durationSeconds(dto.server.uptimeSeconds));
      }
    }
    if (dto.jvm != null && dto.jvm.javaVersion != null && !dto.jvm.javaVersion.isEmpty()) {
      parts.add(label("react.client.observe.overview.java") + " " + dto.jvm.javaVersion);
    }
    if (dto.cpu != null && dto.cpu.cores > 0) {
      parts.add(dto.cpu.cores + " " + label("react.client.observe.overview.cores"));
    }
    return String.join("  /  ", parts);
  }
}
