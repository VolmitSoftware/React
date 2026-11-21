package art.arcane.react.client.screen.operate;

import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.HashMap;
import java.util.Map;

/** Ellipsizes text to a width, remembering results until the width, font or style changes. */
public final class Fitter {
  private static final String ELLIPSIS = "...";
  private static final int MAX_ENTRIES = 512;

  private final Map<String, String> fitted = new HashMap<>();
  private int width = -1;
  private UiFont font;
  private boolean strong;
  private Object style;

  public String fit(UiDraw draw, String text, int maxWidth, UiFont textFont, boolean textStrong, Object textStyle) {
    if (maxWidth != width || textFont != font || textStrong != strong || textStyle != style
        || fitted.size() > MAX_ENTRIES) {
      fitted.clear();
      width = maxWidth;
      font = textFont;
      strong = textStrong;
      style = textStyle;
    }
    String result = fitted.get(text);
    if (result == null) {
      result = ellipsize(draw, text, maxWidth, textFont, textStrong);
      fitted.put(text, result);
    }
    return result;
  }

  public static String ellipsize(UiDraw draw, String text, int maxWidth, UiFont font, boolean strong) {
    if (maxWidth <= 0) {
      return "";
    }
    if (draw.textWidth(text, font, strong) <= maxWidth) {
      return text;
    }
    int room = maxWidth - draw.textWidth(ELLIPSIS, font, strong);
    int low = 0;
    int high = text.length();
    while (low < high) {
      int mid = (low + high + 1) >>> 1;
      if (draw.textWidth(text.substring(0, mid), font, strong) <= room) {
        low = mid;
      } else {
        high = mid - 1;
      }
    }
    return low == 0 ? "" : text.substring(0, low) + ELLIPSIS;
  }
}
