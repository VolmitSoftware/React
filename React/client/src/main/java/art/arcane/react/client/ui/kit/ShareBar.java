package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;

/** Ranked shares as one segmented bar; segments past {@link Tokens#SERIES_COUNT} fold into "other". */
public final class ShareBar extends Component {
  public static final int GAP = 1;
  private float[] values = new float[0];
  private int count;

  /** {@code values} sorted largest first; the array is read, not copied. */
  public void data(float[] shareValues, int n) {
    values = shareValues;
    count = Math.max(0, Math.min(n, shareValues.length));
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    float total = 0.0F;
    for (int index = 0; index < count; index++) {
      total += Math.max(0.0F, values[index]);
    }
    if (total <= 0.0F) {
      draw.fill(x, y, x + w, y + h, theme.faint());
      return;
    }
    int segments = Math.min(count, Tokens.SERIES_COUNT + 1);
    int room = w - GAP * (segments - 1);
    float cursor = 0.0F;
    int left = x;
    for (int index = 0; index < segments; index++) {
      float share;
      if (index == Tokens.SERIES_COUNT) {
        share = 0.0F;
        for (int rest = index; rest < count; rest++) {
          share += Math.max(0.0F, values[rest]);
        }
      } else {
        share = Math.max(0.0F, values[index]);
      }
      cursor += share / total;
      int right = index == segments - 1 ? x + w : x + Math.round(room * cursor) + GAP * index;
      int colour = index == Tokens.SERIES_COUNT ? Tokens.seriesOther(theme) : Tokens.series(theme, index);
      if (right > left) {
        draw.fill(left, y, right, y + h, colour);
      }
      left = right + GAP;
    }
  }
}
