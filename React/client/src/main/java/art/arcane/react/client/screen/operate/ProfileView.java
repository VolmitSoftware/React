package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.Lang;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Owners, hot methods, call tree and flame rows of one profile, live or frozen. Each style lays the lists out its own
 * way: WIRE as rows with leaders and tree connectors, STRIP as dense tables, SLAB as cards.
 */
final class ProfileView {
  static final int VIEW_TAB = 10;
  static final int OWNER_ROW = 11;
  static final int HOT_ROW = 12;
  static final int TREE_ROW = 13;
  static final int FLAME_BAR = 14;
  static final int FLAME_BACK = 15;
  static final int CLEAR_OWNER = 16;
  static final int MIN_DOWN = 17;
  static final int MIN_UP = 18;
  static final double[] MIN_PERCENTS = {0.1D, 0.25D, 0.5D, 1.0D, 2.0D, 5.0D};
  static final int DEFAULT_MIN = 2;

  private static final int INDENT = 9;
  private static final int FLAME_ROW = 11;
  private static final int SCROLL_STEP = 24;
  private static final int DARK_TEXT = 0xFF050A0E;

  private final String[] viewLabels = new String[View.values().length];
  private final String[] minLabels = new String[MIN_PERCENTS.length];
  private final String ownerCaption;
  private final boolean live;
  private final String methodCaption = Lang.get("react.client.operate.profiler.col.method");
  private final String samplesCaption = Lang.get("react.client.operate.profiler.col.samples");
  private final String shareCaption = Lang.get("react.client.operate.profiler.col.share");
  private final String selfCaption = Lang.get("react.client.operate.profiler.col.self");
  private final String totalCaption = Lang.get("react.client.operate.profiler.col.total");
  private final String topCaption = Lang.get("react.client.operate.profiler.col.top");
  private final String threadsCaption = Lang.get("react.client.operate.profiler.col.threads");
  private final String stateCaption = Lang.get("react.client.operate.profiler.col.state");
  private final String emptyText = Lang.get("react.client.operate.profiler.empty");
  private final CallTreeRows tree = new CallTreeRows();
  private final FlameLayout flame = new FlameLayout(this::rank);
  private final List<OwnerRow> owners = new ArrayList<>();
  private final List<HotRow> hot = new ArrayList<>();
  private final List<ThreadRow> threads = new ArrayList<>();
  private final Map<String, Integer> ranks = new HashMap<>();
  private final Map<String, String> ownerNames = new HashMap<>();
  private final Fitter primary = new Fitter();
  private final Fitter secondary = new Fitter();
  private final Fitter tertiary = new Fitter();
  private final int[] scroll = new int[View.values().length];
  private final int[] contentHeight = new int[View.values().length];
  private View view = View.OWNERS;
  private String owner;
  private String ownerLabel = "";
  private int minIndex = DEFAULT_MIN;
  private ProfileDtos.Owners ownersSource;
  private ProfileDtos.Hot hotSource;
  private String hotOwner;
  private ProfileDtos.Tree treeSource;
  private ProfileDtos.Threads threadsSource;
  private int bodyX;
  private int bodyY;
  private int bodyW;
  private int bodyH;

  /**
   * {@code ownerNoun} is the server's word for owners, "Mod" or "Plugin"; blank uses the generic caption. A frozen view
   * shows a saved tree, so it offers no tree threshold.
   */
  ProfileView(String ownerNoun, boolean live) {
    this.live = live;
    ownerCaption = ownerNoun == null || ownerNoun.isBlank() ? Lang.get("react.client.operate.profiler.col.owner")
        : ownerNoun.toUpperCase(Locale.ROOT);
    for (View value : View.values()) {
      viewLabels[value.ordinal()] = Lang.get("react.client.operate.profiler.view." + value.id);
    }
    for (int index = 0; index < MIN_PERCENTS.length; index++) {
      minLabels[index] = Lang.get("react.client.operate.profiler.min", Format.percent(MIN_PERCENTS[index]));
    }
  }

  View view() {
    return view;
  }

  void view(View value) {
    view = value;
  }

  /** The owner every list is narrowed to, or null. */
  String owner() {
    return owner;
  }

  void owner(String ownerId) {
    owner = ownerId;
    ownerLabel = ownerId == null ? "" : ownerNames.getOrDefault(ownerId, ownerId);
    tree.owner(ownerId);
    hotSource = null;
    scroll[View.HOT.ordinal()] = 0;
    scroll[View.TREE.ordinal()] = 0;
  }

  double minPercent() {
    return MIN_PERCENTS[minIndex];
  }

  CallTreeRows treeRows() {
    return tree;
  }

  FlameLayout flame() {
    return flame;
  }

  int ownerRows() {
    return owners.size();
  }

  int hotRows() {
    return hot.size();
  }

  /** Per-thread sample counts, listed under the owners. */
  void threads(ProfileDtos.Threads value) {
    if (value == null || value == threadsSource) {
      return;
    }
    threadsSource = value;
    threads.clear();
    if (value.threads() != null) {
      for (ProfileDtos.ThreadSamples thread : value.threads()) {
        if (thread.samples() > 0L) {
          threads.add(new ThreadRow(thread));
        }
      }
    }
  }

  /** Data for the lists; any may be null while it loads. Identical objects are not reformatted. */
  void data(ProfileDtos.Owners ownersValue, ProfileDtos.Hot hotValue, ProfileDtos.Tree treeValue) {
    if (ownersValue != null && ownersValue != ownersSource) {
      ownersSource = ownersValue;
      rebuildOwners();
    }
    if (hotValue != null && (hotValue != hotSource || !same(owner, hotOwner))) {
      hotSource = hotValue;
      hotOwner = owner;
      rebuildHot();
    }
    if (treeValue != null) {
      treeSource = treeValue;
      tree.tree(treeValue);
    }
  }

  /** The row bar: view tabs on the left, the owner filter and tree threshold on the right. */
  void renderBar(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h) {
    int tabX = x;
    for (View value : View.values()) {
      int tabW = Paint.buttonWidth(draw, viewLabels[value.ordinal()], value.glyph) + 4;
      Paint.tab(draw, context, hits, tabX, y, tabW, h, viewLabels[value.ordinal()], value.glyph, value == view,
          VIEW_TAB, value.ordinal());
      tabX += tabW + 2;
    }
    int right = x + w;
    if (view == View.TREE && live) {
      int stepW = 12;
      Paint.button(draw, context, hits, right - stepW, y + 1, stepW, h - 2, "", Glyph.PLUS,
          minIndex < MIN_PERCENTS.length - 1, false, MIN_UP, 0);
      String label = minLabels[minIndex];
      int labelW = draw.textWidth(label, UiFont.CAPTION, true);
      right -= stepW + 3;
      draw.text(label, right - labelW, Paint.textY(draw, y, h, UiFont.CAPTION), context.theme().sub(), UiFont.CAPTION,
          true);
      right -= labelW + 3;
      Paint.button(draw, context, hits, right - stepW, y + 1, stepW, h - 2, "", Glyph.MINUS, minIndex > 0, false,
          MIN_DOWN, 0);
      right -= stepW + 6;
    }
    if (view == View.FLAME && flame.focused()) {
      int backW = 14;
      Paint.button(draw, context, hits, right - backW, y + 1, backW, h - 2, "", Glyph.BACK, true, false, FLAME_BACK, 0);
      right -= backW + 6;
    }
    if (owner != null && view != View.OWNERS) {
      int chipW = Math.min(140, Paint.buttonWidth(draw, ownerLabel, Glyph.CLOSE));
      int chipX = Math.min(right - 30, Math.max(tabX + 4, right - chipW));
      Paint.button(draw, context, hits, chipX, y + 1, right - chipX, h - 2, ownerLabel, Glyph.CLOSE, true, true,
          CLEAR_OWNER, 0);
    }
  }

  void renderBody(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h) {
    bodyX = x;
    bodyY = y;
    bodyW = w;
    bodyH = h;
    int detailH = view == View.OWNERS ? 0 : draw.lineHeight(UiFont.CAPTION) + 4;
    int listH = h - detailH;
    draw.pushScissor(x, y, x + w, y + listH);
    int hovered = -1;
    switch (view) {
      case OWNERS:
        renderOwners(draw, context, hits, x, y, w, listH);
        break;
      case HOT:
        hovered = renderHot(draw, context, hits, x, y, w, listH);
        break;
      case TREE:
        hovered = renderTree(draw, context, hits, x, y, w, listH);
        break;
      default:
        hovered = renderFlame(draw, context, hits, x, y, w, listH);
        break;
    }
    draw.popScissor();
    if (detailH > 0) {
      renderDetail(draw, context, x, y + h - detailH + 3, w, hovered);
    }
  }

  boolean act(int code, int arg) {
    switch (code) {
      case VIEW_TAB:
        view = View.values()[arg];
        return true;
      case OWNER_ROW:
        if (arg >= 0 && arg < owners.size()) {
          owner(owners.get(arg).id);
          view = View.HOT;
        }
        return true;
      case HOT_ROW:
        if (arg >= 0 && arg < hot.size() && owner == null) {
          owner(hot.get(arg).owner);
        }
        return true;
      case TREE_ROW:
        tree.toggle(arg);
        return true;
      case FLAME_BAR:
        flame.focus(arg);
        return true;
      case FLAME_BACK:
        flame.focus(-1);
        return true;
      case CLEAR_OWNER:
        owner(null);
        return true;
      case MIN_DOWN:
        minIndex = Math.max(0, minIndex - 1);
        return true;
      case MIN_UP:
        minIndex = Math.min(MIN_PERCENTS.length - 1, minIndex + 1);
        return true;
      default:
        return false;
    }
  }

  boolean scroll(double mouseX, double mouseY, double amount) {
    if (mouseX < bodyX || mouseY < bodyY || mouseX >= bodyX + bodyW || mouseY >= bodyY + bodyH) {
      return false;
    }
    int index = view.ordinal();
    int max = Math.max(0, contentHeight[index] - bodyH + 8);
    scroll[index] = Math.max(0, Math.min(max, scroll[index] - (int) Math.round(amount * SCROLL_STEP)));
    return true;
  }

  private void renderOwners(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h) {
    Theme theme = context.theme();
    if (owners.isEmpty()) {
      contentHeight[View.OWNERS.ordinal()] = 0;
      draw.text(ownersSource == null ? Tokens.MISSING : emptyText, x, y + 2, theme.sub(), UiFont.BODY);
      return;
    }
    int barY = y;
    int barX = x;
    for (OwnerRow row : owners) {
      int segment = Math.round(w * row.share);
      if (segment > 1) {
        draw.fill(barX, barY, barX + segment - 1, barY + 4, Tokens.series(theme, row.rank));
      }
      barX += segment;
    }
    int top = y + 10;
    int offset = scroll[View.OWNERS.ordinal()];
    Style style = context.style();
    if (style == Style.SLAB) {
      int columns = w >= 300 ? 2 : 1;
      int cardW = (w - (columns - 1) * 6) / columns;
      int cardH = 34;
      for (int index = 0; index < owners.size(); index++) {
        OwnerRow row = owners.get(index);
        int cx = x + (index % columns) * (cardW + 6);
        int cy = top + (index / columns) * (cardH + 6) - offset;
        if (cy + cardH < y || cy > y + h) {
          continue;
        }
        context.skin().tile(draw, cx, cy, cardW, cardH, theme, 0);
        if (Paint.hover(context, cx, cy, cardW, cardH)) {
          draw.fill(cx, cy, cx + cardW, cy + cardH, theme.faint());
        }
        draw.ownerIcon(row.id, cx + 6, cy + 6, 10);
        draw.text(primary.fit(draw, row.name, cardW - 70, UiFont.BODY, true, style), cx + 20, cy + 6, theme.text(),
            UiFont.BODY, true);
        draw.text(secondary.fit(draw, row.top, cardW - 70, UiFont.CAPTION, false, style), cx + 6, cy + 21, theme.sub(),
            UiFont.CAPTION);
        Paint.rightText(draw, row.percent, cx + cardW - 6, cy + 8, theme.text(), UiFont.TITLE, false);
        Paint.bar(draw, theme, cx + cardW - 56, cy + cardH - 6, 50, 2, row.share, Tokens.series(theme, row.rank));
        hits.add(cx, Math.max(cy, y), cardW, Math.min(cardH, y + h - cy), OWNER_ROW, index);
      }
      int after = top + ((owners.size() + columns - 1) / columns) * (cardH + 6) - offset;
      contentHeight[View.OWNERS.ordinal()] = after + offset - y + renderThreads(draw, context, x, after + 4, w, y, h);
      return;
    }
    if (style == Style.STRIP) {
      int rowH = 12;
      int nameW = w * 34 / 100;
      int samplesX = x + nameW + w * 12 / 100;
      int shareX = samplesX + 8;
      int shareW = w * 20 / 100;
      int topX = shareX + shareW + 8;
      Paint.caption(draw, theme, ownerCaption, x, top);
      Paint.rightText(draw, samplesCaption, samplesX, top, theme.sub(), UiFont.CAPTION, true);
      Paint.caption(draw, theme, shareCaption, shareX, top);
      Paint.caption(draw, theme, topCaption, topX, top);
      context.skin().divider(draw, x, x + w, top + 9, theme);
      int rowsTop = top + 11;
      for (int index = 0; index < owners.size(); index++) {
        OwnerRow row = owners.get(index);
        int ry = rowsTop + index * rowH - offset;
        if (ry + rowH < y || ry > y + h) {
          continue;
        }
        if (Paint.hover(context, x, ry, w, rowH)) {
          draw.fill(x, ry, x + w, ry + rowH, theme.faint());
        }
        int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
        draw.ownerIcon(row.id, x + 1, ry + 2, 8);
        draw.text(primary.fit(draw, row.name, nameW - 14, UiFont.BODY, false, style), x + 12, ty, theme.text(),
            UiFont.BODY);
        Paint.rightText(draw, row.samples, samplesX, ty, theme.text(), UiFont.BODY, false);
        Paint.bar(draw, theme, shareX, ry + rowH / 2 - 2, shareW - 34, 4, row.share, Tokens.series(theme, row.rank));
        Paint.rightText(draw, row.percent, shareX + shareW, ty, theme.sub(), UiFont.CAPTION, false);
        draw.text(secondary.fit(draw, row.top, x + w - topX, UiFont.CAPTION, false, style), topX, ty + 1, theme.sub(),
            UiFont.CAPTION);
        draw.hairlineH(x, x + w, ry + rowH - 1, theme.faint());
        hits.add(x, Math.max(ry, y), w, rowH, OWNER_ROW, index);
      }
      int after = rowsTop + owners.size() * rowH - offset;
      contentHeight[View.OWNERS.ordinal()] = after + offset - y + renderThreads(draw, context, x, after + 8, w, y, h);
      return;
    }
    int rowH = 14;
    for (int index = 0; index < owners.size(); index++) {
      OwnerRow row = owners.get(index);
      int ry = top + index * rowH - offset;
      if (ry + rowH < y || ry > y + h) {
        continue;
      }
      boolean over = Paint.hover(context, x, ry, w, rowH);
      int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
      draw.fill(x, ry + 4, x + 5, ry + 9, Tokens.series(theme, row.rank));
      draw.ownerIcon(row.id, x + 9, ry + 2, 9);
      String name = primary.fit(draw, row.name, w / 2 - 24, UiFont.BODY, over, style);
      draw.text(name, x + 22, ty, theme.text(), UiFont.BODY, over);
      int nameEnd = x + 22 + draw.textWidth(name, UiFont.BODY, over) + 4;
      int pctW = 40;
      int samplesRight = x + w - pctW - 6;
      int samplesLeft = samplesRight - draw.textWidth(row.samples, UiFont.BODY, false);
      Paint.leader(draw, theme, nameEnd, samplesLeft - 4, ty + draw.lineHeight(UiFont.BODY) - 2);
      draw.text(row.samples, samplesLeft, ty, theme.sub(), UiFont.BODY);
      Paint.rightText(draw, row.percent, x + w, ty, theme.text(), UiFont.BODY, true);
      hits.add(x, Math.max(ry, y), w, rowH, OWNER_ROW, index);
    }
    int after = top + owners.size() * rowH - offset;
    contentHeight[View.OWNERS.ordinal()] = after + offset - y + renderThreads(draw, context, x, after + 8, w, y, h);
  }

  /** The thread table under the owners; returns the height it takes. */
  private int renderThreads(UiDraw draw, RenderContext context, int x, int top, int w, int clipY, int clipH) {
    if (threads.isEmpty()) {
      return 0;
    }
    Theme theme = context.theme();
    Style style = context.style();
    int rowH = style == Style.STRIP ? 12 : 13;
    int stateX = x + w * 50 / 100;
    int barX = x + w * 66 / 100;
    int barW = w * 20 / 100;
    Paint.caption(draw, theme, threadsCaption, x, top);
    Paint.caption(draw, theme, stateCaption, stateX, top);
    Paint.rightText(draw, shareCaption, x + w, top, theme.sub(), UiFont.CAPTION, true);
    context.skin().divider(draw, x, x + w, top + 9, theme);
    int rowsTop = top + 11;
    for (int index = 0; index < threads.size(); index++) {
      ThreadRow row = threads.get(index);
      int ry = rowsTop + index * rowH;
      if (ry + rowH < clipY || ry > clipY + clipH) {
        continue;
      }
      int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
      draw.text(tertiary.fit(draw, row.name, stateX - x - 8, UiFont.BODY, false, style), x, ty, theme.text(),
          UiFont.BODY);
      draw.text(row.state, stateX, ty + 1, theme.sub(), UiFont.CAPTION);
      Paint.bar(draw, theme, barX, ry + rowH / 2 - 1, barW, 3, row.share, theme.line());
      Paint.rightText(draw, row.percent, x + w, ty, theme.text(), UiFont.BODY, false);
      if (style == Style.STRIP) {
        draw.hairlineH(x, x + w, ry + rowH - 1, theme.faint());
      }
    }
    return 15 + threads.size() * rowH;
  }

  private int renderHot(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h) {
    Theme theme = context.theme();
    if (hot.isEmpty()) {
      contentHeight[View.HOT.ordinal()] = 0;
      draw.text(hotSource == null ? Tokens.MISSING : emptyText, x, y + 2, theme.sub(), UiFont.BODY);
      return -1;
    }
    Style style = context.style();
    int offset = scroll[View.HOT.ordinal()];
    int hovered = -1;
    if (style == Style.SLAB) {
      int cardH = 24;
      for (int index = 0; index < hot.size(); index++) {
        HotRow row = hot.get(index);
        int cy = y + index * (cardH + 4) - offset;
        if (cy + cardH < y || cy > y + h) {
          continue;
        }
        context.skin().tile(draw, x, cy, w, cardH, theme, 0);
        if (Paint.hover(context, x, cy, w, cardH)) {
          draw.fill(x, cy, x + w, cy + cardH, theme.faint());
          hovered = index;
        }
        draw.text(primary.fit(draw, row.method, w - 70, UiFont.BODY, true, style), x + 6, cy + 3, theme.text(),
            UiFont.BODY, true);
        draw.ownerIcon(row.owner, x + 6, cy + 14, 7);
        draw.text(secondary.fit(draw, row.ownerName, w - 90, UiFont.CAPTION, false, style), x + 16, cy + 14,
            theme.sub(), UiFont.CAPTION);
        Paint.rightText(draw, row.self, x + w - 6, cy + 3, theme.text(), UiFont.TITLE, false);
        Paint.rightText(draw, row.total, x + w - 6, cy + 15, theme.sub(), UiFont.CAPTION, false);
        hits.add(x, Math.max(cy, y), w, cardH, HOT_ROW, index);
      }
      contentHeight[View.HOT.ordinal()] = hot.size() * (cardH + 4);
      return hovered;
    }
    int rowH = style == Style.STRIP ? 12 : 13;
    int top = y;
    int selfRight = x + w - 44;
    int ownerX = x + w * 58 / 100;
    if (style == Style.STRIP) {
      Paint.caption(draw, theme, methodCaption, x, top);
      Paint.caption(draw, theme, ownerCaption, ownerX, top);
      Paint.rightText(draw, selfCaption, selfRight, top, theme.sub(), UiFont.CAPTION, true);
      Paint.rightText(draw, totalCaption, x + w, top, theme.sub(), UiFont.CAPTION, true);
      context.skin().divider(draw, x, x + w, top + 9, theme);
      top += 11;
    }
    for (int index = 0; index < hot.size(); index++) {
      HotRow row = hot.get(index);
      int ry = top + index * rowH - offset;
      if (ry + rowH < y || ry > y + h) {
        continue;
      }
      if (Paint.hover(context, x, ry, w, rowH)) {
        draw.fill(x, ry, x + w, ry + rowH, theme.faint());
        hovered = index;
      }
      int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
      if (style == Style.WIRE) {
        Paint.bar(draw, theme, x, ry + rowH - 2, w, 1, row.selfShare, theme.dim());
      }
      draw.text(primary.fit(draw, row.method, ownerX - x - 6, UiFont.BODY, false, style), x, ty, theme.text(),
          UiFont.BODY);
      draw.ownerIcon(row.owner, ownerX, ry + 3, 7);
      draw.text(secondary.fit(draw, row.ownerName, selfRight - ownerX - 50, UiFont.CAPTION, false, style), ownerX + 10,
          ty + 1, theme.sub(), UiFont.CAPTION);
      Paint.rightText(draw, row.self, selfRight, ty, theme.text(), UiFont.BODY, true);
      Paint.rightText(draw, row.total, x + w, ty, theme.sub(), UiFont.BODY, false);
      if (style == Style.STRIP) {
        draw.hairlineH(x, x + w, ry + rowH - 1, theme.faint());
      }
      hits.add(x, Math.max(ry, y), w, rowH, HOT_ROW, index);
    }
    contentHeight[View.HOT.ordinal()] = top - y + hot.size() * rowH;
    return hovered;
  }

  private int renderTree(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h) {
    Theme theme = context.theme();
    if (tree.size() == 0) {
      contentHeight[View.TREE.ordinal()] = 0;
      draw.text(treeSource == null ? Tokens.MISSING : emptyText, x, y + 2, theme.sub(), UiFont.BODY);
      return -1;
    }
    Style style = context.style();
    int offset = scroll[View.TREE.ordinal()];
    int hovered = -1;
    int top = y;
    int rowH;
    int gap = 0;
    int totalRight = x + w;
    int selfRight = x + w - 44;
    int ownerX = x + w * 62 / 100;
    if (style == Style.STRIP) {
      rowH = 12;
      Paint.caption(draw, theme, methodCaption, x, top);
      Paint.caption(draw, theme, ownerCaption, ownerX, top);
      Paint.rightText(draw, selfCaption, selfRight, top, theme.sub(), UiFont.CAPTION, true);
      Paint.rightText(draw, totalCaption, totalRight, top, theme.sub(), UiFont.CAPTION, true);
      context.skin().divider(draw, x, x + w, top + 9, theme);
      top += 11;
    } else if (style == Style.SLAB) {
      rowH = 16;
      gap = 2;
    } else {
      rowH = 13;
    }
    for (int index = 0; index < tree.size(); index++) {
      CallTreeRows.Row row = tree.row(index);
      int ry = top + index * (rowH + gap) - offset;
      if (ry + rowH < y || ry > y + h) {
        continue;
      }
      boolean over = Paint.hover(context, x, ry, w, rowH);
      if (over) {
        hovered = index;
      }
      int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
      int indent = Math.min(row.depth, 24) * (style == Style.WIRE ? INDENT : 6);
      int textX;
      if (style == Style.SLAB) {
        int cx = x + indent;
        context.skin().tile(draw, cx, ry, w - indent, rowH, theme, 0);
        if (over) {
          draw.fill(cx, ry, x + w, ry + rowH, theme.faint());
        }
        Paint.bar(draw, theme, cx, ry + rowH - 2, w - indent, 2, row.share, theme.dim());
        textX = cx + 4;
      } else {
        if (over) {
          draw.fill(x, ry, x + w, ry + rowH, theme.faint());
        }
        if (style == Style.WIRE) {
          connectors(draw, theme, row, x, ry, rowH);
        }
        textX = x + indent;
      }
      if (row.expandable) {
        draw.glyph(row.expanded ? Glyph.COLLAPSE : Glyph.EXPAND, textX, ty + 1, 7, theme.sub());
      }
      textX += 10;
      int methodRight = (style == Style.SLAB ? selfRight - 40 : ownerX) - 6;
      draw.text(primary.fit(draw, row.method, methodRight - textX, UiFont.BODY, false, style), textX, ty,
          row.node.owner() != null && row.node.owner().equals(owner) ? theme.line() : theme.text(), UiFont.BODY,
          row.node.owner() != null && row.node.owner().equals(owner));
      if (style == Style.SLAB) {
        Paint.rightText(draw, secondary.fit(draw, row.ownerName, 80, UiFont.CAPTION, false, style), selfRight - 6, ty + 1,
            theme.sub(), UiFont.CAPTION, false);
        Paint.rightText(draw, row.total, x + w - 4, ty, theme.text(), UiFont.BODY, true);
      } else {
        draw.text(secondary.fit(draw, row.ownerName, selfRight - ownerX - 44, UiFont.CAPTION, false, style), ownerX,
            ty + 1, theme.sub(), UiFont.CAPTION);
        Paint.rightText(draw, row.self, selfRight, ty, theme.sub(), UiFont.BODY, false);
        Paint.rightText(draw, row.total, totalRight, ty, theme.text(), UiFont.BODY, true);
      }
      if (style == Style.STRIP) {
        draw.hairlineH(x, x + w, ry + rowH - 1, theme.faint());
      }
      if (row.expandable) {
        hits.add(x, Math.max(ry, y), w, rowH, TREE_ROW, index);
      }
    }
    contentHeight[View.TREE.ordinal()] = top - y + tree.size() * (rowH + gap);
    return hovered;
  }

  /** WIRE's indented connectors: an elbow into each row and the continuing lines of open ancestors. */
  private static void connectors(UiDraw draw, Theme theme, CallTreeRows.Row row, int x, int y, int h) {
    if (row.depth == 0) {
      return;
    }
    int levels = Math.min(row.depth, 24);
    for (int depth = 1; depth < levels; depth++) {
      if (row.continuesAt(depth)) {
        int column = x + (depth - 1) * INDENT + INDENT / 2;
        draw.hairlineV(column, y, y + h, theme.dim());
      }
    }
    int column = x + (levels - 1) * INDENT + INDENT / 2;
    int mid = y + h / 2;
    draw.hairlineV(column, y, row.last ? mid + 1 : y + h, theme.dim());
    draw.hairlineH(column, x + levels * INDENT, mid, theme.dim());
  }

  private int renderFlame(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h) {
    Theme theme = context.theme();
    flame.tree(treeSource, Math.max(1, h / FLAME_ROW));
    if (flame.size() == 0) {
      draw.text(Tokens.MISSING, x, y + 2, theme.sub(), UiFont.BODY);
      return -1;
    }
    int hovered = -1;
    Style style = context.style();
    for (int index = 0; index < flame.size(); index++) {
      FlameLayout.Bar bar = flame.bar(index);
      int bx = x + Math.round(bar.start * w);
      int bw = Math.max(1, Math.round(bar.width * w) - 1);
      int by = y + bar.row * FLAME_ROW;
      int fill = Tokens.series(theme, bar.rank);
      boolean over = Paint.hover(context, bx, by, bw, FLAME_ROW - 1);
      draw.fill(bx, by, bx + bw, by + FLAME_ROW - 1, over ? theme.line() : fill);
      if (bw > 24) {
        int alpha = (fill >>> 24) & 0xFF;
        int ink = over || alpha >= 128 ? DARK_TEXT : theme.text();
        draw.text(tertiary.fit(draw, bar.label, bw - 4, UiFont.CAPTION, false, style), bx + 2,
            Paint.textY(draw, by, FLAME_ROW - 1, UiFont.CAPTION), ink, UiFont.CAPTION);
      }
      if (over) {
        hovered = index;
      }
      hits.add(bx, by, bw, FLAME_ROW - 1, FLAME_BAR, index);
    }
    return hovered;
  }

  private int rank(String ownerId) {
    Integer rank = ranks.get(ownerId);
    return rank == null ? -1 : rank;
  }

  private void renderDetail(UiDraw draw, RenderContext context, int x, int y, int w, int hovered) {
    Theme theme = context.theme();
    context.skin().divider(draw, x, x + w, y - 2, theme);
    if (hovered < 0) {
      return;
    }
    String method;
    String ownerName;
    String value;
    if (view == View.HOT) {
      HotRow row = hot.get(hovered);
      method = row.fullMethod;
      ownerName = row.ownerName;
      value = row.total;
    } else if (view == View.TREE) {
      CallTreeRows.Row row = tree.row(hovered);
      method = row.node.method();
      ownerName = row.ownerName;
      value = row.total;
    } else {
      FlameLayout.Bar bar = flame.bar(hovered);
      method = bar.node.method();
      ownerName = bar.node.ownerName() == null ? "" : bar.node.ownerName();
      value = bar.percent;
    }
    int valueW = draw.textWidth(value, UiFont.CAPTION, true);
    int ownerW = Math.min(90, draw.textWidth(ownerName, UiFont.CAPTION, false));
    draw.text(tertiary.fit(draw, method, w - valueW - ownerW - 16, UiFont.CAPTION, false, context.style()), x, y,
        theme.text(), UiFont.CAPTION);
    draw.text(secondary.fit(draw, ownerName, ownerW, UiFont.CAPTION, false, context.style()),
        x + w - valueW - ownerW - 6, y, theme.sub(), UiFont.CAPTION);
    Paint.rightText(draw, value, x + w, y, theme.text(), UiFont.CAPTION, true);
  }

  private void rebuildOwners() {
    owners.clear();
    ranks.clear();
    long samples = ownersSource.samples();
    if (ownersSource.owners() == null) {
      return;
    }
    for (ProfileDtos.OwnerRank rank : ownersSource.owners()) {
      int index = owners.size();
      ranks.put(rank.id(), index);
      ownerNames.put(rank.id(), rank.name());
      owners.add(new OwnerRow(rank, index, samples));
    }
    if (owner != null) {
      ownerLabel = ownerNames.getOrDefault(owner, owner);
    }
    flame.refresh();
  }

  private void rebuildHot() {
    hot.clear();
    if (hotSource.methods() == null) {
      return;
    }
    long samples = hotSource.samples();
    for (ProfileDtos.HotMethod method : hotSource.methods()) {
      if (owner == null || owner.equals(method.owner())) {
        hot.add(new HotRow(method, samples));
      }
    }
  }

  private static boolean same(String a, String b) {
    return a == null ? b == null : a.equals(b);
  }

  enum View {
    OWNERS("owners", Glyph.OWNER),
    HOT("hot", Glyph.FILTER),
    TREE("tree", Glyph.EXPAND),
    FLAME("flame", Glyph.PROFILER);

    final String id;
    final Glyph glyph;

    View(String id, Glyph glyph) {
      this.id = id;
      this.glyph = glyph;
    }
  }

  static final class OwnerRow {
    final String id;
    final String name;
    final String samples;
    final String percent;
    final String top;
    final float share;
    final int rank;

    OwnerRow(ProfileDtos.OwnerRank rank, int index, long total) {
      this.id = rank.id();
      this.name = rank.name() == null ? rank.id() : rank.name();
      this.samples = Format.count(rank.samples());
      this.percent = Format.percent(rank.percent());
      this.top = rank.top() == null || rank.top().isEmpty() ? Tokens.MISSING : Format.method(rank.top().get(0).method());
      this.share = total <= 0L ? 0.0F : (float) rank.samples() / total;
      this.rank = index;
    }
  }

  static final class ThreadRow {
    final String name;
    final String state;
    final String percent;
    final float share;

    ThreadRow(ProfileDtos.ThreadSamples thread) {
      this.name = thread.name();
      this.state = thread.state() == null ? Tokens.MISSING : thread.state();
      this.percent = Format.percent(thread.percent());
      this.share = (float) (thread.percent() / 100.0D);
    }
  }

  static final class HotRow {
    final String fullMethod;
    final String method;
    final String owner;
    final String ownerName;
    final String self;
    final String total;
    final float selfShare;

    HotRow(ProfileDtos.HotMethod method, long samples) {
      this.fullMethod = method.method();
      this.method = Format.method(method.method());
      this.owner = method.owner();
      this.ownerName = method.ownerName() == null ? method.owner() : method.ownerName();
      this.self = Format.percent(method.selfPercent());
      this.total = Format.percent(method.totalPercent());
      this.selfShare = samples <= 0L ? 0.0F : (float) method.self() / samples;
    }
  }
}
