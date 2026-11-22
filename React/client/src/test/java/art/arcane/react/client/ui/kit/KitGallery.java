package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.FieldState;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Every kit component in every state of spec 5.1, laid out on one {@value #WIDTH} x {@value #HEIGHT} canvas. The shot
 * test paints it per skin and theme; the parity scenes compare its component bounds across skins. Build it a second
 * or more before {@code nowMs} on the motion clock so opening animations have settled when it paints.
 */
final class KitGallery {
  static final int WIDTH = 800;
  static final int HEIGHT = 570;
  private static final String[] PLACES = {"HEALTH", "LOAD", "MAPS", "CONTROLS"};
  private static final String[] ROWS = {"Rest", "Hover", "Selected", "Off", "Disabled", "Pending"};
  private static final String[] WEIGHT_LABELS = {"Save", "Apply", "Drop", "More"};
  private static final String[] BUTTON_STATES = {"rest", "hover", "press", "focus", "disabled", "pending"};

  /** One paint step: draws a component or some chrome in a given state. */
  private interface Step {
    void run(UiDraw draw, RenderContext context);
  }

  private final List<Component> laid = new ArrayList<>();
  private final List<Component> closable = new ArrayList<>();
  private final List<Step> steps = new ArrayList<>();
  private final long now;

  KitGallery(long nowMs) {
    now = nowMs;
    columnA();
    columnB();
    columnC();
  }

  /** The placed components, for the parity check. */
  List<Component> components() {
    return laid;
  }

  void close() {
    for (Component component : closable) {
      component.close();
    }
  }

  /** Paints the gallery over a dusk backdrop, or a day sky and snow with {@code daylight}. */
  void paint(UiDraw draw, boolean daylight) {
    if (daylight) {
      Fixtures.daylight(draw, WIDTH, HEIGHT);
    } else {
      Fixtures.backdrop(draw, WIDTH, HEIGHT);
    }
    RenderContext context = new RenderContext();
    context.set(-1, -1, now);
    draw.fill(0, 0, WIDTH, HEIGHT, Tokens.alpha(context.theme().panel(), Tokens.PANEL_CONSOLE));
    for (Step step : steps) {
      context.set(-1, -1, now);
      step.run(draw, context);
    }
  }

  private <C extends Component> C add(C component, int x, int y, int w, int h) {
    component.bounds(x, y, w, h);
    laid.add(component);
    return component;
  }

  private void caption(String text, int x, int y) {
    steps.add((UiDraw draw, RenderContext context) -> draw.text(text, x, y, Chrome.fade(context.theme().sub(), 0.8F),
        UiFont.CAPTION));
  }

  /** Renders {@code component} with the pointer at {@code mx, my}. */
  private void render(Component component, int mx, int my) {
    steps.add((UiDraw draw, RenderContext context) -> component.render(draw, context.set(mx, my, now)));
  }

  private void render(Component component) {
    render(component, -1, -1);
  }

  private void columnA() {
    int left = 12;
    caption("frame, places: rest hover selected locked, crumbs", left, 4);
    steps.add((UiDraw draw, RenderContext context) -> {
      Theme theme = context.theme();
      Skin skin = context.skin();
      skin.frame(draw, left, 14, 250, 64, theme, FrameRole.CONSOLE, 1.0F, 0);
      draw.text("REACT", left + 8, Chrome.middle(draw, 14, Tokens.TOPBAR, UiFont.BODY), theme.text(), UiFont.BODY, true);
      int placeX = left + 44;
      for (int index = 0; index < PLACES.length; index++) {
        float hover = index == 1 ? 1.0F : 0.0F;
        float selected = index == 2 ? 1.0F : 0.0F;
        boolean locked = index == 3;
        int w = 48;
        skin.place(draw, placeX, 14, w, Tokens.TOPBAR, theme, hover, selected, locked);
        draw.text(PLACES[index], placeX + 4, Chrome.middle(draw, 14, Tokens.TOPBAR, UiFont.BODY),
            skin.placeInk(theme, hover, selected, locked), UiFont.BODY, selected > 0.5F);
        placeX += w + 2;
      }
      skin.divider(draw, left, 14 + Tokens.TOPBAR + Tokens.CONTEXT, left + 250, 14 + Tokens.TOPBAR + Tokens.CONTEXT,
          theme);
    });
    Breadcrumbs crumbs = add(new Breadcrumbs((int index) -> {
    }), left + 8, 14 + Tokens.TOPBAR, 234, Tokens.CONTEXT);
    crumbs.crumbs(List.of("CONTROLS", "Features", "Performance", "Activation range"));
    render(crumbs, left + 30, 14 + Tokens.TOPBAR + 8);

    caption("panes: rows rest hover selected off disabled pending; inspector", left, 82);
    Pane nav = add(new Pane(PaneRole.NAV, false), left, 92, 120, 120);
    nav.title("Features");
    nav.meta("61 of 63");
    render(nav);
    steps.add((UiDraw draw, RenderContext context) -> {
      Theme theme = context.theme();
      for (int index = 0; index < ROWS.length; index++) {
        int top = nav.bodyY() + index * Tokens.ROW;
        RowState state = index == 3 ? RowState.OFF : index == 4 ? RowState.DISABLED : index == 5 ? RowState.PENDING
            : RowState.NORMAL;
        context.skin().row(draw, nav.bodyX(), top, nav.bodyW(), Tokens.ROW, theme, index == 1 ? 1.0F : 0.0F,
            index == 2 ? 1.0F : 0.0F, state);
        boolean strong = index == 2;
        int ink = index >= 3 ? theme.sub() : index == 0 ? Chrome.fade(theme.text(), 0.9F) : theme.text();
        draw.text(ROWS[index], nav.bodyX() + Tokens.GRID + 2, Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY), ink,
            UiFont.BODY, strong);
      }
    });
    Inspector<String> inspector = add(new Inspector<>(true), left + 128, 92, 122, 120);
    inspector.title("Activation range");
    render(inspector);
    Facts facts = add(new Facts(), inspector.bodyX(), inspector.bodyY(), inspector.bodyW(), 4 * Tokens.ROW_FACT);
    facts.add("Tick interval", "1000 ms");
    facts.add("Current range", "48");
    facts.add("Tick time", "2.10 ms", Tokens.GOOD);
    facts.add("Backlog", "64", Tokens.BAD);
    render(facts);
    Button apply = add(new Button("Apply", null, () -> {
    }), inspector.x() + Tokens.GRID, inspector.footY() + 2, 52, Tokens.TARGET);
    apply.weight(ButtonWeight.PRIMARY);
    render(apply);

    caption("hud frame, status flash; tiles plain good warn bad", left, 216);
    Metric hudMetric = add(new Metric("TPS"), left + 6, 236, 108, Tokens.ROW);
    hudMetric.value("20.0", "");
    steps.add((UiDraw draw, RenderContext context) -> {
      Theme theme = context.theme();
      context.skin().frame(draw, left, 226, 120, 34, theme, FrameRole.HUD, 1.0F, 0);
      context.skin().frame(draw, left + 130, 226, 120, 34, theme, FrameRole.HUD, 0.45F, Tokens.BAD);
      draw.text("Tick over budget", left + 136, 238, Tokens.BAD, UiFont.BODY);
      int[] statuses = {0, Tokens.GOOD, Tokens.WARN, Tokens.BAD};
      for (int index = 0; index < statuses.length; index++) {
        context.skin().tile(draw, left + index * 63, 266, 59, 26, theme, statuses[index]);
      }
    });
    render(hudMetric);

    caption("table: selected, hover; scrollbar", left, 298);
    Table table = add(Fixtures.costTable(false), left, 308, 250, 80);
    table.select(1);
    render(table, left + 40, 308 + Tokens.ROW * 3 + 6);
    closable.add(table);

    caption("tree, focused; scroll area with edge fade, bar hover", left, 392);
    TreeList tree = add(Fixtures.hotTree(), left, 402, 122, 74);
    tree.select(2);
    tree.focus(true, true);
    render(tree);
    ScrollArea area = add(new ScrollArea(), left + 130, 402, 120, 74);
    area.contentHeight(Tokens.ROW * 12);
    area.scrollTo(Tokens.ROW * 3);
    steps.add((UiDraw draw, RenderContext context) -> {
      area.begin(draw);
      for (int row = 0; row < 12; row++) {
        draw.text(Fixtures.OWNERS[row % Fixtures.OWNERS.length], 4, row * Tokens.ROW + 4, context.theme().text(),
            UiFont.BODY);
      }
      area.end(draw);
      area.render(draw, context.set(area.x() + area.w() - 2, area.y() + 30, now));
    });

    caption("slip: pending, ok, error", left, 480);
    Slip pending = add(new Slip(), left, 490, 250, Tokens.STATUS);
    Slip ok = add(new Slip(), left, 504, 250, Tokens.STATUS);
    Slip error = add(new Slip(), left, 518, 250, Tokens.STATUS);
    pending.pending("Applying...");
    ok.ok("Saved");
    error.error("Value must be at most 64");
    render(pending);
    render(ok);
    render(error);

    caption("panel frame, overlay", left, 534);
    steps.add((UiDraw draw, RenderContext context) -> {
      context.skin().frame(draw, left, 544, 120, 20, context.theme(), FrameRole.PANEL, 1.0F, 0);
      context.skin().overlay(draw, left + 130, 544, 120, 20, context.theme(), FrameRole.POPOVER);
    });
  }

  private void columnB() {
    int left = 276;
    caption("buttons: rest hover press focus disabled pending", left, 4);
    ButtonWeight[] weights = ButtonWeight.values();
    for (int row = 0; row < weights.length; row++) {
      for (int column = 0; column < BUTTON_STATES.length; column++) {
        int bx = left + column * 42;
        int by = 14 + row * 24;
        Button button = add(new Button(WEIGHT_LABELS[row], null, () -> {
        }), bx, by, 38, Tokens.ROW_CONTROL);
        button.weight(weights[row]);
        int mx = column == 1 || column == 2 ? bx + 6 : -1;
        int my = column == 1 || column == 2 ? by + 6 : -1;
        if (column == 2) {
          button.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, mx, my, 0, 0));
        }
        if (column == 3) {
          button.focus(true, true);
        }
        if (column == 4) {
          button.state(ControlState.DISABLED);
        }
        if (column == 5) {
          button.state(ControlState.PENDING);
        }
        render(button, mx, my);
      }
    }

    caption("inline confirm", left, 112);
    Button confirm = add(new Button("Apply preset", null, () -> {
    }), left, 122, 120, Tokens.ROW_CONTROL);
    confirm.confirm(true);
    confirm.activate();
    render(confirm);

    caption("toggles: off on hover focus disabled pending", left, 146);
    for (int index = 0; index < 6; index++) {
      Toggle toggle = add(new Toggle(index == 0 ? "Off" : index == 1 ? "On" : index == 2 ? "Hover" : index == 3
          ? "Focus" : index == 4 ? "Disabled" : "Pending", index % 2 == 1 || index == 4,
          (Boolean value) -> {
          }), left + (index % 2) * 128, 156 + (index / 2) * 22, 122, Tokens.ROW_CONTROL);
      if (index == 3) {
        toggle.focus(true, true);
      }
      if (index == 4) {
        toggle.state(ControlState.DISABLED);
      }
      if (index == 5) {
        toggle.state(ControlState.PENDING);
      }
      int t = index;
      render(toggle, t == 2 ? toggle.x() + 10 : -1, t == 2 ? toggle.y() + 10 : -1);
    }

    caption("segments: selected, hover; focused", left, 224);
    Segments segments = add(new Segments(List.of("All", "Entities", "Blocks", "Events"), (int index) -> {
    }), left, 234, 250, Tokens.ROW);
    segments.selected(1);
    render(segments, left + 200, 240);
    Segments focused = add(new Segments(List.of("Wire", "Strip", "Slab"), (int index) -> {
    }), left, 254, 160, Tokens.ROW);
    focused.focus(true, true);
    render(focused);

    caption("fields: rest, editing, invalid, disabled, read only, dropdown", left, 276);
    TextField rest = add(new TextField("1000", (String value) -> {
    }), left, 286, 122, Tokens.ROW_CONTROL);
    render(rest);
    TextField editing = add(new TextField("240", (String value) -> {
    }), left + 128, 286, 122, Tokens.ROW_CONTROL);
    editing.focused(true);
    render(editing);
    TextField invalid = add(new TextField("-5", (String value) -> {
    }), left, 310, 122, Tokens.ROW_CONTROL);
    invalid.invalid(true);
    render(invalid);
    TextField disabled = add(new TextField("18", (String value) -> {
    }), left + 128, 310, 122, Tokens.ROW_CONTROL);
    disabled.enabled(false);
    render(disabled);
    steps.add((UiDraw draw, RenderContext context) -> {
      context.skin().field(draw, left, 334, 122, Tokens.ROW_CONTROL, context.theme(), 0.0F, FieldState.READ_ONLY);
      draw.text("48", left + 3, Chrome.middle(draw, 334, Tokens.ROW_CONTROL, UiFont.BODY), context.theme().text(),
          UiFont.BODY);
    });
    Dropdown closed = add(new Dropdown(List.of("overworld", "the_nether", "the_end"), 0, (int index) -> {
    }), left + 128, 334, 122, Tokens.ROW_CONTROL);
    render(closed);
    Dropdown open = add(new Dropdown(List.of("overworld", "the_nether", "the_end"), 1, (int index) -> {
    }), left, 358, 122, Tokens.ROW_CONTROL);
    open.activate();

    caption("sliders: rest hover focus disabled", left, 432);
    for (int index = 0; index < 4; index++) {
      Slider slider = add(new Slider(0, 100, 5, 20 + index * 20, (double value) -> {
      }), left + (index % 2) * 128, 442 + (index / 2) * 22, 122, Tokens.ROW_CONTROL);
      if (index == 2) {
        slider.focus(true, true);
      }
      if (index == 3) {
        slider.enabled(false);
      }
      int t = index;
      render(slider, t == 1 ? slider.x() + 40 : -1, t == 1 ? slider.y() + 10 : -1);
    }

    caption("steppers: rest, focus, disabled; metrics", left, 488);
    for (int index = 0; index < 3; index++) {
      Stepper stepper = add(new Stepper(0, 50, 5, 25, (long value) -> {
      }), left + index * 84, 498, 80, Tokens.ROW_CONTROL);
      if (index == 1) {
        stepper.focus(true, true);
      }
      if (index == 2) {
        stepper.enabled(false);
      }
      render(stepper);
    }
    Metric cost = add(new Metric("Cost"), left, 522, 122, Tokens.ROW);
    cost.value("18.9", "ms/s");
    render(cost);
    Metric bad = add(new Metric("Tick time p95"), left + 128, 522, 122, Tokens.ROW);
    bad.value("68.2", "ms");
    bad.status(Tokens.BAD);
    render(bad);
    Metric missing = add(new Metric("Player ping"), left, 540, 122, Tokens.ROW);
    missing.value(null, "ms");
    render(missing);
    render(open);
  }

  private void columnC() {
    int left = 540;
    caption("area graph: budget line, scaled to budget, scrub", left, 4);
    AreaGraph graph = add(new AreaGraph(), left, 14, 248, 60);
    graph.series(0, Fixtures.wave(200, 3.0F, 1.2F, 0, 140, 9), "tick");
    graph.budget(50.0F, "budget");
    graph.scaleToBudget(true);
    graph.unit("ms");
    graph.scrub(left + 170);
    closable.add(graph);
    render(graph);

    caption("heat grid with legend", left, 80);
    HeatGrid heat = add(new HeatGrid(), left, 90, 248, 50);
    float[] cells = new float[32 * 7];
    for (int index = 0; index < cells.length; index++) {
      int column = index % 32;
      int row = index / 32;
      double distance = Math.hypot(column - 20, (row - 3) * 2.5);
      cells[index] = (column + row) % 11 == 0 ? Float.NaN : (float) Math.max(0, 1 - distance / 18) * 9.8F;
    }
    heat.data(32, 7, cells, 0.0F, 9.8F);
    closable.add(heat);
    render(heat, left + 165, 112);
    steps.add((UiDraw draw, RenderContext context) -> heat.legend(draw, context, left, 144, 248, 12));

    caption("sparkline, share bar, flame rows", left, 162);
    Sparkline spark = add(new Sparkline(), left, 172, 120, 24);
    spark.data(Fixtures.wave(120, 38, 4, 0, 70, 30));
    spark.threshold(50);
    closable.add(spark);
    render(spark);
    ShareBar share = add(new ShareBar(), left, 200, 248, 5);
    share.data(Fixtures.SHARES, Fixtures.SHARES.length);
    render(share);
    FlameRows flame = add(new FlameRows(), left, 210, 248, 40);
    flame.bars(4, new FlameRows.Bars() {
      private final int[] depth = {0, 1, 1, 2};
      private final float[] start = {0, 0, 0.62F, 0};
      private final float[] width = {1, 0.6F, 0.3F, 0.33F};

      @Override
      public int depth(int bar) {
        return depth[bar];
      }

      @Override
      public float start(int bar) {
        return start[bar];
      }

      @Override
      public float width(int bar) {
        return width[bar];
      }

      @Override
      public String label(int bar) {
        return Fixtures.METHODS[bar];
      }

      @Override
      public int rank(int bar) {
        return bar;
      }
    });
    flame.select(1);
    render(flame);

    caption("foot strip", left, 256);
    FootStrip strip = add(new FootStrip(), left, 266, 248, FootStrip.HEIGHT);
    strip.add("Chunk", "12, -4");
    strip.add("Score", "9.80");
    strip.add("Average", "4.10");
    strip.add("Samples", "320");
    strip.add("World", "overworld");
    render(strip);

    caption("skeleton rows, loading sweep", left, 308);
    steps.add((UiDraw draw, RenderContext context) -> {
      Skeleton.sweep(draw, left, 318, 248, context.theme(), now);
      Skeleton.rows(draw, left, 320, 248, 48, Tokens.ROW, context.theme());
    });

    caption("popover, tooltip", left, 372);
    Popover popover = add(new Popover(), left, 382, 140, 50);
    Facts inside = new Facts();
    inside.add("Layout", "Operator");
    inside.add("Widgets", "6");
    popover.content(inside);
    popover.open(left, 382, 140, 2 * Tokens.ROW_FACT + 8, null);
    inside.bounds(left, 386, 140, 2 * Tokens.ROW_FACT);
    render(popover);
    Tooltip tooltip = add(new Tooltip(), left + 40, 414, 0, 0);
    tooltip.show("Ticks spent over the budget in the last minute", left + 40, 414);
    render(tooltip);

    caption("sheet, focus on cancel", left, 446);
    Sheet sheet = add(new Sheet(), left, 456, 248, 96);
    sheet.open("Reset the profiler", "763 samples will be discarded", "Reset", ButtonWeight.DESTRUCTIVE, () -> {
    });
    render(sheet);
  }

  /** Converts a painted gallery to grey so states can be checked apart by shape alone. */
  static int grey(int argb) {
    int r = (argb >>> 16) & 0xFF;
    int g = (argb >>> 8) & 0xFF;
    int b = argb & 0xFF;
    int l = Math.round(0.2126F * r + 0.7152F * g + 0.0722F * b);
    return (argb & 0xFF000000) | (l << 16) | (l << 8) | l;
  }
}
