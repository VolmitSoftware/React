package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Digits;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.function.Consumer;

/**
 * The STAGE list of one profile in its current view: column heads, then one {@link Tokens#ROW} row per method, frame,
 * owner or thread, values in fixed cells at the right. A click commits a row; a click on a tree row's chevron, or on a
 * row already selected, opens or closes it; a click on an owner narrows the profile to it.
 */
final class CallList extends Component {
  static final int INDENT = 6;
  static final int MAX_INDENT_DEPTH = 8;
  private static final int CHEVRON = 8;
  private static final int SWATCH = 4;
  private static final int ICON = 9;
  private final ProfileView model;
  private final TraceWords words;
  private final Consumer<String> onOwner;
  private final ScrollArea body = new ScrollArea();
  private final TextFit fit = new TextFit();
  private final int percentW = Reserve.text("100.0%");
  private final int samplesW = Reserve.digits(9);
  private final int stateW = Reserve.text("TIMED_WAITING", UiFont.CAPTION);
  private ProfileView.View shownView;
  private int hover = -1;

  CallList(ProfileView model, TraceWords words, Consumer<String> onOwner) {
    this.model = model;
    this.words = words;
    this.onOwner = onOwner;
  }

  /** The row under the pointer at the last render, or -1. */
  int hover() {
    return hover;
  }

  ScrollArea body() {
    return body;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    body.bounds(x, y + Tokens.ROW_FACT, w, Math.max(0, h - Tokens.ROW_FACT));
  }

  @Override
  public boolean focusable() {
    return model.size(model.view()) > 0;
  }

  /** The top of the rows, below the column heads. */
  int rowsY() {
    return y + Tokens.ROW_FACT;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    ProfileView.View view = model.view();
    if (view != shownView) {
      shownView = view;
      body.scrollTo(0);
    }
    int count = model.size(view);
    body.contentHeight(count * Tokens.ROW);
    int width = body.contentWidth();
    heads(draw, theme, view, width);
    hover = -1;
    if (body.contains(context.mouseX(), context.mouseY())) {
      int index = (int) ((context.mouseY() - body.y() + body.offset()) / Tokens.ROW);
      hover = index < count ? index : -1;
    }
    int selected = model.selected(view);
    body.begin(draw);
    for (int index = 0; index < count; index++) {
      int top = index * Tokens.ROW;
      if (!body.visible(top, top + Tokens.ROW)) {
        continue;
      }
      context.skin().row(draw, 0, top, width, Tokens.ROW, theme, index == hover ? 1.0F : 0.0F,
          index == selected ? 1.0F : 0.0F, RowState.NORMAL);
      switch (view) {
        case HOT:
          hotRow(draw, context, theme, index, top, width, index == selected);
          break;
        case OWNERS:
          ownerRow(draw, context, theme, index, top, width, index == selected);
          break;
        case THREADS:
          threadRow(draw, context, theme, index, top, width, index == selected);
          break;
        default:
          treeRow(draw, context, theme, index, top, width, index == selected);
          break;
      }
    }
    body.end(draw);
    body.render(draw, context);
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  private void heads(UiDraw draw, Theme theme, ProfileView.View view, int width) {
    int top = Chrome.middle(draw, y, Tokens.ROW_FACT, UiFont.CAPTION);
    int right = x + width - Tokens.GRID;
    String first;
    String second;
    String third;
    switch (view) {
      case OWNERS:
        first = words.ownerHead;
        second = words.samplesHead;
        third = words.shareHead;
        break;
      case THREADS:
        first = words.threadHead;
        second = words.stateHead;
        third = words.shareHead;
        break;
      default:
        first = words.methodHead;
        second = words.selfHead;
        third = words.totalHead;
        break;
    }
    draw.text(first, x + Tokens.GRID, top, theme.sub(), UiFont.CAPTION);
    draw.text(third, right - draw.textWidth(third, UiFont.CAPTION), top, theme.sub(), UiFont.CAPTION);
    int secondRight = right - percentW - Tokens.PAD;
    if (view == ProfileView.View.THREADS) {
      draw.text(second, secondRight - stateW, top, theme.sub(), UiFont.CAPTION);
    } else {
      draw.text(second, secondRight - draw.textWidth(second, UiFont.CAPTION), top, theme.sub(), UiFont.CAPTION);
    }
  }

  private void treeRow(UiDraw draw, RenderContext context, Theme theme, int index, int top, int width,
      boolean chosen) {
    CallTreeRows.Row row = model.tree().row(index);
    int right = width - Tokens.GRID;
    int middle = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
    boolean strong = context.skin().strongValues();
    Digits.draw(draw, row.total, right, middle, theme.text(), UiFont.BODY, strong);
    int selfRight = right - percentW - Tokens.PAD;
    Digits.draw(draw, row.self, selfRight, middle, theme.sub(), UiFont.BODY, false);
    int textX = chevronX(row.depth);
    if (row.expandable) {
      draw.glyph(row.expanded ? Glyph.COLLAPSE : Glyph.EXPAND, textX, top + (Tokens.ROW - CHEVRON) / 2, CHEVRON,
          theme.sub());
    }
    textX += CHEVRON + Tokens.GRID;
    String owner = model.owner();
    boolean owned = owner != null && owner.equals(row.node.owner());
    String method = fit.fit(draw, index, row.method, Math.max(0, selfRight - percentW - Tokens.PAD - textX),
        UiFont.BODY, chosen || owned);
    draw.text(method, textX, middle, chosen || owned ? theme.text() : theme.sub(), UiFont.BODY, chosen || owned);
  }

  private static int chevronX(int depth) {
    return Tokens.GRID + Math.min(depth, MAX_INDENT_DEPTH) * INDENT;
  }

  private void hotRow(UiDraw draw, RenderContext context, Theme theme, int index, int top, int width,
      boolean chosen) {
    ProfileView.HotRow row = model.hot().get(index);
    int right = width - Tokens.GRID;
    int middle = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
    Digits.draw(draw, row.total, right, middle, theme.sub(), UiFont.BODY, false);
    int selfRight = right - percentW - Tokens.PAD;
    Digits.draw(draw, row.self, selfRight, middle, theme.text(), UiFont.BODY, context.skin().strongValues());
    String method = fit.fit(draw, index, row.method, Math.max(0, selfRight - percentW - 2 * Tokens.PAD),
        UiFont.BODY, chosen);
    draw.text(method, Tokens.GRID, middle, theme.text(), UiFont.BODY, chosen);
  }

  private void ownerRow(UiDraw draw, RenderContext context, Theme theme, int index, int top, int width,
      boolean chosen) {
    ProfileView.OwnerRow row = model.owners().get(index);
    int right = width - Tokens.GRID;
    int middle = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
    Digits.draw(draw, row.percent, right, middle, theme.text(), UiFont.BODY, context.skin().strongValues());
    int samplesRight = right - percentW - Tokens.PAD;
    Digits.draw(draw, row.samples, samplesRight, middle, theme.sub(), UiFont.BODY, false);
    int swatchY = top + (Tokens.ROW - SWATCH) / 2;
    int colour = row.rank < Tokens.SERIES_COUNT ? Tokens.series(theme, row.rank) : Tokens.seriesOther(theme);
    draw.fill(Tokens.GRID, swatchY, Tokens.GRID + SWATCH, swatchY + SWATCH, colour);
    int iconX = Tokens.GRID + SWATCH + Tokens.GRID;
    draw.ownerIcon(row.id, iconX, top + (Tokens.ROW - ICON) / 2, ICON);
    int textX = iconX + ICON + Tokens.GRID;
    String name = fit.fit(draw, index, row.name, Math.max(0, samplesRight - samplesW - Tokens.PAD - textX),
        UiFont.BODY, chosen);
    draw.text(name, textX, middle, theme.text(), UiFont.BODY, chosen);
  }

  private void threadRow(UiDraw draw, RenderContext context, Theme theme, int index, int top, int width,
      boolean chosen) {
    ProfileView.ThreadRow row = model.threads().get(index);
    int right = width - Tokens.GRID;
    int middle = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
    Digits.draw(draw, row.percent, right, middle, theme.text(), UiFont.BODY, context.skin().strongValues());
    int stateX = right - percentW - Tokens.PAD - stateW;
    draw.text(row.state, stateX, Chrome.middle(draw, top, Tokens.ROW, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    String name = fit.fit(draw, index, row.name, Math.max(0, stateX - 2 * Tokens.GRID), UiFont.BODY, chosen);
    draw.text(name, Tokens.GRID, middle, theme.text(), UiFont.BODY, chosen);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (body.mouse(event)) {
      return true;
    }
    if (!pressedInside(event)) {
      return false;
    }
    if (!body.contains(event.x(), event.y())) {
      return true;
    }
    ProfileView.View view = model.view();
    int index = (int) ((event.y() - body.y() + body.offset()) / Tokens.ROW);
    if (index < 0 || index >= model.size(view)) {
      return true;
    }
    if (view == ProfileView.View.OWNERS) {
      model.selectOwner(index);
      onOwner.accept(model.owners().get(index).id);
      return true;
    }
    if (view == ProfileView.View.TREE) {
      CallTreeRows.Row row = model.tree().row(index);
      int chevron = body.x() + chevronX(row.depth);
      boolean onChevron = event.x() >= chevron - Tokens.GRID && event.x() < chevron + CHEVRON + Tokens.GRID;
      if (row.expandable && (onChevron || model.selected(view) == index)) {
        model.selectTree(index);
        model.toggle(index);
        return true;
      }
    }
    model.select(view, index);
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return body.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event)) {
      return false;
    }
    ProfileView.View view = model.view();
    int count = model.size(view);
    int selected = model.selected(view);
    switch (event.key()) {
      case UiKeys.UP:
        if (count == 0 || selected == 0) {
          return false;
        }
        move(view, selected < 0 ? count - 1 : selected - 1);
        return true;
      case UiKeys.DOWN:
        if (count == 0 || selected == count - 1) {
          return false;
        }
        move(view, selected < 0 ? 0 : selected + 1);
        return true;
      case UiKeys.RIGHT:
        return view == ProfileView.View.TREE && selected >= 0 && model.expand(selected, true);
      case UiKeys.LEFT:
        if (view != ProfileView.View.TREE || selected < 0) {
          return false;
        }
        if (model.expand(selected, false)) {
          return true;
        }
        int parent = model.tree().parent(selected);
        if (parent < 0) {
          return false;
        }
        move(view, parent);
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        if (selected < 0) {
          return false;
        }
        if (view == ProfileView.View.OWNERS) {
          onOwner.accept(model.owners().get(selected).id);
          return true;
        }
        if (view == ProfileView.View.TREE && model.tree().row(selected).expandable) {
          model.toggle(selected);
          return true;
        }
        return false;
      default:
        return body.key(event);
    }
  }

  private void move(ProfileView.View view, int index) {
    model.select(view, index);
    body.reveal(index * Tokens.ROW, (index + 1) * Tokens.ROW);
  }
}
