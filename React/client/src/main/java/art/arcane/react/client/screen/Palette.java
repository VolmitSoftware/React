package art.arcane.react.client.screen;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Fade;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.TextField;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The type-anywhere palette: a query field over at most {@link #ROWS} ranked rows, each with its kind, name and live
 * value. Enter runs the row (or hands it to the opener's pick callback), Right takes its second action, Space toggles a
 * feature or tweak row reached with the arrows and stays open. Escape, or Backspace on an empty query, closes it.
 */
public final class Palette extends Component {
  public static final int ROWS = 9;
  private static final int RANKED = 64;
  private static final long REFILL_MS = 1_000L;

  private final PaletteIndex index;
  private final Router router;
  private final Runnable refill;
  private final Supplier<String> openPlace;
  private final TextField field = new TextField("", (String text) -> queryChanged());
  private final List<PaletteEntry> shown = new ArrayList<>();
  private final String[] kinds = new String[PaletteEntry.Kind.values().length];
  private final String noMatchText;
  private final TextFit names = new TextFit();
  private final TextFit values = new TextFit();
  private final Fade[] hover = new Fade[ROWS];
  private Consumer<PaletteEntry> onPick;
  private Runnable onDismiss;
  private PaletteEntry.Kind filter;
  private boolean open;
  private boolean navigated;
  private int selected;
  private int top;
  private int rows;
  private int kindW;
  private long openedAtMs;
  private long filledAtMs;

  public Palette(PaletteIndex index, Router router, Runnable refill, Supplier<String> openPlace) {
    this.index = index;
    this.router = router;
    this.refill = refill;
    this.openPlace = openPlace;
    for (PaletteEntry.Kind kind : PaletteEntry.Kind.values()) {
      kinds[kind.ordinal()] = Lang.get("react.client.palette.kind." + kind.name().toLowerCase(Locale.ROOT))
          .toUpperCase(Locale.ROOT);
      kindW = Math.max(kindW, Reserve.text(kinds[kind.ordinal()], UiFont.CAPTION));
    }
    noMatchText = Lang.get("react.client.palette.no_match");
    for (int row = 0; row < ROWS; row++) {
      hover[row] = new Fade(Tokens.HOVER_MS);
    }
    field.maxLength(64);
  }

  /** Opens with {@code text} typed, narrowed to {@code kind} when not null; a pick callback replaces Enter's action. */
  public void open(String text, PaletteEntry.Kind kind, Consumer<PaletteEntry> pick) {
    open(text, kind, pick, null);
  }

  /** As {@link #open(String, PaletteEntry.Kind, Consumer)}; {@code dismiss} runs when it closes without a pick. */
  public void open(String text, PaletteEntry.Kind kind, Consumer<PaletteEntry> pick, Runnable dismiss) {
    open = true;
    onDismiss = dismiss;
    filter = kind;
    onPick = pick;
    navigated = false;
    openedAtMs = Motion.now();
    field.value(text == null ? "" : text);
    field.caret(field.value().length(), false);
    field.focused(true);
    fill();
  }

  public void close() {
    open = false;
    onPick = null;
    filter = null;
    field.focused(false);
    shown.clear();
    Runnable dismiss = onDismiss;
    onDismiss = null;
    if (dismiss != null) {
      dismiss.run();
    }
  }

  public boolean isOpen() {
    return open;
  }

  /** When the palette last opened, for the scrim fade. */
  public long openedAtMs() {
    return openedAtMs;
  }

  public String query() {
    return field.value();
  }

  public PaletteEntry.Kind filter() {
    return filter;
  }

  /** The ranked rows for the current query. */
  public List<PaletteEntry> shown() {
    return shown;
  }

  /** The highlighted row, or null. */
  public PaletteEntry selected() {
    return selected >= 0 && selected < shown.size() ? shown.get(selected) : null;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    rows = Math.max(1, Math.min(ROWS, (h - Tokens.ROW_CONTROL) / Tokens.ROW));
    field.bounds(x, y, w, Tokens.ROW_CONTROL);
    clampWindow();
  }

  /** Rebuilds the index and re-ranks; called on open and once a second while open so arriving data shows. */
  private void fill() {
    filledAtMs = Motion.now();
    refill.run();
    rank();
  }

  private void queryChanged() {
    navigated = false;
    rank();
  }

  private void rank() {
    PaletteEntry keep = selected();
    shown.clear();
    shown.addAll(index.rank(field.value(), filter, openPlace.get(), router.recents(), RANKED));
    int at = keep == null ? -1 : shown.indexOf(keep);
    selected = at >= 0 && navigated ? at : 0;
    if (at < 0 || !navigated) {
      top = 0;
    }
    clampWindow();
  }

  private void clampWindow() {
    if (selected < top) {
      top = selected;
    } else if (selected >= top + rows) {
      top = selected - rows + 1;
    }
    top = Math.max(0, Math.min(top, Math.max(0, shown.size() - rows)));
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (!open) {
      return;
    }
    long now = context.nowMs();
    if (now - filledAtMs >= REFILL_MS) {
      fill();
    }
    Theme theme = context.theme();
    Skin skin = context.skin();
    float in = Motion.Ease.outCubic(Motion.progress(openedAtMs, Tokens.POPOVER_MS));
    int listH = rows * Tokens.ROW;
    draw.pushPose();
    draw.translate(0.0F, Math.round((in - 1.0F) * 4.0F));
    skin.overlay(draw, x, y, w, Tokens.ROW_CONTROL + listH, theme, FrameRole.PALETTE);
    field.render(draw, context);
    int listY = y + Tokens.ROW_CONTROL;
    if (shown.isEmpty() && !field.value().isBlank()) {
      draw.text(noMatchText, x + Tokens.PAD, Chrome.middle(draw, listY, Tokens.ROW, UiFont.BODY), theme.sub(),
          UiFont.BODY);
    }
    int valueW = Math.max(0, (w - 2 * Tokens.PAD - kindW) / 3);
    int nameX = x + Tokens.PAD + kindW + Tokens.PAD;
    for (int row = 0; row < rows; row++) {
      int at = top + row;
      int rowY = listY + row * Tokens.ROW;
      boolean over = at < shown.size() && context.mouseX() >= x && context.mouseX() < x + w
          && context.mouseY() >= rowY && context.mouseY() < rowY + Tokens.ROW;
      float lift = hover[row].update(now, over);
      if (at >= shown.size()) {
        continue;
      }
      PaletteEntry entry = shown.get(at);
      boolean chosen = at == selected;
      skin.row(draw, x, rowY, w, Tokens.ROW, theme, lift, chosen ? 1.0F : 0.0F, RowState.NORMAL);
      int captionY = Chrome.middle(draw, rowY, Tokens.ROW, UiFont.CAPTION);
      int textY = Chrome.middle(draw, rowY, Tokens.ROW, UiFont.BODY);
      draw.text(kinds[entry.kind().ordinal()], x + Tokens.PAD, captionY, theme.sub(), UiFont.CAPTION);
      String value = entry.value() == null ? null : entry.value().get();
      int valueRight = x + w - Tokens.PAD;
      String fitted = value == null || value.isEmpty() ? ""
          : values.fit(draw, row, value, TextFit.numeric(value) ? valueRight - nameX : valueW, UiFont.BODY, false);
      int fittedW = fitted.isEmpty() ? 0 : draw.textWidth(fitted, UiFont.BODY);
      int nameW = valueRight - nameX - (fitted.isEmpty() ? 0 : Math.max(valueW, fittedW) + Tokens.PAD);
      draw.text(names.fit(draw, row, entry.name(), nameW, UiFont.BODY, chosen), nameX, textY,
          chosen ? theme.text() : Motion.mix(theme.sub(), theme.text(), Math.max(lift, 0.6F)), UiFont.BODY, chosen);
      if (!fitted.isEmpty()) {
        draw.text(fitted, valueRight - fittedW, textY, theme.text(), UiFont.BODY);
      }
    }
    draw.popPose();
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!open) {
      return false;
    }
    if (event.action() != UiMouseEvent.Action.PRESS) {
      return true;
    }
    int listY = y + Tokens.ROW_CONTROL;
    if (event.x() < x || event.x() >= x + w || event.y() < y || event.y() >= listY + rows * Tokens.ROW) {
      close();
      return true;
    }
    if (event.y() < listY) {
      field.mouse(event);
      return true;
    }
    int at = top + (int) ((event.y() - listY) / Tokens.ROW);
    if (at < shown.size() && event.button() == UiKeys.MOUSE_LEFT) {
      commit(shown.get(at));
    } else if (at < shown.size() && event.button() == UiKeys.MOUSE_RIGHT) {
      right(shown.get(at));
    }
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (!open) {
      return false;
    }
    move(amount > 0 ? -1 : 1);
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!open) {
      return false;
    }
    if (!down(event)) {
      return true;
    }
    switch (event.key()) {
      case UiKeys.ESCAPE:
        close();
        return true;
      case UiKeys.BACKSPACE:
        if (field.value().isEmpty()) {
          close();
          return true;
        }
        return field.key(event);
      case UiKeys.UP:
        move(-1);
        return true;
      case UiKeys.DOWN:
      case UiKeys.TAB:
        move(event.key() == UiKeys.TAB && event.shift() ? -1 : 1);
        return true;
      case UiKeys.PAGE_UP:
        move(-rows);
        return true;
      case UiKeys.PAGE_DOWN:
        move(rows);
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        if (selected() != null) {
          commit(selected());
        }
        return true;
      case UiKeys.RIGHT:
        if (field.caret() == field.value().length() && selected() != null && selected().right() != null) {
          right(selected());
          return true;
        }
        return field.key(event);
      case UiKeys.SPACE:
        if (navigated && toggles(selected())) {
          used(selected());
          selected().enter().run();
          return true;
        }
        return true;
      default:
        field.key(event);
        return true;
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (!open) {
      return false;
    }
    if (codePoint == ' ' && navigated && toggles(selected())) {
      return true;
    }
    field.character(codePoint, modifiers);
    return true;
  }

  private void move(int delta) {
    if (shown.isEmpty()) {
      return;
    }
    navigated = true;
    selected = Math.max(0, Math.min(shown.size() - 1, selected + delta));
    clampWindow();
  }

  private void commit(PaletteEntry entry) {
    used(entry);
    Consumer<PaletteEntry> pick = onPick;
    onDismiss = null;
    close();
    if (pick != null) {
      pick.accept(entry);
    } else if (entry.enter() != null) {
      entry.enter().run();
    }
  }

  private void right(PaletteEntry entry) {
    if (entry.right() == null || onPick != null) {
      return;
    }
    used(entry);
    close();
    entry.right().run();
  }

  private void used(PaletteEntry entry) {
    router.used(PaletteIndex.key(entry));
  }

  private boolean toggles(PaletteEntry entry) {
    return entry != null && onPick == null && entry.enter() != null
        && (entry.kind() == PaletteEntry.Kind.FEATURE || entry.kind() == PaletteEntry.Kind.TWEAK);
  }
}
