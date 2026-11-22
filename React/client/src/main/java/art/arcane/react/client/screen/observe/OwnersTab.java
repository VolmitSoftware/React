package art.arcane.react.client.screen.observe;

import art.arcane.react.api.web.dto.OwnerCostDto;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.screen.Loading;
import art.arcane.react.client.screen.operate.ProfilerTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Donut;
import art.arcane.react.client.ui.kit.Table;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * What each plugin or mod costs the server thread, ranked, optionally by one kind of work. WIRE shows a stacked bar
 * over ranked rows, STRIP a table, SLAB a donut beside the rows. Selecting an owner opens the profiler on it.
 */
public final class OwnersTab extends ObserveTab {
  public static final String PROFILER_TAB = "profiler";
  static final int BAR_H = 6;
  static final int SUMMARY_H = 22;

  private final String allLabel = label("react.client.observe.owners.all");
  private final String totalUnit = label("react.client.observe.unit.ms_per_second");
  private final String idleLabel = label("react.client.observe.owners.idle");
  private final String noneLabel = label("react.client.observe.owners.none");
  private final ApiHandle<OwnerCostDto> cost;
  private final Choice kinds = new Choice((int index) -> rank());
  private final Donut donut = held(new Donut());
  private final Table table;
  private final List<String> kindIds = new ArrayList<>();
  private OwnerCostDto dto;
  private long costRevision = -1L;
  private String[] ids = new String[0];
  private String[] names = new String[0];
  private String[] msText = new String[0];
  private String[] shareText = new String[0];
  private String[] callsText = new String[0];
  private Icon[] icons = new Icon[0];
  private float[] shares = new float[0];
  private final float[] slices = new float[Tokens.SERIES_COUNT + 1];
  private int sliceCount;
  private String totalText = Tokens.MISSING;
  private boolean measuring;
  private int listX;
  private int listY;
  private int listW;

  public OwnersTab() {
    this(Sources.live());
  }

  public OwnersTab(Sources sources) {
    super(sources, "owners", Glyph.OWNER);
    cost = sources.api().get("/api/v1/owners/cost", OwnerCostDto.class, 2_000L);
    String noun = sources.session().ownerNoun().isEmpty() ? label("react.client.observe.owners.owner")
        : sources.session().ownerNoun();
    table = held(new Table(List.of(
        new Table.Column(noun.toUpperCase(Locale.ROOT), 4, 0, Table.Align.LEFT),
        new Table.Column(caption("react.client.observe.owners.ms"), 1, 0, Table.Align.RIGHT),
        new Table.Column(caption("react.client.observe.owners.share"), 1, 0, Table.Align.RIGHT),
        new Table.Column(caption("react.client.observe.owners.calls"), 1, 0, Table.Align.RIGHT))));
    table.onSelect(this::open);
    donut.onSelect((int slice) -> {
      if (slice >= 0 && slice < Math.min(Tokens.SERIES_COUNT, ids.length)) {
        open(slice);
      }
    });
    kinds.options(List.of(allLabel));
  }

  /** Owner ids in rank order, for the current kind. */
  public List<String> rankedIds() {
    return Arrays.asList(ids);
  }

  @Override
  protected void layout() {
    kinds.bounds(x, y + SUMMARY_H, w);
    int top = y + SUMMARY_H + Choice.HEIGHT + Tokens.GUTTER;
    int height = Math.max(0, y + h - top);
    table.bounds(x, top, w, height);
    int donutW = Math.min(columnW(5), 2 * height);
    donut.bounds(x, top, donutW, donutW / 2 + 2);
    listX = x;
    listY = top + BAR_H + Tokens.GUTTER;
    listW = w;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    refresh();
    if (!Loading.gate(draw, cost, x, y, w, h, theme, context.nowMs())) {
      return;
    }
    draw.text(totalText, x, y, theme.text(), UiFont.TITLE, true);
    int totalW = draw.textWidth(totalText, UiFont.TITLE, true);
    draw.text(totalUnit, x + totalW + 4, y + draw.lineHeight(UiFont.TITLE) - draw.lineHeight(UiFont.CAPTION),
        theme.sub(), UiFont.CAPTION);
    if (!measuring) {
      draw.text(idleLabel, x + w - draw.textWidth(idleLabel, UiFont.CAPTION), y + 2, theme.sub(), UiFont.CAPTION);
    }
    kinds.render(draw, context);
    if (ids.length == 0) {
      draw.text(noneLabel, x, table.y() + 2, theme.sub(), UiFont.CAPTION);
      return;
    }
    Style style = context.style();
    if (style == Style.STRIP) {
      table.render(draw, context);
    } else if (style == Style.SLAB) {
      donut.render(draw, context);
      int left = donut.x() + donut.w() + Tokens.GUTTER;
      renderRows(draw, context, theme, left, table.y(), x + w - left);
    } else {
      renderBar(draw, theme, x, table.y(), w);
      renderRows(draw, context, theme, listX, listY, listW);
    }
  }

  private void renderBar(UiDraw draw, Theme theme, int left, int top, int width) {
    int cursor = left;
    float rest = 1.0F;
    for (int rank = 0; rank < Math.min(Tokens.SERIES_COUNT, shares.length); rank++) {
      int segment = Math.round(shares[rank] * width);
      if (segment > 0) {
        draw.fill(cursor, top, Math.min(left + width, cursor + segment - 1), top + BAR_H, Tokens.series(theme, rank));
      }
      cursor += segment;
      rest -= shares[rank];
    }
    if (rest > 0.0F && cursor < left + width) {
      draw.fill(cursor, top, left + width, top + BAR_H, Tokens.seriesOther(theme));
    }
  }

  /** Ranked rows: swatch, owner icon, name, ms per second and share; the hovered row is raised. */
  private void renderRows(UiDraw draw, RenderContext context, Theme theme, int left, int top, int width) {
    int bottom = y + h;
    int shareW = draw.textWidth("100.0%", UiFont.CAPTION) + Tokens.GUTTER;
    for (int rank = 0; rank < ids.length && top + rank * ROW + ROW <= bottom + 1; rank++) {
      int rowY = top + rank * ROW;
      if (inside(context.mouseX(), context.mouseY(), left, rowY, width, ROW)) {
        draw.fill(left, rowY, left + width, rowY + ROW, theme.faint());
      }
      int swatch = rank < Tokens.SERIES_COUNT ? Tokens.series(theme, rank) : Tokens.seriesOther(theme);
      draw.fill(left + 1, rowY + 5, left + 5, rowY + 9, swatch);
      draw.icon(icons[rank], left + 8, rowY + (ROW - ICON) / 2, ICON, theme.sub());
      int textY = rowY + (ROW - draw.lineHeight(UiFont.BODY)) / 2;
      draw.text(names[rank], left + 8 + ICON + 5, textY, theme.text(), UiFont.BODY);
      draw.text(shareText[rank], left + width - draw.textWidth(shareText[rank], UiFont.CAPTION), textY + 1, theme.sub(),
          UiFont.CAPTION);
      valueRight(draw, msText[rank], "", left + width - shareW, textY, 0, theme, UiFont.BODY);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (kinds.mouse(event)) {
      return true;
    }
    Style style = Tokens.current().style();
    if (style == Style.STRIP) {
      return table.mouse(event);
    }
    if (style == Style.SLAB && donut.mouse(event)) {
      return true;
    }
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    int top = style == Style.SLAB ? table.y() : listY;
    int left = style == Style.SLAB ? donut.x() + donut.w() + Tokens.GUTTER : listX;
    if (event.x() < left || event.y() < top) {
      return false;
    }
    int rank = (int) ((event.y() - top) / ROW);
    if (rank >= 0 && rank < ids.length && event.x() < x + w) {
      open(rank);
      return true;
    }
    return false;
  }

  /** Opens the profiler narrowed to the owner at {@code rank}. */
  void open(int rank) {
    if (rank >= 0 && rank < ids.length) {
      ProfilerTab.showOwner(ids[rank]);
      navigator.open(PROFILER_TAB, ids[rank]);
    }
  }

  private void refresh() {
    if (cost.revision() == costRevision) {
      return;
    }
    costRevision = cost.revision();
    dto = cost.value();
    List<String> labels = new ArrayList<>();
    labels.add(allLabel);
    kindIds.clear();
    if (dto != null && dto.kinds != null) {
      for (OwnerCostDto.KindDto kind : dto.kinds) {
        kindIds.add(kind.kind);
        labels.add(kind.label == null || kind.label.isEmpty() ? kind.kind : kind.label);
      }
    }
    int keep = kinds.selected();
    kinds.options(labels);
    kinds.select(keep);
    rank();
  }

  /** Re-ranks the owners for the selected kind and rebuilds every derived string. */
  private void rank() {
    if (dto == null || dto.owners == null) {
      ids = new String[0];
      table.rows(0, Table.Cells.EMPTY);
      donut.data(slices, 0);
      totalText = Tokens.MISSING;
      return;
    }
    measuring = dto.measuring;
    String kind = kinds.selected() == 0 || kinds.selected() > kindIds.size() ? null : kindIds.get(kinds.selected() - 1);
    OwnerCostDto.OwnerDto[] owners = dto.owners.clone();
    double[] ms = new double[owners.length];
    for (int index = 0; index < owners.length; index++) {
      ms[index] = cost(owners[index], kind, measuring);
    }
    Integer[] order = new Integer[owners.length];
    for (int index = 0; index < order.length; index++) {
      order[index] = index;
    }
    Arrays.sort(order, (Integer a, Integer b) -> Double.compare(ms[b], ms[a]));
    double total = 0.0;
    for (double value : ms) {
      total += value;
    }
    int count = owners.length;
    ids = new String[count];
    names = new String[count];
    msText = new String[count];
    shareText = new String[count];
    callsText = new String[count];
    icons = new Icon[count];
    shares = new float[count];
    for (int rank = 0; rank < count; rank++) {
      OwnerCostDto.OwnerDto owner = owners[order[rank]];
      double value = ms[order[rank]];
      ids[rank] = owner.id;
      names[rank] = owner.name == null || owner.name.isEmpty() ? owner.id : owner.name;
      msText[rank] = Format.number(value);
      shares[rank] = total > 0.0 ? (float) (value / total) : 0.0F;
      shareText[rank] = total > 0.0 ? Format.fraction(shares[rank]) : Tokens.MISSING;
      callsText[rank] = Format.count(owner.calls);
      icons[rank] = Icon.owner(owner.id);
    }
    totalText = Format.number(total);
    Arrays.fill(slices, 0.0F);
    sliceCount = 0;
    float other = 0.0F;
    for (int rank = 0; rank < count; rank++) {
      if (rank < Tokens.SERIES_COUNT) {
        slices[sliceCount++] = (float) ms[order[rank]];
      } else {
        other += (float) ms[order[rank]];
      }
    }
    if (other > 0.0F) {
      slices[sliceCount++] = other;
    }
    donut.data(slices, total > 0.0 ? sliceCount : 0);
    donut.center(totalText, totalUnit);
    table.rows(count, new Table.Cells() {
      @Override
      public String text(int row, int column) {
        switch (column) {
          case 0:
            return names[row];
          case 1:
            return msText[row];
          case 2:
            return shareText[row];
          default:
            return callsText[row];
        }
      }

      @Override
      public Icon icon(int row, int column) {
        return column == 0 ? icons[row] : null;
      }
    });
  }

  /** ms per second for {@code kind}, or in total; the smoothed recent value while nothing measures. */
  static double cost(OwnerCostDto.OwnerDto owner, String kind, boolean measuring) {
    if (kind != null) {
      Double value = owner.kinds == null ? null : owner.kinds.get(kind);
      return value == null ? 0.0 : value;
    }
    return measuring ? owner.msPerSecond : owner.recentMsPerSecond;
  }
}
