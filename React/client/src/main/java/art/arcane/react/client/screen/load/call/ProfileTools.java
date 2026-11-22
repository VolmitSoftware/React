package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.Toggle;

/**
 * The STAGE's tool row: the all-threads switch at the left, the owner filter chip that clears it, and the tree's
 * minimum-percent stepper at the right. The switch and stepper act on the live profiler only.
 */
final class ProfileTools extends Component {
  private final ProfileView model;
  private final Profiler profiler;
  private final TraceWords words;
  private final Toggle threads;
  private final Button chip;
  private final Button less;
  private final Button more;
  private final int toggleW;
  private final int minLabelW;
  private boolean live = true;
  private boolean capturedAll;

  ProfileTools(ProfileView model, Profiler profiler, TraceWords words, Runnable clearOwner) {
    this.model = model;
    this.profiler = profiler;
    this.words = words;
    threads = new Toggle(words.allThreads, false, profiler::allThreads);
    chip = new Button("", Glyph.CLOSE, clearOwner);
    chip.weight(ButtonWeight.QUIET);
    less = new Button("", Glyph.MINUS, () -> model.min(model.minIndex() - 1));
    more = new Button("", Glyph.PLUS, () -> model.min(model.minIndex() + 1));
    toggleW = Reserve.text(words.allThreads) + Toggle.TRACK_W + 2 * Tokens.GRID;
    int widest = 0;
    for (String label : words.minimums) {
      widest = Math.max(widest, Reserve.text(label));
    }
    minLabelW = widest;
  }

  Toggle threads() {
    return threads;
  }

  Button chip() {
    return chip;
  }

  Button less() {
    return less;
  }

  Button more() {
    return more;
  }

  /** The owner's name on the chip. */
  void owner(String name) {
    chip.label(name);
  }

  /** Whether the live profile shows, and for a capture whether it sampled all threads. */
  void source(boolean liveProfile, boolean allThreads) {
    live = liveProfile;
    capturedAll = allThreads;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    int controlY = y + (h - Tokens.TARGET) / 2;
    threads.bounds(x, y, Math.min(toggleW, w / 2), h);
    int right = x + w - Tokens.GRID;
    more.bounds(right - Tokens.TARGET, controlY, Tokens.TARGET, Tokens.TARGET);
    int minLeft = right - 2 * Tokens.TARGET - minLabelW - 2 * Tokens.GRID;
    less.bounds(minLeft, controlY, Tokens.TARGET, Tokens.TARGET);
    int chipX = threads.x() + threads.w() + Tokens.GRID;
    chip.bounds(chipX, controlY, Math.max(0, minLeft - Tokens.GRID - chipX), Tokens.TARGET);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (live) {
      threads.value(Profiler.ALL_THREADS.equals(profiler.threads()));
      threads.state(profiler.editable() ? ControlState.NORMAL : ControlState.DISABLED);
    } else {
      threads.value(capturedAll);
      threads.state(ControlState.DISABLED);
    }
    threads.render(draw, context);
    if (model.owner() != null) {
      chip.render(draw, context);
    }
    less.enabled(live && model.minIndex() > 0);
    more.enabled(live && model.minIndex() < ProfileView.MIN_PERCENTS.length - 1);
    less.render(draw, context);
    more.render(draw, context);
    String min = words.minimums[model.minIndex()];
    int minW = draw.textWidth(min, UiFont.BODY, false);
    int minX = less.x() + Tokens.TARGET + Tokens.GRID + (minLabelW - minW) / 2;
    draw.text(min, minX, Chrome.middle(draw, less.y(), Tokens.TARGET, UiFont.BODY),
        live ? context.theme().text() : context.theme().sub(), UiFont.BODY);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (threads.state() == ControlState.NORMAL && threads.mouse(event)) {
      return true;
    }
    if (model.owner() != null && chip.mouse(event)) {
      return true;
    }
    return less.mouse(event) || more.mouse(event);
  }
}
