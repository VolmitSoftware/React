package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.heatmap.HeatmapCellDto;
import art.arcane.react.api.web.heatmap.HeatmapDto;
import art.arcane.react.api.web.heatmap.HeatmapSummaryDto;
import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.api.web.profiler.SnapshotStore;
import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.ClientOperateApi;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class SnapshotsTab implements ConsoleTab {
  static final int FILTER = 1;
  static final int OPEN = 2;
  static final int DELETE = 3;
  static final int TAKE_PROFILE = 4;
  static final int TAKE_HEATMAP = 5;
  static final int HEATMAP_PREV = 6;
  static final int HEATMAP_NEXT = 7;
  static final int BACK = 8;
  static final long LIST_MS = 5000L;
  static final long FROZEN_MS = Long.MAX_VALUE;
  private static final int BAR_H = 16;
  private static final int SCROLL_STEP = 24;
  private static final String[] FILTERS = {null, SnapshotStore.PROFILE, SnapshotStore.HEATMAP};
  private static final long NOTICE_MS = 4000L;
  private static final HeatmapSummaryDto[] NO_HEATMAPS = new HeatmapSummaryDto[0];
  private static final HeatmapCellDto[] NO_CELLS = new HeatmapCellDto[0];

  private final OperateApi api;
  private final Supplier<ClientRole> role;
  private final ZoneId zone;
  private final Hits hits = new Hits();
  private final ConfirmBox confirm = new ConfirmBox();
  private final ProfileView frozen;
  private final Fitter primary = new Fitter();
  private final Fitter secondary = new Fitter();
  private final Fitter tertiary = new Fitter();
  private final List<Row> rows = new ArrayList<>();
  private final String[] filterLabels = {Lang.get("react.client.operate.snapshots.all"),
      Lang.get("react.client.operate.snapshots.profiles"), Lang.get("react.client.operate.snapshots.heatmaps")};
  private final String profileLabel = Lang.get("react.client.operate.snapshots.take.profile");
  private final String heatmapLabel = Lang.get("react.client.operate.snapshots.take.heatmap");
  private final String deleteLabel = Lang.get("react.client.operate.snapshots.delete");
  private final String emptyText = Lang.get("react.client.operate.snapshots.empty");
  private final String kindCaption = Lang.get("react.client.operate.snapshots.col.kind");
  private final String labelCaption = Lang.get("react.client.operate.snapshots.col.label");
  private final String createdCaption = Lang.get("react.client.operate.snapshots.col.created");
  private final String sizeCaption = Lang.get("react.client.operate.snapshots.col.size");
  private final String noCells = Lang.get("react.client.operate.snapshots.cells.none");
  private int x;
  private int y;
  private int w;
  private int h;
  private int filter;
  private int heatmapIndex;
  private int scroll;
  private int contentHeight;
  private SnapshotStore.Listing shownListing;
  private Row open;
  private String openPath;
  private OperateApi.Resource<?> pending;
  private String noticeText;
  private int noticeColor;
  private long noticeUntil;

  public SnapshotsTab() {
    this(new ClientOperateApi(), () -> ReactClient.session().role(), ReactClient.session().ownerNoun(),
        ZoneId.systemDefault());
  }

  SnapshotsTab(OperateApi api, Supplier<ClientRole> role, String ownerNoun, ZoneId zone) {
    this.api = api;
    this.role = role;
    this.frozen = new ProfileView(ownerNoun, false);
    this.zone = zone;
  }

  @Override
  public String id() {
    return "snapshots";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.snapshots";
  }

  @Override
  public Glyph glyph() {
    return Glyph.SNAPSHOT;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    this.x = x;
    this.y = y;
    this.w = w;
    this.h = h;
  }

  int rows() {
    return rows.size();
  }

  boolean frozenOpen() {
    return open != null;
  }

  ProfileView frozenView() {
    return frozen;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    hits.clear();
    finishPending(context);
    if (open != null) {
      renderFrozen(draw, context);
    } else {
      renderList(draw, context);
    }
    if (noticeText != null && context.nowMs() < noticeUntil) {
      Paint.rightText(draw, primary.fit(draw, noticeText, w / 2, UiFont.CAPTION, false, context.style()), x + w,
          y + h - draw.lineHeight(UiFont.CAPTION), noticeColor, UiFont.CAPTION, false);
    }
    confirm.render(draw, context, hits, x, y, w, h, tertiary);
  }

  private void renderList(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int tabX = x;
    for (int index = 0; index < FILTERS.length; index++) {
      int tabW = Paint.buttonWidth(draw, filterLabels[index], null) + 4;
      Paint.tab(draw, context, hits, tabX, y, tabW, BAR_H, filterLabels[index], null, index == filter, FILTER, index);
      tabX += tabW + 2;
    }
    boolean operate = Access.operate(role.get());
    OperateApi.Resource<Bodies.Heatmaps> heatmaps = api.get(Bodies.HEATMAPS, Bodies.Heatmaps.class, LIST_MS);
    HeatmapSummaryDto[] maps = heatmaps.value() == null || heatmaps.value().data() == null
        ? NO_HEATMAPS : heatmaps.value().data();
    if (heatmapIndex >= maps.length) {
      heatmapIndex = 0;
    }
    int right = x + w;
    int heatW = Paint.buttonWidth(draw, heatmapLabel, Glyph.CAMERA);
    right -= heatW;
    Paint.button(draw, context, hits, right, y + 1, heatW, BAR_H - 2, heatmapLabel, Glyph.CAMERA,
        operate && maps.length > 0 && pending == null, false, TAKE_HEATMAP, 0);
    int stepW = 12;
    right -= stepW + 3;
    Paint.button(draw, context, hits, right, y + 2, stepW, BAR_H - 4, "", Glyph.PLUS, maps.length > 1, false,
        HEATMAP_NEXT, 0);
    String mapName = maps.length == 0 ? Tokens.MISSING : maps[heatmapIndex].label();
    String mapShown = secondary.fit(draw, mapName, 90, UiFont.CAPTION, true, context.style());
    int mapW = draw.textWidth(mapShown, UiFont.CAPTION, true);
    right -= mapW + 4;
    draw.text(mapShown, right, Paint.textY(draw, y, BAR_H, UiFont.CAPTION), theme.sub(), UiFont.CAPTION, true);
    right -= stepW + 4;
    Paint.button(draw, context, hits, right, y + 2, stepW, BAR_H - 4, "", Glyph.MINUS, maps.length > 1, false,
        HEATMAP_PREV, 0);
    int profileW = Paint.buttonWidth(draw, profileLabel, Glyph.CAMERA);
    right -= profileW + 8;
    Paint.button(draw, context, hits, right, y + 1, profileW, BAR_H - 2, profileLabel, Glyph.CAMERA,
        operate && pending == null, false, TAKE_PROFILE, 0);
    context.skin().divider(draw, x, x + w, y + BAR_H + 2, theme);

    OperateApi.Resource<Bodies.Listing> listing = api.get(listPath(), Bodies.Listing.class, LIST_MS);
    int top = y + BAR_H + 6;
    int listH = y + h - top;
    if (!Paint.state(draw, context, listing, x, top, w, listH)) {
      return;
    }
    rebuild(listing.value().data());
    if (rows.isEmpty()) {
      draw.text(emptyText, x, top + 2, theme.sub(), UiFont.BODY);
      return;
    }
    draw.pushScissor(x, top, x + w, top + listH);
    Style style = context.style();
    if (style == Style.SLAB) {
      renderCards(draw, context, theme, top, listH, operate);
    } else {
      renderRows(draw, context, theme, style, top, listH, operate);
    }
    draw.popScissor();
  }

  private void renderRows(UiDraw draw, RenderContext context, Theme theme, Style style, int top, int listH,
                          boolean operate) {
    int rowH = style == Style.STRIP ? 13 : 16;
    int actionsW = 34;
    int sizeRight = x + w - actionsW - 6;
    int createdX = sizeRight - 46 - 72;
    int labelW = (createdX - x - 18) * 2 / 5;
    int summaryX = x + 18 + labelW + 6;
    int rowsTop = top;
    if (style == Style.STRIP) {
      Paint.caption(draw, theme, kindCaption, x, top);
      Paint.caption(draw, theme, labelCaption, x + 18, top);
      Paint.caption(draw, theme, createdCaption, createdX, top);
      Paint.rightText(draw, sizeCaption, sizeRight, top, theme.sub(), UiFont.CAPTION, true);
      context.skin().divider(draw, x, x + w, top + 9, theme);
      rowsTop += 11;
    }
    for (int index = 0; index < rows.size(); index++) {
      Row row = rows.get(index);
      int ry = rowsTop + index * rowH - scroll;
      if (ry + rowH < top || ry > top + listH) {
        continue;
      }
      if (Paint.hover(context, x, ry, w, rowH)) {
        draw.fill(x, ry, x + w, ry + rowH, theme.faint());
      }
      int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
      draw.glyph(row.glyph, x + 2, ry + (rowH - 9) / 2, 9, theme.line());
      hits.add(x, Math.max(ry, top), w - actionsW, rowH, OPEN, index);
      draw.text(primary.fit(draw, row.label, labelW, UiFont.BODY, true, context.style()), x + 18, ty, theme.text(),
          UiFont.BODY, true);
      draw.text(secondary.fit(draw, row.summary, createdX - summaryX - 6, UiFont.CAPTION, false, context.style()),
          summaryX, ty + 1, theme.sub(), UiFont.CAPTION);
      draw.text(row.created, createdX, ty + 1, theme.sub(), UiFont.CAPTION);
      Paint.rightText(draw, row.size, sizeRight, ty + 1, theme.sub(), UiFont.CAPTION, false);
      rowActions(draw, context, x + w - actionsW, ry + (rowH - 12) / 2, index, operate);
      if (style == Style.STRIP) {
        draw.hairlineH(x, x + w, ry + rowH - 1, theme.faint());
      } else {
        context.skin().divider(draw, x + 18, x + w, ry + rowH - 1, theme);
      }
    }
    contentHeight = rowsTop - top + rows.size() * rowH;
  }

  private void renderCards(UiDraw draw, RenderContext context, Theme theme, int top, int listH, boolean operate) {
    int cardH = 30;
    for (int index = 0; index < rows.size(); index++) {
      Row row = rows.get(index);
      int cy = top + index * (cardH + 4) - scroll;
      if (cy + cardH < top || cy > top + listH) {
        continue;
      }
      context.skin().tile(draw, x, cy, w, cardH, theme, 0);
      if (Paint.hover(context, x, cy, w, cardH)) {
        draw.fill(x, cy, x + w, cy + cardH, theme.faint());
      }
      hits.add(x, Math.max(cy, top), w - 40, cardH, OPEN, index);
      draw.glyph(row.glyph, x + 6, cy + 6, 11, theme.line());
      draw.text(primary.fit(draw, row.label, w / 2, UiFont.BODY, true, context.style()), x + 22, cy + 5, theme.text(),
          UiFont.BODY, true);
      draw.text(secondary.fit(draw, row.summary, w - 120, UiFont.CAPTION, false, context.style()), x + 22, cy + 18,
          theme.sub(), UiFont.CAPTION);
      Paint.rightText(draw, row.created, x + w - 44, cy + 5, theme.sub(), UiFont.CAPTION, false);
      Paint.rightText(draw, row.size, x + w - 44, cy + 18, theme.sub(), UiFont.CAPTION, false);
      rowActions(draw, context, x + w - 36, cy + (cardH - 12) / 2, index, operate);
    }
    contentHeight = rows.size() * (cardH + 4);
  }

  private void rowActions(UiDraw draw, RenderContext context, int ax, int ay, int index, boolean operate) {
    Paint.button(draw, context, hits, ax, ay, 15, 12, "", Glyph.EYE, true, false, OPEN, index);
    Paint.button(draw, context, hits, ax + 18, ay, 15, 12, "", Glyph.DELETE, operate && pending == null, false, DELETE,
        index);
  }

  private void renderFrozen(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    Paint.button(draw, context, hits, x, y + 1, 16, BAR_H - 2, "", Glyph.BACK, true, false, BACK, 0);
    draw.glyph(open.glyph, x + 22, y + 3, 10, theme.line());
    draw.text(primary.fit(draw, open.label, w / 3, UiFont.BODY, true, context.style()), x + 36,
        Paint.textY(draw, y, BAR_H, UiFont.BODY), theme.text(), UiFont.BODY, true);
    Paint.rightText(draw, open.created, x + w, Paint.textY(draw, y, BAR_H, UiFont.CAPTION), theme.sub(), UiFont.CAPTION,
        false);
    String summary = secondary.fit(draw, open.summary, w / 2 - 70, UiFont.CAPTION, false, context.style());
    Paint.rightText(draw, summary, x + w - draw.textWidth(open.created, UiFont.CAPTION, false) - 10,
        Paint.textY(draw, y, BAR_H, UiFont.CAPTION), theme.sub(), UiFont.CAPTION, false);
    context.skin().divider(draw, x, x + w, y + BAR_H + 2, theme);
    int top = y + BAR_H + 6;
    int bodyH = y + h - top;
    if (SnapshotStore.HEATMAP.equals(open.kind)) {
      OperateApi.Resource<Bodies.HeatmapDocument> document = api.get(openPath, Bodies.HeatmapDocument.class, FROZEN_MS);
      if (Paint.state(draw, context, document, x, top, w, bodyH)) {
        Bodies.HeatmapSnapshot snapshot = document.value().data();
        renderHeatmap(draw, context, snapshot == null ? null : snapshot.data(), top, bodyH);
      }
      return;
    }
    OperateApi.Resource<Bodies.ProfileDocument> document = api.get(openPath, Bodies.ProfileDocument.class, FROZEN_MS);
    frozen.renderBar(draw, context, hits, x, top, w, 14);
    if (!Paint.state(draw, context, document, x, top + 20, w, bodyH - 20)) {
      return;
    }
    Bodies.ProfileSnapshot snapshot = document.value().data();
    ProfileDtos.Profile profile = snapshot == null ? null : snapshot.data();
    if (profile != null) {
      frozen.data(profile.owners(), profile.hot(), profile.tree());
      frozen.threads(profile.threads());
    }
    frozen.renderBody(draw, context, hits, x, top + 20, w, bodyH - 20);
  }

  private void renderHeatmap(UiDraw draw, RenderContext context, HeatmapDto map, int top, int bodyH) {
    Theme theme = context.theme();
    if (map == null || map.width <= 0 || map.height <= 0) {
      draw.text(Tokens.MISSING, x, top + 2, theme.sub(), UiFont.BODY);
      return;
    }
    int cell = Math.max(1, Math.min(w / map.width, bodyH / map.height));
    int gridW = cell * map.width;
    int gridH = cell * map.height;
    int gx = x + (w - gridW) / 2;
    int gy = top + (bodyH - gridH) / 2;
    draw.fill(gx, gy, gx + gridW, gy + gridH, theme.faint());
    Paint.outline(draw, gx - 1, gy - 1, gridW + 2, gridH + 2, theme.dim());
    HeatmapCellDto[] cells = map.cells == null ? NO_CELLS : map.cells;
    double max = map.max > map.min ? map.max : 0.0D;
    int size = Math.max(1, map.cellSizeChunks);
    for (HeatmapCellDto value : cells) {
      int column = Math.floorDiv(value.x - map.originChunkX, size);
      int row = Math.floorDiv(value.z - map.originChunkZ, size);
      if (column < 0 || row < 0 || column >= map.width || row >= map.height) {
        continue;
      }
      float heat = max <= 0.0D ? 0.0F : (float) Math.max(0.0D, Math.min(1.0D, (value.score - map.min) / (max - map.min)));
      int cx = gx + column * cell;
      int cy = gy + row * cell;
      draw.fill(cx, cy, cx + cell, cy + cell, Tokens.alpha(theme.lineRgb(), 0.08F + 0.92F * heat));
    }
    if (cells.length == 0) {
      int textW = draw.textWidth(noCells, UiFont.BODY, false);
      draw.text(noCells, gx + (gridW - textW) / 2, gy + gridH / 2 - 4, theme.sub(), UiFont.BODY);
    }
  }

  private String listPath() {
    String kind = FILTERS[filter];
    return kind == null ? Bodies.SNAPSHOTS : Bodies.SNAPSHOTS + "?kind=" + kind;
  }

  private void rebuild(SnapshotStore.Listing listing) {
    if (listing == shownListing) {
      return;
    }
    shownListing = listing;
    rows.clear();
    if (listing == null || listing.snapshots() == null) {
      return;
    }
    for (SnapshotStore.Meta meta : listing.snapshots()) {
      rows.add(new Row(meta, zone));
    }
  }

  private void finishPending(RenderContext context) {
    if (pending == null || pending.state() == ApiHandle.State.LOADING || pending.state() == ApiHandle.State.IDLE) {
      return;
    }
    if (pending.state() == ApiHandle.State.READY) {
      api.get(listPath(), Bodies.Listing.class, LIST_MS).invalidate();
    } else {
      noticeText = Paint.statusText(pending.status());
      noticeColor = Tokens.BAD;
      noticeUntil = context.nowMs() + NOTICE_MS;
    }
    pending = null;
  }

  void act(int code, int arg) {
    if (open != null && frozen.act(code, arg)) {
      return;
    }
    switch (code) {
      case FILTER:
        filter = arg;
        scroll = 0;
        break;
      case OPEN:
        if (arg >= 0 && arg < rows.size()) {
          open = rows.get(arg);
          openPath = Bodies.SNAPSHOTS + "/" + open.id;
          frozen.owner(null);
          frozen.view(ProfileView.View.OWNERS);
        }
        break;
      case BACK:
        open = null;
        break;
      case DELETE:
        if (arg >= 0 && arg < rows.size() && Access.operate(role.get())) {
          Row row = rows.get(arg);
          confirm.open(Lang.get("react.client.operate.snapshots.delete.confirm", row.label), row.summary, deleteLabel,
              DELETE, arg);
        }
        break;
      case TAKE_PROFILE:
        take(SnapshotStore.PROFILE, null);
        break;
      case TAKE_HEATMAP:
        OperateApi.Resource<Bodies.Heatmaps> heatmaps = api.get(Bodies.HEATMAPS, Bodies.Heatmaps.class, LIST_MS);
        HeatmapSummaryDto[] maps = heatmaps.value() == null ? null : heatmaps.value().data();
        if (maps != null && heatmapIndex < maps.length) {
          take(SnapshotStore.HEATMAP, maps[heatmapIndex].id());
        }
        break;
      case HEATMAP_PREV:
        heatmapIndex = Math.max(0, heatmapIndex - 1);
        break;
      case HEATMAP_NEXT:
        heatmapIndex++;
        break;
      default:
        break;
    }
  }

  private void take(String kind, String heatmapId) {
    if (!Access.operate(role.get())) {
      return;
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("kind", kind);
    if (heatmapId != null) {
      Map<String, Object> heatmap = new LinkedHashMap<>();
      heatmap.put("id", heatmapId);
      body.put("heatmap", heatmap);
    }
    pending = api.send(RequestMethod.POST, Bodies.SNAPSHOTS, body, Bodies.Meta.class);
  }

  private void confirmed() {
    confirm.close();
    int index = confirm.arg();
    if (confirm.code() == DELETE && index >= 0 && index < rows.size()) {
      pending = api.send(RequestMethod.DELETE, Bodies.SNAPSHOTS + "/" + rows.get(index).id, null, Bodies.Meta.class);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return confirm.isOpen();
    }
    int hit = hits.find(event.x(), event.y());
    if (confirm.isOpen()) {
      int code = hit == Hits.NONE ? Hits.NONE : hits.code(hit);
      if (code == ConfirmBox.OK) {
        confirmed();
      } else if (code == ConfirmBox.CANCEL) {
        confirm.close();
      }
      return true;
    }
    if (hit == Hits.NONE) {
      return false;
    }
    act(hits.code(hit), hits.arg(hit));
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (confirm.isOpen()) {
      return false;
    }
    if (open != null) {
      return frozen.scroll(mouseX, mouseY, amount);
    }
    int max = Math.max(0, contentHeight - (h - BAR_H - 6) + 8);
    scroll = Math.max(0, Math.min(max, scroll - (int) Math.round(amount * SCROLL_STEP)));
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    int answer = confirm.key(event);
    if (answer == ConfirmBox.OK) {
      confirmed();
      return true;
    }
    if (answer == ConfirmBox.CANCEL) {
      confirm.close();
      return true;
    }
    if (!confirm.isOpen() && open != null && event.action() == UiKeyEvent.Action.PRESS
        && event.key() == UiKeys.BACKSPACE) {
      open = null;
      return true;
    }
    return confirm.isOpen();
  }

  Hits hits() {
    return hits;
  }

  /** One listed snapshot with its strings formatted. */
  static final class Row {
    final String id;
    final String kind;
    final String label;
    final String summary;
    final String created;
    final String size;
    final Glyph glyph;

    Row(SnapshotStore.Meta meta, ZoneId zone) {
      this.id = meta.id();
      this.kind = meta.kind();
      this.label = meta.label() == null || meta.label().isBlank() ? meta.id() : meta.label();
      this.summary = meta.summary() == null ? "" : meta.summary();
      this.created = Format.stamp(meta.createdAt(), zone);
      this.size = Format.size(meta.bytes());
      this.glyph = SnapshotStore.HEATMAP.equals(meta.kind()) ? Glyph.HEATMAP : Glyph.PROFILER;
    }
  }
}
