package art.arcane.react.client.screen.menu;

import art.arcane.react.client.screen.operate.Fitter;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * A monitor group drawn the way the HUD shows it: the group's colour and name, its header sampler large, and the rest
 * of its samplers beneath, every value live from the stream.
 */
final class GroupPreview {
  static final int HEIGHT_BASE = 46;
  static final int CELL_H = 22;
  static final int MAX_CELLS = 6;

  record Sampler(String id, String name, String value) {
  }

  private final Fitter fit = new Fitter();
  private final List<Sampler> others = new ArrayList<>();
  private Sampler head;
  private String name = "";

  /** Reads the group's samplers from {@code list}, header first. */
  void group(String groupName, String headId, JsonNode list) {
    name = groupName == null ? "" : groupName;
    head = null;
    others.clear();
    for (JsonNode node : list) {
      Sampler sampler = new Sampler(node.path("id").asText(""), node.path("name").asText(""), node.path("value").asText(""));
      if (head == null && sampler.id().equals(headId)) {
        head = sampler;
      } else {
        others.add(sampler);
      }
    }
    if (head == null && !others.isEmpty()) {
      head = others.remove(0);
    }
  }

  void group(String groupName, List<Sampler> ordered, String headId) {
    name = groupName == null ? "" : groupName;
    head = null;
    others.clear();
    for (Sampler sampler : ordered) {
      if (head == null && sampler.id().equals(headId)) {
        head = sampler;
      } else {
        others.add(sampler);
      }
    }
    if (head == null && !others.isEmpty()) {
      head = others.remove(0);
    }
  }

  /** {@code hex} such as {@code #48f06f} as an opaque colour, or {@code fallback}. */
  static int argb(String hex, int fallback) {
    String digits = hex == null ? "" : hex.startsWith("#") ? hex.substring(1) : hex;
    if (digits.length() != 6) {
      return fallback;
    }
    try {
      return 0xFF000000 | Integer.parseInt(digits, 16);
    } catch (NumberFormatException invalid) {
      return fallback;
    }
  }

  int height() {
    int cells = Math.min(MAX_CELLS, others.size());
    return HEIGHT_BASE + ((cells + 1) / 2) * CELL_H + (cells > 0 ? 4 : 0);
  }

  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int argb) {
    Theme theme = context.theme();
    int h = height();
    context.skin().frame(draw, x, y, w, h, theme, FrameRole.HUD);
    int pad = 7;
    draw.fill(x + pad, y + pad + 1, x + pad + 6, y + pad + 7, argb);
    draw.text(fit.fit(draw, name, w - 2 * pad - 10, UiFont.CAPTION, true, context.style()), x + pad + 10, y + pad,
        theme.text(), UiFont.CAPTION, true);
    int top = y + pad + 12;
    if (head == null) {
      draw.text(menu.value("", ""), x + pad, top, theme.dim(), UiFont.TITLE, false);
      return;
    }
    String value = menu.value(head.id(), head.value());
    draw.text(value, x + pad, top, argb, UiFont.TITLE, true);
    int valueW = draw.textWidth(value, UiFont.TITLE, true);
    draw.text(fit.fit(draw, head.name(), w - 2 * pad - valueW - 6, UiFont.CAPTION, false, context.style()),
        x + pad + valueW + 6, top + UiFont.TITLE.size() - UiFont.CAPTION.size(), theme.sub(), UiFont.CAPTION);
    int cellTop = y + HEIGHT_BASE;
    int column = (w - 2 * pad - 6) / 2;
    int cells = Math.min(MAX_CELLS, others.size());
    for (int index = 0; index < cells; index++) {
      Sampler sampler = others.get(index);
      int cx = x + pad + (index % 2) * (column + 6);
      int cy = cellTop + (index / 2) * CELL_H;
      draw.hairlineH(cx, cx + column, cy - 3, theme.faint());
      draw.text(fit.fit(draw, sampler.name(), column, UiFont.CAPTION, false, context.style()), cx, cy, theme.sub(),
          UiFont.CAPTION);
      draw.text(fit.fit(draw, menu.value(sampler.id(), sampler.value()), column, UiFont.BODY, true, context.style()), cx,
          cy + 9, theme.text(), UiFont.BODY, true);
    }
  }
}
