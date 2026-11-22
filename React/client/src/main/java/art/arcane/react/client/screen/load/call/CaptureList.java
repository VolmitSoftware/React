package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.SnapshotStore;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.ui.Chrome;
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
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.Skeleton;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The CAPTURES list: {@code Live} on top, then the saved profile captures. A click or Up and Down commits a row; the
 * listener receives the capture id, null for Live.
 */
final class CaptureList extends Component {
  private final Profiler profiler;
  private final TraceWords words;
  private final Consumer<String> onPick;
  private final ScrollArea body = new ScrollArea();
  private final TextFit fit = new TextFit();
  private final List<Row> rows = new ArrayList<>();
  private final int sizeW = Reserve.text("999.9 KB", UiFont.CAPTION);
  private List<SnapshotStore.Meta> shown;
  private String selected;
  private int hover = -1;

  CaptureList(Profiler profiler, TraceWords words, Consumer<String> onPick) {
    this.profiler = profiler;
    this.words = words;
    this.onPick = onPick;
  }

  /** The committed capture id, null for Live. */
  String selected() {
    return selected;
  }

  void selected(String captureId) {
    selected = captureId;
  }

  /** Saved captures listed, Live not counted. */
  int captures() {
    return rows.size();
  }

  /** The listed capture with id {@code captureId}, or null. */
  SnapshotStore.Meta meta(String captureId) {
    for (Row row : rows) {
      if (row.meta.id().equals(captureId)) {
        return row.meta;
      }
    }
    return null;
  }

  /** The visible row {@code index} counts from Live at 0; its top, relative to the list. */
  int rowTop(int index) {
    return index * Tokens.ROW;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    body.bounds(x, y, w, h);
  }

  @Override
  public boolean focusable() {
    return true;
  }

  /** Refreshes the rows when the listing changed; call each frame before render. */
  void sync() {
    List<SnapshotStore.Meta> captures = profiler.captures();
    if (captures == shown) {
      return;
    }
    shown = captures;
    rows.clear();
    if (captures != null) {
      for (SnapshotStore.Meta meta : captures) {
        rows.add(new Row(meta));
      }
    }
    body.contentHeight((rows.size() + 1) * Tokens.ROW);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    hover = hovered(context) ? (int) ((context.mouseY() - y + body.offset()) / Tokens.ROW) : -1;
    if (hover > rows.size()) {
      hover = -1;
    }
    int width = body.contentWidth();
    body.begin(draw);
    row(draw, context, theme, 0, width, words.live, profiler.durationText(), selected == null);
    for (int index = 0; index < rows.size(); index++) {
      int top = rowTop(index + 1);
      if (!body.visible(top, top + Tokens.ROW)) {
        continue;
      }
      Row row = rows.get(index);
      row(draw, context, theme, index + 1, width, row.label, row.size, row.meta.id().equals(selected));
    }
    if (shown == null) {
      if (profiler.listing().state() == ApiHandle.State.ERROR) {
        draw.text(words.status(profiler.listing().status()), Tokens.GRID,
            Chrome.middle(draw, Tokens.ROW, Tokens.ROW, UiFont.CAPTION), Tokens.BAD, UiFont.CAPTION);
      } else {
        Skeleton.rows(draw, 0, Tokens.ROW, width, 3 * Tokens.ROW, Tokens.ROW, theme);
      }
    } else if (rows.isEmpty()) {
      draw.text(words.noCapture, Tokens.GRID, Chrome.middle(draw, Tokens.ROW, Tokens.ROW, UiFont.BODY), theme.sub(),
          UiFont.BODY);
    }
    body.end(draw);
    body.render(draw, context);
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  private void row(UiDraw draw, RenderContext context, Theme theme, int index, int width, String label, String value,
      boolean chosen) {
    int top = rowTop(index);
    context.skin().row(draw, 0, top, width, Tokens.ROW, theme, index == hover ? 1.0F : 0.0F, chosen ? 1.0F : 0.0F,
        RowState.NORMAL);
    int valueRight = width - Tokens.GRID;
    int valueW = draw.textWidth(value, UiFont.CAPTION);
    draw.text(value, valueRight - valueW, Chrome.middle(draw, top, Tokens.ROW, UiFont.CAPTION), theme.sub(),
        UiFont.CAPTION);
    String name = fit.fit(draw, index, label, Math.max(0, valueRight - sizeW - 3 * Tokens.GRID), UiFont.BODY, chosen);
    draw.text(name, Tokens.GRID, Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY), chosen ? theme.text()
        : theme.sub(), UiFont.BODY, chosen);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (body.mouse(event)) {
      return true;
    }
    if (!pressedInside(event)) {
      return false;
    }
    int index = (int) ((event.y() - y + body.offset()) / Tokens.ROW);
    if (index >= 0 && index <= rows.size()) {
      pick(index);
    }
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
    int current = index();
    if (event.key() == UiKeys.UP && current > 0) {
      pick(current - 1);
      return true;
    }
    if (event.key() == UiKeys.DOWN && current < rows.size()) {
      pick(current + 1);
      return true;
    }
    return body.key(event);
  }

  /** The committed row counted from Live at 0. */
  int index() {
    if (selected == null) {
      return 0;
    }
    for (int index = 0; index < rows.size(); index++) {
      if (rows.get(index).meta.id().equals(selected)) {
        return index + 1;
      }
    }
    return 0;
  }

  private void pick(int index) {
    String id = index == 0 ? null : rows.get(index - 1).meta.id();
    body.reveal(rowTop(index), rowTop(index) + Tokens.ROW);
    onPick.accept(id);
  }

  private static final class Row {
    final SnapshotStore.Meta meta;
    final String label;
    final String size;

    Row(SnapshotStore.Meta meta) {
      this.meta = meta;
      this.label = Profiler.label(meta);
      this.size = Format.size(meta.bytes());
    }
  }
}
