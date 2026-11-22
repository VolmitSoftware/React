package art.arcane.react.client.hud;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.maps.MapPick;
import art.arcane.react.client.maps.MapPin;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/** Lays out and draws the visible widgets over the game, and owns the client settings file. */
public final class HudRenderer {
  private static final double PIN_INSET = 8.0;
  private final List<HudWidget> widgets = new ArrayList<>();
  private final List<HudWidgetSpec> specs = new ArrayList<>();
  private final List<HudFrame> frames = new ArrayList<>();
  private final List<HudRect> rects = new ArrayList<>();
  private final List<Size> sizes = new ArrayList<>();
  private final List<double[]> shown = new ArrayList<>();
  private final Consumer<ClientLook> lookListener = this::lookChanged;
  private HudData data;
  private LiveHudData live;
  private HudStore store;
  private HudConfig config = HudConfig.defaults();
  private Set<String> subscribed = Set.of();
  private boolean subscriptionDirty = true;
  private boolean visible = true;
  private boolean editing;
  private boolean wantOwners;
  private boolean wantAlerts;
  private boolean alertsInline;
  private Set<String> elsewhere = Set.of();
  private double factor = 1.0;
  private long easedAtMs = Long.MIN_VALUE;
  private int pinned = -1;

  public HudRenderer() {
  }

  /** A renderer over {@code source}, reading and writing {@code settings}; null keeps the file out of it. */
  public HudRenderer(HudData source, HudStore settings) {
    data = source;
    store = settings;
  }

  /** Loads the settings and registers listeners; called once from {@code ReactClient.init}. */
  public void install() {
    if (data == null) {
      live = new LiveHudData(ReactClient.feed());
      live.install();
      data = live;
    }
    if (store == null) {
      store = new HudStore(ReactClient.host().configDirectory(), (String message) -> {
        if (ReactClient.platform() != null) {
          ReactClient.platform().warn(message);
        }
      });
    }
    config = store.load();
    Tokens.look(config.look());
    Motion.reduced(config.reducedMotion());
    Tokens.listen(lookListener);
    ReactClient.onSession((ClientSession session) -> {
      subscriptionDirty = true;
      if (session.state() == ClientSession.State.READY) {
        reportMode(true);
      }
    });
    rebuild();
    reportMode(false);
    MapPin.handler(this::pinMap);
  }

  /**
   * Adds a map widget for {@code pick} to the active layout, at the bottom left with the player's default scale and
   * opacity, and makes the HUD visible so the pin shows.
   */
  public void pinMap(MapPick pick) {
    HudLayout layout = config.activeLayout();
    HudWidgetSpec spec = new HudWidgetSpec(layout.freshKey(HudWidgetType.MAP), HudWidgetType.MAP, pick.rendererId(),
        pick.gridW() + "x" + pick.gridH(), new HudPlacement(HudAnchor.BOTTOM_LEFT, PIN_INSET, -PIN_INSET, 0.0, 0.0,
            config.defaultScale(), config.defaultOpacity(), true));
    applyLayout(layout.added(spec));
    if (!visible) {
      toggle();
    }
  }

  public void tick(long nowMs) {
    if (live != null) {
      live.tick(wantOwners && visible, wantAlerts && visible);
    }
    if (subscriptionDirty) {
      subscriptionDirty = false;
      ReactClient.feed().subscribe(visible ? subscribed : Set.of());
    }
  }

  public void render(UiDraw draw, long nowMs) {
    if (!visible || editing || data == null || !data.live()) {
      return;
    }
    layout(draw, nowMs, false);
    for (int index = 0; index < widgets.size(); index++) {
      if (specs.get(index).placement().visible()) {
        draw(draw, index);
      }
    }
  }

  public boolean visible() {
    return visible;
  }

  public void toggle() {
    visible = !visible;
    subscriptionDirty = true;
    reportMode(false);
  }

  /** True when the HUD is shown and the active layout shows a monitor. */
  public boolean monitorShown() {
    if (!visible) {
      return false;
    }
    for (HudWidgetSpec spec : config.activeLayout().widgets()) {
      if (spec.type() == HudWidgetType.MONITOR && spec.placement().visible()) {
        return true;
      }
    }
    return false;
  }

  /** Tells the server whether the HUD replaces its monitor and whether the HUD's monitor shows. */
  private void reportMode(boolean always) {
    if (ReactClient.platform() != null) {
      ReactClient.hudMode(config.replaceVanilla(), monitorShown(), always);
    }
  }

  /**
   * Shows or hides every monitor widget of the active layout, as the server's monitor command asks. Showing adds one
   * at the top left when the layout has none, shows the HUD, and replaces the action bar monitor.
   */
  public void monitor(boolean show) {
    HudLayout layout = config.activeLayout();
    HudLayout next = layout;
    boolean found = false;
    for (HudWidgetSpec spec : layout.widgets()) {
      if (spec.type() == HudWidgetType.MONITOR) {
        found = true;
        if (spec.placement().visible() != show) {
          next = next.replaced(spec.placed(spec.placement().shown(show)));
        }
      }
    }
    if (!found && show) {
      next = next.added(new HudWidgetSpec(next.freshKey(HudWidgetType.MONITOR), HudWidgetType.MONITOR, "", "",
          new HudPlacement(HudAnchor.TOP_LEFT, 6, 6, 0, 0, config.defaultScale(), config.defaultOpacity(), true)));
    }
    if (show && !visible) {
      toggle();
    }
    HudConfig updated = next == layout ? config : config.withLayout(next).withActive(next.name());
    if (show && !updated.replaceVanilla()) {
      updated = updated.withReplaceVanilla(true);
    }
    if (updated != config) {
      apply(updated);
    }
  }

  public void openEditor() {
    ReactClient.host().open(new HudEditScreen(this));
  }

  public HudConfig config() {
    return config;
  }

  public HudData data() {
    return data;
  }

  /** The stream period the player chose, for the {@code Subscribe} frame. */
  public int periodMs() {
    return config.hudPeriodMs();
  }

  /** Every sampler the visible widgets need. */
  public Set<String> subscription() {
    return subscribed;
  }

  /** Swaps in {@code next}, applies its look and motion settings, and saves it. */
  public void apply(HudConfig next) {
    HudConfig previous = config;
    config = Objects.requireNonNull(next, "config");
    if (!next.look().equals(Tokens.current())) {
      Tokens.look(next.look());
    }
    Motion.reduced(next.reducedMotion());
    reportMode(false);
    if (next.hudPeriodMs() != previous.hudPeriodMs()) {
      subscriptionDirty = true;
    }
    rebuild();
    if (store != null) {
      store.save(next);
    }
  }

  /** Shows {@code layout} as the active one without saving, while a drag is in progress. */
  void preview(HudLayout layout) {
    config = config.withLayout(layout).withActive(layout.name());
    rebuild();
  }

  /** Replaces the active layout and saves. */
  public void applyLayout(HudLayout layout) {
    apply(config.withLayout(layout).withActive(layout.name()));
  }

  void editing(boolean value) {
    editing = value;
    if (live != null && value) {
      live.wantPickers();
    }
  }

  void wantPickers() {
    if (live != null) {
      live.wantPickers();
    }
  }

  int count() {
    return widgets.size();
  }

  HudWidgetSpec spec(int index) {
    return specs.get(index);
  }

  HudWidget widget(int index) {
    return widgets.get(index);
  }

  HudRect rect(int index) {
    return rects.get(index);
  }

  /** GUI units per layout unit at the last layout. */
  double factor() {
    return factor;
  }

  /**
   * Measures and places every widget for a {@code draw.width()} by {@code draw.height()} screen. Monitors go first: a
   * monitor in its row form carries the alerts, which the alerts widget then leaves to it. While editing, drawn
   * positions approach the placed ones with time constant {@link Tokens#APPROACH_MS}, so a re-anchor, undo or nudge
   * settles instead of jumping.
   */
  void layout(UiDraw draw, long nowMs, boolean edit) {
    int screenW = draw.width();
    int screenH = draw.height();
    factor = HudGeometry.factor(screenW, screenH);
    alertsInline = false;
    for (int pass = 0; pass < 2; pass++) {
      for (int index = 0; index < widgets.size(); index++) {
        HudWidgetSpec spec = specs.get(index);
        boolean monitor = spec.type() == HudWidgetType.MONITOR;
        if (monitor != (pass == 0)) {
          continue;
        }
        place(draw, index, nowMs, edit, screenW, screenH);
        Size size = sizes.get(index);
        if (monitor && spec.placement().visible() && size.width > 0
            && MonitorWidget.form(size.width, size.height) == MonitorWidget.Form.ROW) {
          alertsInline = true;
        }
      }
    }
    ease(nowMs, edit);
  }

  private void place(UiDraw draw, int index, long nowMs, boolean edit, int screenW, int screenH) {
    HudWidgetSpec spec = specs.get(index);
    HudPlacement placement = spec.placement();
    double units = factor * placement.scale();
    HudFrame frame = frames.get(index);
    frame.set(nowMs, data, placement, draw.guiScale() * units, edit);
    frame.box(local(placement.width(), units), local(placement.height(), units),
        Math.max(1, (int) Math.floor(screenW / units)), Math.max(1, (int) Math.floor(screenH / units)));
    frame.alertsInline(alertsInline);
    frame.elsewhere(elsewhere);
    Size size = sizes.get(index);
    widgets.get(index).measure(draw, frame, size);
    HudGeometry.place(placement, (int) Math.round(size.width * units), (int) Math.round(size.height * units),
        factor, screenW, screenH, rects.get(index));
  }

  private void ease(long nowMs, boolean edit) {
    long elapsed = easedAtMs == Long.MIN_VALUE ? Long.MAX_VALUE : Math.max(0L, nowMs - easedAtMs);
    easedAtMs = nowMs;
    double keep = !edit || Motion.reduced() || elapsed == Long.MAX_VALUE ? 0.0
        : Math.exp(-elapsed / (double) Tokens.APPROACH_MS);
    for (int index = 0; index < rects.size(); index++) {
      HudRect target = rects.get(index);
      double[] at = shown.get(index);
      if (Double.isNaN(at[0]) || index == pinned) {
        at[0] = target.x;
        at[1] = target.y;
        continue;
      }
      at[0] = target.x + (at[0] - target.x) * keep;
      at[1] = target.y + (at[1] - target.y) * keep;
      if (Math.abs(at[0] - target.x) < 0.25 && Math.abs(at[1] - target.y) < 0.25) {
        at[0] = target.x;
        at[1] = target.y;
      }
    }
  }

  /** Widget {@code index} follows the pointer exactly while it is dragged; -1 lets every widget ease. */
  void pin(int index) {
    pinned = index;
  }

  /** Where widget {@code index} is drawn this frame, which trails its placed rectangle while it settles. */
  HudRect shown(int index, HudRect out) {
    HudRect target = rects.get(index);
    double[] at = shown.get(index);
    return out.set((int) Math.round(at[0]), (int) Math.round(at[1]), target.w, target.h);
  }

  /** A box side in widget units; 0 stays 0. */
  private int local(double layoutUnits, double units) {
    return layoutUnits > 0.0 ? Math.max(1, (int) Math.round(layoutUnits * factor / units)) : 0;
  }

  /** Draws widget {@code index} at its laid-out rectangle. */
  void draw(UiDraw draw, int index) {
    Size size = sizes.get(index);
    if (size.width <= 0 || size.height <= 0) {
      return;
    }
    double[] at = shown.get(index);
    draw.pushPose();
    draw.translate((int) Math.round(at[0]), (int) Math.round(at[1]));
    draw.scale((float) (factor * specs.get(index).placement().scale()));
    widgets.get(index).render(draw, frames.get(index), size);
    draw.popPose();
  }

  /** Closes every widget; the renderer is not drawn again until the next {@link #install()} or apply. */
  public void close() {
    for (HudWidget widget : widgets) {
      widget.close();
    }
    widgets.clear();
    specs.clear();
    Tokens.unlisten(lookListener);
  }

  private void lookChanged(ClientLook look) {
    if (!look.equals(config.look())) {
      apply(config.withLook(look));
    } else {
      updateFlags();
    }
  }

  /** Re-creates the widgets whose spec changed beyond placement and drops the ones that left the layout. */
  private void rebuild() {
    HudLayout layout = config.activeLayout();
    List<HudWidget> nextWidgets = new ArrayList<>();
    for (HudWidgetSpec spec : layout.widgets()) {
      HudWidget reuse = null;
      for (int index = 0; index < specs.size(); index++) {
        HudWidgetSpec old = specs.get(index);
        if (old != null && old.key().equals(spec.key()) && old.type() == spec.type() && old.source().equals(spec.source())
            && old.variant().equals(spec.variant())) {
          reuse = widgets.get(index);
          specs.set(index, null);
          break;
        }
      }
      nextWidgets.add(reuse == null ? spec.type().create(spec) : reuse);
    }
    for (int index = 0; index < specs.size(); index++) {
      if (specs.get(index) != null) {
        widgets.get(index).close();
      }
    }
    widgets.clear();
    widgets.addAll(nextWidgets);
    specs.clear();
    specs.addAll(layout.widgets());
    while (frames.size() < widgets.size()) {
      frames.add(new HudFrame());
      rects.add(new HudRect());
      sizes.add(new Size());
      shown.add(new double[] {Double.NaN, Double.NaN});
    }
    while (frames.size() > widgets.size()) {
      frames.remove(frames.size() - 1);
      rects.remove(rects.size() - 1);
      sizes.remove(sizes.size() - 1);
      shown.remove(shown.size() - 1);
    }
    updateFlags();
    Set<String> next = new LinkedHashSet<>();
    for (int index = 0; index < widgets.size(); index++) {
      if (specs.get(index).placement().visible()) {
        next.addAll(widgets.get(index).samplers());
      }
    }
    next = Set.copyOf(next);
    if (!next.equals(subscribed)) {
      subscribed = next;
      subscriptionDirty = true;
    }
  }

  /** What the visible widgets need fetched, and which samplers the graphs and gauges show for the monitor to skip. */
  private void updateFlags() {
    wantOwners = false;
    wantAlerts = false;
    Set<String> sources = new LinkedHashSet<>();
    for (HudWidgetSpec spec : specs) {
      if (!spec.placement().visible()) {
        continue;
      }
      wantOwners |= spec.type() == HudWidgetType.OWNERS;
      wantAlerts |= spec.type() == HudWidgetType.ALERTS || spec.type() == HudWidgetType.MONITOR;
      if ((spec.type() == HudWidgetType.GRAPH || spec.type() == HudWidgetType.GAUGE) && !spec.source().isEmpty()) {
        sources.add(spec.source());
      }
    }
    if (!sources.equals(elsewhere)) {
      elsewhere = Set.copyOf(sources);
    }
  }
}
