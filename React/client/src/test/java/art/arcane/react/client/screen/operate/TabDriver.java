package art.arcane.react.client.screen.operate;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** Renders a tab offscreen and clicks the rectangles it registered, as a player would. */
final class TabDriver {
  static final int W = 504;
  static final int H = 272;

  private final ConsoleTab tab;
  private final Supplier<Hits> hits;
  private final SoftwareDraw draw = new SoftwareDraw(W + 16, H + 16, 1.0);
  private final RenderContext context = new RenderContext();
  private long now = 1_000L;

  /**
   * The bundled English strings; other suites install the platform's translator, which answers keys. Call it before a
   * tab is built, since tabs resolve their labels once.
   */
  static void english() {
    Map<String, String> strings = Lang.bundledStrings();
    Lang.install((String key, Object[] args) -> {
      String pattern = strings.getOrDefault(key, key);
      return args.length == 0 ? pattern : String.format(pattern, args);
    });
  }

  TabDriver(ConsoleTab tab, Supplier<Hits> hits) {
    this.tab = tab;
    this.hits = hits;
    tab.bounds(8, 8, W, H);
  }

  TabDriver render() {
    now += 16L;
    tab.render(draw, context.set(-1, -1, now));
    return this;
  }

  boolean has(int code, int arg) {
    return hits.get().indexOf(code, arg) != Hits.NONE;
  }

  /** Clicks the hit for {@code code} and {@code arg}, then renders again. */
  TabDriver click(int code, int arg) {
    Hits current = hits.get();
    int hit = current.indexOf(code, arg);
    assertNotEquals(Hits.NONE, hit, () -> "no hit for code " + code + " arg " + arg + " in " + describe(current));
    tab.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, current.centerX(hit), current.centerY(hit), UiKeys.MOUSE_LEFT,
        0));
    return render();
  }

  private static String describe(Hits hits) {
    StringBuilder out = new StringBuilder();
    for (int index = 0; index < hits.size(); index++) {
      out.append(hits.code(index)).append(':').append(hits.arg(index)).append(' ');
    }
    return out.toString();
  }

  TabDriver type(String text) {
    text.codePoints().forEach((int codePoint) -> tab.character(codePoint, 0));
    return render();
  }

  TabDriver key(int key) {
    tab.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, key, 0, 0));
    return render();
  }
}
