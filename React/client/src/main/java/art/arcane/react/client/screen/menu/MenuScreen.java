package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.UiState;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * A server menu drawn natively: the menu's tiles keep their grid so the layout reads like the chest, each tile shows
 * its real item, and the inspector beside the grid shows the hovered or focused tile's text with one button per click
 * the tile answers. Left, right and shift clicks on a tile send the same clicks the chest would.
 */
public final class MenuScreen implements UiScreen {
  static final int CELL = 22;
  static final int ICON = 16;
  static final int GAP = 2;
  static final int INSPECTOR_MIN = 150;
  static final int INSPECTOR_MAX = 230;
  static final int HERO_ICON = 32;
  static final int MARGIN = 16;
  static final long PRESS_MS = 160L;

  private final BiConsumer<MenuModel, ScreenClick> clicks;
  private final Runnable dismissed;
  private final RenderContext context = new RenderContext();
  private final Map<ScreenClickKind, String> clickLabels = new EnumMap<>(ScreenClickKind.class);
  private final List<Line> lines = new ArrayList<>();
  private final List<ActionButton> buttons = new ArrayList<>();
  private MenuModel model;
  private int width;
  private int height;
  private int frameX;
  private int frameY;
  private int frameW;
  private int frameH;
  private int gridX;
  private int gridY;
  private int cell = CELL;
  private int inspectorX;
  private int inspectorY;
  private int inspectorW;
  private int inspectorH;
  private int hovered = -1;
  private int focused = -1;
  private int laidOutFor = -1;
  private int pressedSlot = -1;
  private long pressedAtMs = Long.MIN_VALUE;
  private long openedAtMs = Long.MIN_VALUE;
  private long replacedAtMs = Long.MIN_VALUE;
  private boolean layoutDirty = true;
  private boolean silent;
  private String titleText = "";

  /** A click the player made on tile {@code slot}. */
  public record ScreenClick(int slot, ScreenClickKind kind) {
  }

  /**
   * {@code clicks} sends a tile click to the server; {@code dismissed} runs when the player closes the screen, not when
   * the server replaces or closes it.
   */
  MenuScreen(MenuModel model, BiConsumer<MenuModel, ScreenClick> clicks, Runnable dismissed) {
    this.clicks = clicks;
    this.dismissed = dismissed;
    for (ScreenClickKind kind : ScreenClickKind.values()) {
      clickLabels.put(kind, Lang.get("react.client.menu.click." + kind.name().toLowerCase(Locale.ROOT)));
    }
    show(model);
  }

  MenuModel model() {
    return model;
  }

  /** Swaps in the server's next screen of this menu without reopening, keeping the hover and focus slots. */
  void show(MenuModel next) {
    boolean first = model == null;
    model = next;
    titleText = next.title.plain.isBlank() ? "" : next.title.plain;
    if (focused < 0 || next.at(focused) == null) {
      focused = firstClickable(next);
    }
    laidOutFor = -1;
    layoutDirty = true;
    if (!first) {
      replacedAtMs = Motion.now();
    }
  }

  /** Closes for a server close or a replacement screen; no {@code ScreenClosed} goes out. */
  void closeSilently() {
    silent = true;
  }

  @Override
  public void init(int width, int height) {
    this.width = width;
    this.height = height;
    layoutDirty = true;
    if (openedAtMs == Long.MIN_VALUE) {
      openedAtMs = Motion.now();
    }
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    context.set(mouseX, mouseY, nowMs);
    if (layoutDirty) {
      layout(draw);
    }
    Theme theme = context.theme();
    Skin skin = context.skin();
    float reveal = Motion.Ease.outCubic(Motion.progress(openedAtMs, Tokens.OPEN_MS));
    float pulse = replacedAtMs == Long.MIN_VALUE ? -1.0F : Motion.progress(replacedAtMs, Tokens.PULSE_MS);
    skin.frame(draw, frameX, frameY, frameW, frameH, theme, FrameRole.PANEL, reveal, pulse >= 1.0F ? -1.0F : pulse);
    skin.header(draw, frameX + Tokens.PAD, frameY, frameW - 2 * Tokens.PAD, Tokens.HEADER, theme,
        titleText.toUpperCase(Locale.ROOT));
    hovered = slotAt(mouseX, mouseY);
    renderGrid(draw, skin, theme, nowMs);
    int shown = hovered >= 0 && model.at(hovered) != null ? hovered : focused;
    if (shown != laidOutFor) {
      inspect(draw, shown);
    }
    renderInspector(draw, skin, theme, mouseX, mouseY);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() != UiMouseEvent.Action.PRESS) {
      return false;
    }
    boolean shift = (event.modifiers() & UiKeys.MOD_SHIFT) != 0;
    for (ActionButton button : buttons) {
      if (button.contains(event.x(), event.y()) && event.button() == UiKeys.MOUSE_LEFT) {
        click(button.slot, button.kind);
        return true;
      }
    }
    int slot = slotAt(event.x(), event.y());
    if (slot < 0 || model.at(slot) == null) {
      return false;
    }
    focused = slot;
    if (event.button() == UiKeys.MOUSE_LEFT) {
      click(slot, shift ? ScreenClickKind.SHIFT_LEFT : ScreenClickKind.LEFT);
      return true;
    }
    if (event.button() == UiKeys.MOUSE_RIGHT) {
      click(slot, shift ? ScreenClickKind.SHIFT_RIGHT : ScreenClickKind.RIGHT);
      return true;
    }
    return false;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.ESCAPE:
        ReactClient.host().close();
        return true;
      case UiKeys.LEFT:
        moveFocus(-1, 0);
        return true;
      case UiKeys.RIGHT:
        moveFocus(1, 0);
        return true;
      case UiKeys.UP:
        moveFocus(0, -1);
        return true;
      case UiKeys.DOWN:
        moveFocus(0, 1);
        return true;
      case UiKeys.TAB:
        cycleFocus(event.shift() ? -1 : 1);
        return true;
      case UiKeys.ENTER:
      case UiKeys.SPACE:
        if (focused >= 0) {
          click(focused, event.shift() ? ScreenClickKind.SHIFT_LEFT : ScreenClickKind.LEFT);
        }
        return true;
      default:
        return false;
    }
  }

  @Override
  public void closed() {
    if (!silent) {
      silent = true;
      dismissed.run();
    }
  }

  public int screenId() {
    return model.screenId;
  }

  /** One line per tile: {@code slot name [clicks]}, for logs. */
  public List<String> summary() {
    List<String> out = new ArrayList<>();
    out.add("#" + model.screenId + " " + model.title.plain + " " + model.columns + "x" + model.rows);
    for (MenuModel.Tile tile : model.tiles) {
      out.add(tile.slot() + " " + tile.icon() + " " + tile.name().plain + " " + tile.actions().keySet());
    }
    return out;
  }

  /** Clicks tile {@code slot} as the mouse would; nothing happens when the tile has no action for {@code kind}. */
  public void click(int slot, ScreenClickKind kind) {
    MenuModel.Tile tile = model.at(slot);
    if (tile == null || !tile.actions().containsKey(kind)) {
      return;
    }
    pressedSlot = slot;
    pressedAtMs = Motion.now();
    clicks.accept(model, new ScreenClick(slot, kind));
  }

  private void layout(UiDraw draw) {
    layoutDirty = false;
    int columns = model.columns;
    int rows = model.rows;
    int available = Math.max(120, width - 2 * MARGIN);
    cell = CELL;
    int gridW = columns * cell;
    int sideBySide = gridW + Tokens.GUTTER + INSPECTOR_MIN + 2 * Tokens.PAD;
    if (sideBySide > available) {
      cell = Math.max(ICON + 2, (available - 2 * Tokens.PAD - Tokens.GUTTER - INSPECTOR_MIN) / columns);
      gridW = columns * cell;
    }
    int gridH = rows * cell;
    boolean stacked = gridW + Tokens.GUTTER + INSPECTOR_MIN + 2 * Tokens.PAD > available;
    if (stacked) {
      cell = Math.max(ICON + 2, Math.min(CELL, (available - 2 * Tokens.PAD) / columns));
      gridW = columns * cell;
      gridH = rows * cell;
      inspectorW = Math.max(INSPECTOR_MIN, Math.min(available - 2 * Tokens.PAD, INSPECTOR_MAX + gridW / 2));
    } else {
      inspectorW = Math.min(INSPECTOR_MAX, available - 2 * Tokens.PAD - Tokens.GUTTER - gridW);
    }
    int bodyH = stacked ? gridH + Tokens.GUTTER + inspectorMinH() : Math.max(gridH, inspectorMinH());
    frameW = stacked ? Math.max(gridW, inspectorW) + 2 * Tokens.PAD : gridW + Tokens.GUTTER + inspectorW + 2 * Tokens.PAD;
    frameH = Math.min(height - 2 * MARGIN, Tokens.HEADER + bodyH + Tokens.PAD + Tokens.GRID);
    frameX = (width - frameW) / 2;
    frameY = Math.max(MARGIN / 2, (height - frameH) / 2);
    gridX = frameX + Tokens.PAD;
    gridY = frameY + Tokens.HEADER + Tokens.GRID;
    if (stacked) {
      inspectorX = frameX + Tokens.PAD;
      inspectorY = gridY + gridH + Tokens.GUTTER;
    } else {
      inspectorX = gridX + gridW + Tokens.GUTTER;
      inspectorY = gridY;
    }
    inspectorH = frameY + frameH - Tokens.PAD - inspectorY;
    laidOutFor = -1;
  }

  private static int inspectorMinH() {
    return HERO_ICON + 6 * Tokens.ROW;
  }

  private void renderGrid(UiDraw draw, Skin skin, Theme theme, long nowMs) {
    int iconSize = Math.min(ICON, cell - 2 * GAP);
    for (MenuModel.Tile tile : model.tiles) {
      int column = tile.slot() % model.columns;
      int row = tile.slot() / model.columns;
      int x = gridX + column * cell;
      int y = gridY + row * cell;
      int size = cell - GAP;
      skin.tile(draw, x, y, size, size, theme, 0);
      boolean pressed = tile.slot() == pressedSlot && nowMs - pressedAtMs < PRESS_MS;
      if (pressed) {
        draw.fill(x, y, x + size, y + size, theme.dim());
      }
      int iconX = x + (size - iconSize) / 2;
      int iconY = y + (size - iconSize) / 2;
      if (tile.dye() != 0) {
        int inset = Math.max(2, size / 5);
        draw.fill(x + inset, y + inset, x + size - inset, y + size - inset, tile.dye());
        Chrome.outline(draw, x + inset, y + inset, size - 2 * inset, size - 2 * inset, theme.sub());
      } else if (!tile.icon().isEmpty()) {
        draw.item(tile.icon(), iconX, iconY, iconSize);
      }
      if (tile.enchanted()) {
        Chrome.lineH(draw, x + 2, x + size - 2, y + size - 2, Chrome.emphasis(draw), theme.line());
      }
      if (tile.slot() == hovered) {
        Chrome.outline(draw, x, y, size, size, theme.text());
      } else if (tile.slot() == focused) {
        Chrome.focusRing(draw, x, y, size, size, theme);
      }
    }
  }

  private void inspect(UiDraw draw, int slot) {
    laidOutFor = slot;
    lines.clear();
    buttons.clear();
    MenuModel.Tile tile = model.at(slot);
    if (tile == null) {
      return;
    }
    int textX = inspectorX + HERO_ICON + Tokens.PAD;
    wrap(draw, tile.name(), textX, inspectorX + inspectorW - textX, UiFont.BODY, true, 3);
    int top = Math.max(lines.isEmpty() ? 0 : lines.get(lines.size() - 1).y + Tokens.ROW, HERO_ICON + Tokens.GRID);
    int loreStart = lines.size();
    for (LegacyText line : tile.lore()) {
      if (line.isBlank()) {
        if (lines.size() > loreStart) {
          top += Tokens.GRID;
        }
        continue;
      }
      int before = lines.size();
      wrapAt(draw, line, inspectorX, inspectorW, UiFont.CAPTION, top, false);
      top += (lines.size() - before) * (draw.lineHeight(UiFont.CAPTION) + 2);
    }
    int buttonY = inspectorY + inspectorH - Tokens.ROW;
    int cursor = inspectorX;
    for (Map.Entry<ScreenClickKind, String> action : tile.actions().entrySet()) {
      String label = clickLabels.get(action.getKey());
      int w = Tokens.ROW + Tokens.GRID + draw.textWidth(label, UiFont.CAPTION, true) + Tokens.PAD;
      if (cursor + w > inspectorX + inspectorW && cursor > inspectorX) {
        cursor = inspectorX;
        buttonY -= Tokens.ROW + GAP;
      }
      buttons.add(new ActionButton(slot, action.getKey(), label, glyph(action.getValue()), cursor, buttonY, w));
      cursor += w + GAP;
    }
    int lowest = buttons.isEmpty() ? inspectorY + inspectorH : buttonY - Tokens.GRID;
    lines.removeIf((Line line) -> inspectorY + line.y + draw.lineHeight(line.font) > lowest);
  }

  private void wrap(UiDraw draw, LegacyText text, int x, int w, UiFont font, boolean strong, int maxLines) {
    int before = lines.size();
    wrapAt(draw, text, x, w, font, 0, strong);
    while (lines.size() - before > maxLines) {
      lines.remove(lines.size() - 1);
    }
    if (strong) {
      for (int index = before; index < lines.size(); index++) {
        Line line = lines.get(index);
        lines.set(index, new Line(line.runs, line.y, font, true));
      }
    }
  }

  /** Splits {@code text} into lines of at most {@code w} at word ends, starting {@code top} below the inspector top. */
  private void wrapAt(UiDraw draw, LegacyText text, int x, int w, UiFont font, int top, boolean strongAll) {
    int lineHeight = draw.lineHeight(font) + 2;
    List<Placed> current = new ArrayList<>();
    StringBuilder lineText = new StringBuilder();
    int y = top;
    for (LegacyText.Run run : text.runs) {
      boolean strong = strongAll || run.strong();
      for (String word : run.text().split("(?<= )")) {
        String candidate = lineText + word;
        if (draw.textWidth(candidate.stripTrailing(), font, strong) > w && lineText.length() > 0) {
          lines.add(new Line(current, y, font, false));
          current = new ArrayList<>();
          lineText.setLength(0);
          y += lineHeight;
          word = word.stripLeading();
        }
        if (draw.textWidth(word.stripTrailing(), font, strong) > w) {
          word = ellipsize(draw, word.stripTrailing(), font, strong, w);
        }
        Placed last = current.isEmpty() ? null : current.get(current.size() - 1);
        if (last != null && last.role == run.role() && last.strong == strong) {
          current.set(current.size() - 1, new Placed(last.text + word, last.x, last.role, strong));
        } else {
          current.add(new Placed(word, x + draw.textWidth(lineText.toString(), font, strong), run.role(), strong));
        }
        lineText.append(word);
      }
    }
    if (!current.isEmpty()) {
      lines.add(new Line(current, y, font, false));
    }
  }

  private void renderInspector(UiDraw draw, Skin skin, Theme theme, int mouseX, int mouseY) {
    MenuModel.Tile tile = model.at(laidOutFor);
    if (tile == null) {
      return;
    }
    skin.tile(draw, inspectorX, inspectorY, HERO_ICON, HERO_ICON, theme, 0);
    if (tile.dye() != 0) {
      draw.fill(inspectorX + 4, inspectorY + 4, inspectorX + HERO_ICON - 4, inspectorY + HERO_ICON - 4, tile.dye());
    } else if (!tile.icon().isEmpty()) {
      draw.item(tile.icon(), inspectorX + (HERO_ICON - 24) / 2, inspectorY + (HERO_ICON - 24) / 2, 24);
    }
    for (Line line : lines) {
      for (Placed placed : line.runs) {
        draw.text(placed.text, placed.x, inspectorY + line.y, placed.role.argb(theme), line.font, line.strong || placed.strong);
      }
    }
    for (ActionButton button : buttons) {
      UiState state = button.contains(mouseX, mouseY) ? UiState.HOVER : UiState.IDLE;
      skin.button(draw, button.x, button.y, button.w, Tokens.ROW, theme, button.label, button.glyph, state);
    }
  }

  private int slotAt(double px, double py) {
    if (px < gridX || py < gridY) {
      return -1;
    }
    int column = (int) ((px - gridX) / cell);
    int row = (int) ((py - gridY) / cell);
    if (column >= model.columns || row >= model.rows) {
      return -1;
    }
    return row * model.columns + column;
  }

  private void moveFocus(int dx, int dy) {
    int start = focused < 0 ? firstClickable(model) : focused;
    if (start < 0) {
      return;
    }
    int column = start % model.columns;
    int row = start / model.columns;
    for (int step = 1; step <= Math.max(model.columns, model.rows); step++) {
      int nextColumn = column + dx * step;
      int nextRow = row + dy * step;
      if (nextColumn < 0 || nextRow < 0 || nextColumn >= model.columns || nextRow >= model.rows) {
        return;
      }
      int slot = nextRow * model.columns + nextColumn;
      if (model.at(slot) != null) {
        focused = slot;
        return;
      }
    }
  }

  private void cycleFocus(int step) {
    List<MenuModel.Tile> tiles = model.tiles;
    if (tiles.isEmpty()) {
      return;
    }
    int index = 0;
    for (int candidate = 0; candidate < tiles.size(); candidate++) {
      if (tiles.get(candidate).slot() == focused) {
        index = Math.floorMod(candidate + step, tiles.size());
        break;
      }
    }
    focused = tiles.get(index).slot();
  }

  static int firstClickable(MenuModel model) {
    for (MenuModel.Tile tile : model.tiles) {
      if (tile.clickable()) {
        return tile.slot();
      }
    }
    return model.tiles.isEmpty() ? -1 : model.tiles.get(0).slot();
  }

  static Glyph glyph(String action) {
    switch (action) {
      case "open":
        return Glyph.EXPAND;
      case "apply":
        return Glyph.CHECK;
      case "preset":
        return Glyph.CONFIG;
      case "input":
        return Glyph.TWEAK;
      case "language":
        return Glyph.WORLD;
      case "none":
        return Glyph.LOCK;
      default:
        return Glyph.ACTION;
    }
  }

  private static String ellipsize(UiDraw draw, String text, UiFont font, boolean strong, int width) {
    String ellipsis = "…";
    int end = text.length();
    while (end > 1 && draw.textWidth(text.substring(0, end) + ellipsis, font, strong) > width) {
      end--;
    }
    return text.substring(0, end) + ellipsis;
  }

  private record Placed(String text, int x, LegacyText.Role role, boolean strong) {
  }

  private record Line(List<Placed> runs, int y, UiFont font, boolean strong) {
  }

  private static final class ActionButton {
    private final int slot;
    private final ScreenClickKind kind;
    private final String label;
    private final Glyph glyph;
    private final int x;
    private final int y;
    private final int w;

    private ActionButton(int slot, ScreenClickKind kind, String label, Glyph glyph, int x, int y, int w) {
      this.slot = slot;
      this.kind = kind;
      this.label = label;
      this.glyph = glyph;
      this.x = x;
      this.y = y;
      this.w = w;
    }

    private boolean contains(double px, double py) {
      return px >= x && px < x + w && py >= y && py < y + Tokens.ROW;
    }
  }
}
