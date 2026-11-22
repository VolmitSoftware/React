package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * The route as links. When the crumbs do not fit, whole crumbs drop from the start; the current, last crumb is cut
 * last and draws strong. A click hands the crumb's index to the listener.
 */
public final class Breadcrumbs extends Component {
  private static final String SEPARATOR = ">";
  private final IntConsumer onPick;
  private final List<String> labels = new ArrayList<>();
  private final TextFit fit = new TextFit();
  private int[] crumbX = new int[0];
  private int[] crumbW = new int[0];
  private int first;
  private int laidW = -1;

  public Breadcrumbs(IntConsumer onPick) {
    this.onPick = onPick;
  }

  public void crumbs(List<String> next) {
    if (next.equals(labels)) {
      return;
    }
    labels.clear();
    labels.addAll(next);
    laidW = -1;
  }

  public List<String> crumbs() {
    return labels;
  }

  /** The index of the first crumb still shown after dropping. */
  public int first() {
    return first;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    laidW = -1;
  }

  private void layout(UiDraw draw) {
    laidW = w;
    int count = labels.size();
    crumbX = new int[count];
    crumbW = new int[count];
    int gap = draw.textWidth(SEPARATOR, UiFont.BODY) + 2 * Tokens.GRID;
    int total = 0;
    for (int index = 0; index < count; index++) {
      crumbW[index] = draw.textWidth(labels.get(index), UiFont.BODY, index == count - 1);
      total += crumbW[index] + (index > 0 ? gap : 0);
    }
    first = 0;
    while (first < count - 1 && total > w) {
      total -= crumbW[first] + gap;
      first++;
    }
    int cursor = x;
    for (int index = first; index < count; index++) {
      if (index > first) {
        cursor += gap;
      }
      crumbX[index] = cursor;
      crumbW[index] = Math.min(crumbW[index], Math.max(0, x + w - cursor));
      cursor += crumbW[index];
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (laidW != w) {
      layout(draw);
    }
    Theme theme = context.theme();
    int count = labels.size();
    int textY = Chrome.middle(draw, y, h, UiFont.BODY);
    for (int index = first; index < count && index < crumbX.length; index++) {
      boolean current = index == count - 1;
      if (index > first) {
        draw.text(SEPARATOR, crumbX[index] - Tokens.GRID - draw.textWidth(SEPARATOR, UiFont.BODY), textY, theme.dim(),
            UiFont.BODY);
      }
      boolean over = !current && context.mouseX() >= crumbX[index] && context.mouseX() < crumbX[index] + crumbW[index]
          && hovered(context);
      String shown = fit.fit(draw, index, labels.get(index), crumbW[index], UiFont.BODY, current);
      draw.text(shown, crumbX[index], textY, current || over ? theme.text() : theme.sub(), UiFont.BODY, current);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!pressedInside(event)) {
      return false;
    }
    for (int index = first; index < labels.size() && index < crumbX.length; index++) {
      int slack = Math.max(0, (Tokens.TARGET - crumbW[index]) / 2);
      if (event.x() >= crumbX[index] - slack && event.x() < crumbX[index] + crumbW[index] + slack) {
        onPick.accept(index);
        return true;
      }
    }
    return false;
  }
}
