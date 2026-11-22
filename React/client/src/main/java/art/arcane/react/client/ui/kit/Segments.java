package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** One segmented control for every pick of up to four: equal cells, the selected one marked. Left and Right move. */
public final class Segments extends Component {
  private final List<String> labels = new ArrayList<>();
  private final IntConsumer onSelect;
  private final TextFit fit = new TextFit();
  private final Fade[] hover = new Fade[8];
  private final Fade[] chosen = new Fade[8];
  private int selected;

  public Segments(List<String> labels, IntConsumer onSelect) {
    this.onSelect = onSelect;
    for (int index = 0; index < hover.length; index++) {
      hover[index] = new Fade(Tokens.HOVER_MS);
      chosen[index] = new Fade(Tokens.SELECT_MS);
    }
    chosen[0].set(true);
    labels(labels);
  }

  public void labels(List<String> next) {
    labels.clear();
    labels.addAll(next.subList(0, Math.min(next.size(), hover.length)));
    selected = Math.min(selected, Math.max(0, labels.size() - 1));
  }

  public List<String> labels() {
    return labels;
  }

  public int selected() {
    return selected;
  }

  /** Selects {@code index} without telling the listener. */
  public void selected(int index) {
    selected = Math.max(0, Math.min(index, labels.size() - 1));
  }

  public void select(int index) {
    if (index < 0 || index >= labels.size()) {
      return;
    }
    selected = index;
    onSelect.accept(index);
  }

  @Override
  public boolean focusable() {
    return !labels.isEmpty();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int count = labels.size();
    if (count == 0) {
      return;
    }
    int cellW = w / count;
    for (int index = 0; index < count; index++) {
      int cellX = x + index * cellW;
      int width = index == count - 1 ? x + w - cellX : cellW;
      boolean over = context.mouseX() >= cellX && context.mouseX() < cellX + width && hovered(context);
      float lift = hover[index].update(context.nowMs(), over);
      float on = chosen[index].update(context.nowMs(), index == selected);
      context.skin().segment(draw, cellX, y, width, h, theme, lift, on, index, count);
      String shown = fit.fit(draw, index, labels.get(index), Math.max(0, width - 2 * Tokens.GRID), UiFont.BODY,
          index == selected);
      int textW = draw.textWidth(shown, UiFont.BODY, index == selected);
      draw.text(shown, cellX + (width - textW) / 2, Chrome.middle(draw, y, h, UiFont.BODY),
          index == selected ? theme.text() : theme.sub(), UiFont.BODY, index == selected);
    }
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!pressedInside(event) || labels.isEmpty()) {
      return false;
    }
    int index = (int) ((event.x() - x) / Math.max(1, w / labels.size()));
    select(Math.min(index, labels.size() - 1));
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event)) {
      return false;
    }
    if (event.key() == UiKeys.LEFT && selected > 0) {
      select(selected - 1);
      return true;
    }
    if (event.key() == UiKeys.RIGHT && selected < labels.size() - 1) {
      select(selected + 1);
      return true;
    }
    return false;
  }
}
