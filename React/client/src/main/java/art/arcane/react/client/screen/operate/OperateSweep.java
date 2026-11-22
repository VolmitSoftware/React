package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.api.web.dto.ControlItemDto;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Scripted QA pass over the operate tabs: every feature and tweak is switched off and on, every knob and every global
 * config value is changed and restored, one preset is applied and undone, and every action runs with its defaults; or
 * the Profiler tab's start and stop buttons are clicked for a number of runs. All
 * input goes through the tabs' own hit codes, keys and typing, so requests leave through the same apply path a click
 * takes; each change is then read back with a fresh GET. Runs on its own thread and hands UI work to the client thread
 * through {@link #pump()}.
 */
public final class OperateSweep {
  /** The surface the sweep drives: opens tabs by id and takes the input a player would give. */
  public interface Console {
    void open(String tabId, String argument);

    ConsoleTab selected();

    boolean key(UiKeyEvent event);

    boolean mouse(UiMouseEvent event);

    boolean character(int codePoint, int modifiers);
  }

  static final String PRESET = "high";
  private static final long STEP_MS = 20_000L;
  private static final long ACTION_MS = 120_000L;
  private static final long POLL_MS = 25L;
  private static final double TOLERANCE = 1.0E-5;

  private final Console console;
  private final Consumer<String> log;
  private final int profilerRuns;
  private final String pose;
  private final Queue<FutureTask<?>> calls = new ConcurrentLinkedQueue<>();
  private volatile boolean done;
  private int passed;
  private int failed;
  private int skipped;

  private OperateSweep(Console console, Consumer<String> log, int profilerRuns, String pose) {
    this.console = console;
    this.log = log;
    this.profilerRuns = profilerRuns;
    this.pose = pose;
  }

  /** Every toggle, knob, config value, one preset and every action. */
  public static OperateSweep controls(Console console, Consumer<String> log) {
    return new OperateSweep(console, log, 0, null);
  }

  /**
   * Leaves the {@code controls} or {@code config} tab mid-edit, a switch flipped and a number being typed, without
   * applying; any other id reverts both.
   */
  public static OperateSweep pose(Console console, Consumer<String> log, String tab) {
    return new OperateSweep(console, log, 0, tab);
  }

  /** {@code runs} start and stop cycles, clicking the Profiler tab's own buttons. */
  public static OperateSweep profiler(Console console, Consumer<String> log, int runs) {
    return new OperateSweep(console, log, runs, null);
  }

  public void start() {
    Thread thread = new Thread(this::run, "React QA sweep");
    thread.setDaemon(true);
    thread.start();
  }

  public boolean done() {
    return done;
  }

  /** Runs the UI work the sweep queued; call it from the client thread every tick. */
  public void pump() {
    FutureTask<?> call;
    while ((call = calls.poll()) != null) {
      call.run();
    }
  }

  private void run() {
    try {
      if (profilerRuns > 0) {
        profiler();
        return;
      }
      if (pose != null) {
        pose();
        return;
      }
      controls(ControlsTab.Section.FEATURES);
      controls(ControlsTab.Section.TWEAKS);
      config();
      preset();
      actions();
    } catch (RuntimeException failure) {
      fail("sweep aborted: " + failure);
    } finally {
      String mode = pose != null ? "pose " + pose : profilerRuns > 0 ? "profiler" : "sweep";
      log.accept(mode + " total=" + (passed + failed + skipped) + " pass="
          + passed + " fail=" + failed + " skip=" + skipped);
      done = true;
    }
  }

  private void controls(ControlsTab.Section section) {
    ControlsTab tab = show(ControlsTab.class, "controls");
    clientRun(() -> tab.act(ControlsTab.SECTION, section.ordinal()));
    ControlItemDto[] items = until(section.id + " list", () -> tab.listed(section));
    for (ControlItemDto item : items) {
      String path = section.path + "/" + encode(item.id);
      String label = section.id + "/" + item.id;
      toggleTwice(tab, section, item, path, label);
      knobs(tab, section, item.id, path, label);
    }
  }

  private void toggleTwice(ControlsTab tab, ControlsTab.Section section, ControlItemDto item, String path,
                           String label) {
    boolean original = item.enabled;
    StringBuilder trail = new StringBuilder().append(original);
    for (boolean target : new boolean[]{!original, original}) {
      if (!flip(tab, section, item.id, target)) {
        fail(label + " enabled " + trail + "->" + target + " not applied: " + read(path).path("data").path("enabled"));
        return;
      }
      boolean read = read(path).path("data").path("enabled").asBoolean(!target);
      trail.append("->").append(read);
      if (read != target) {
        fail(label + " enabled " + trail + " expected " + target);
        return;
      }
    }
    pass(label + " enabled " + trail);
  }

  /** Clicks the row switch of {@code id} until the list shows {@code target}; false when the server refused. */
  private boolean flip(ControlsTab tab, ControlsTab.Section section, String id, boolean target) {
    until("idle", () -> tab.idle() ? Boolean.TRUE : null);
    clientRun(() -> tab.act(ControlsTab.TOGGLE, index(tab.listed(section), id)));
    until("toggle " + id, () -> tab.idle() ? Boolean.TRUE : null);
    return poll(() -> {
      ControlItemDto now = find(tab.listed(section), id);
      return now != null && now.enabled == target;
    }, STEP_MS);
  }

  private void knobs(ControlsTab tab, ControlsTab.Section section, String id, String path, String label) {
    clientRun(() -> tab.act(ControlsTab.SELECT, index(tab.listed(section), id)));
    until("form " + id, () -> id.equals(tab.formId()) ? Boolean.TRUE : null);
    Form form = client(tab::form);
    Map<String, JsonNode> knobs = byKey(read(path).path("data").path("knobs"), "key");
    if (form.size() != knobs.size()) {
      fail(label + " editor shows " + form.size() + " knobs, server lists " + knobs.size());
    }
    Plan plan = plan(form, label + " knob ");
    if (plan.targets.isEmpty()) {
      return;
    }
    cycle(tab, form, plan, () -> {
      clientRun(() -> tab.act(ControlsTab.APPLY, 0));
      until("apply " + id, () -> tab.idle() ? Boolean.TRUE : null);
      return byKey(read(path).path("data").path("knobs"), "key");
    }, label + " knob ");
  }

  /**
   * Applies the plan's targets, reads them back, restores the originals and reads again. A number the server kept at
   * its original, as a clamp at a bound does, is tried once more in the other direction.
   */
  private void cycle(ConsoleTab tab, Form form, Plan plan, Supplier<Map<String, JsonNode>> applyAndRead,
                     String prefix) {
    edit(tab, form, plan.targets);
    Map<String, JsonNode> changed = applyAndRead.get();
    Map<String, String> retries = new LinkedHashMap<>();
    for (Map.Entry<String, String> entry : plan.targets.entrySet()) {
      FormField field = client(() -> form.field(fieldIndex(form, entry.getKey())));
      String read = text(field, changed.get(entry.getKey()) == null ? null : changed.get(entry.getKey()).get("value"));
      String other = otherWay(field.kind(), plan.originals.get(entry.getKey()));
      if (other != null && same(field.kind(), read, plan.originals.get(entry.getKey()))) {
        retries.put(entry.getKey(), other);
      }
    }
    if (!retries.isEmpty()) {
      plan.targets.putAll(retries);
      edit(tab, form, retries);
      changed.putAll(applyAndRead.get());
    }
    edit(tab, form, plan.originals);
    Map<String, JsonNode> restored = applyAndRead.get();
    report(form, plan, changed, restored, prefix);
  }

  /** The opposite step to {@link #changed}: one lower for an integer, double for a decimal. */
  private static String otherWay(FormField.Kind kind, String original) {
    if (original == null || original.isBlank()) {
      return null;
    }
    if (kind == FormField.Kind.INT) {
      return Long.toString(Long.parseLong(original.trim()) - 1L);
    }
    if (kind == FormField.Kind.DOUBLE) {
      double value = Double.parseDouble(original.trim());
      return value == 0.0D ? null : FormField.text(FormField.Kind.DOUBLE, value * 2.0D);
    }
    return null;
  }

  private void config() {
    ConfigTab tab = show(ConfigTab.class, "config");
    JsonNode sections = read(Bodies.CONFIG).path("data").path("sections");
    for (int index = 0; index < sections.size(); index++) {
      JsonNode section = sections.get(index);
      String name = section.path("name").asText();
      JsonNode nodes = section.path("nodes");
      int selected = index;
      clientRun(() -> tab.act(ConfigTab.SECTION, selected));
      String firstKey = nodes.size() == 0 ? null : nodes.get(0).path("key").asText();
      until("config section " + name, () -> {
        Form shown = tab.form();
        return shown.size() == nodes.size() && (firstKey == null || shown.field(0).key().equals(firstKey))
            ? Boolean.TRUE : null;
      });
      Form form = client(tab::form);
      Plan plan = plan(form, "config ");
      if (plan.targets.isEmpty()) {
        continue;
      }
      cycle(tab, form, plan, () -> {
        clientRun(() -> tab.act(ConfigTab.APPLY, 0));
        until("apply " + name, () -> tab.idle() ? Boolean.TRUE : null);
        return configNodes(read(Bodies.CONFIG));
      }, "config ");
    }
  }

  private void preset() {
    Snapshot before = snapshot();
    ConfigTab config = show(ConfigTab.class, "config");
    int presetIndex = java.util.Arrays.asList(ConfigTab.PRESETS).indexOf(PRESET);
    clientRun(() -> config.act(ConfigTab.PRESET, presetIndex));
    clientRun(() -> console.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0)));
    until("preset " + PRESET, () -> config.idle() ? Boolean.TRUE : null);
    Snapshot applied = snapshot();
    List<Difference> changes = before.differences(applied);
    if (changes.isEmpty()) {
      fail("preset " + PRESET + " changed nothing");
      return;
    }
    for (Difference change : changes) {
      restore(change);
    }
    List<Difference> residual = before.differences(snapshot());
    if (residual.isEmpty()) {
      pass("preset " + PRESET + " changed " + changes.size() + " values " + summary(changes)
          + "; all restored");
    } else {
      fail("preset " + PRESET + " changed " + changes.size() + ", left " + residual.size() + " unrestored "
          + summary(residual));
    }
  }

  private void restore(Difference change) {
    if (change.section == null) {
      ConfigTab tab = show(ConfigTab.class, "config");
      JsonNode sections = read(Bodies.CONFIG).path("data").path("sections");
      for (int index = 0; index < sections.size(); index++) {
        if (!byKey(sections.get(index).path("nodes"), "key").containsKey(change.key)) {
          continue;
        }
        int selected = index;
        clientRun(() -> tab.act(ConfigTab.SECTION, selected));
        until("config field " + change.key, () -> fieldIndex(tab.form(), change.key) >= 0 ? Boolean.TRUE : null);
        Form form = client(tab::form);
        edit(tab, form, Map.of(change.key, text(form.field(fieldIndex(form, change.key)), change.before)));
        clientRun(() -> tab.act(ConfigTab.APPLY, 0));
        until("restore " + change.key, () -> tab.idle() ? Boolean.TRUE : null);
        return;
      }
      return;
    }
    ControlsTab tab = show(ControlsTab.class, "controls");
    clientRun(() -> tab.act(ControlsTab.SECTION, change.section.ordinal()));
    until(change.section.id + " list", () -> tab.listed(change.section));
    if (change.key == null) {
      flip(tab, change.section, change.id, change.before.asBoolean());
      return;
    }
    clientRun(() -> tab.act(ControlsTab.SELECT, index(tab.listed(change.section), change.id)));
    until("form " + change.id, () -> change.id.equals(tab.formId()) ? Boolean.TRUE : null);
    Form form = client(tab::form);
    int field = fieldIndex(form, change.key);
    if (field < 0) {
      return;
    }
    edit(tab, form, Map.of(change.key, text(form.field(field), change.before)));
    clientRun(() -> tab.act(ControlsTab.APPLY, 0));
    until("restore " + change.id, () -> tab.idle() ? Boolean.TRUE : null);
  }

  private void actions() {
    ControlsTab tab = show(ControlsTab.class, "controls");
    clientRun(() -> tab.act(ControlsTab.SECTION, ControlsTab.Section.ACTIONS.ordinal()));
    ActionDescriptorDto[] actions = until("actions list", tab::listedActions);
    for (int index = 0; index < actions.length; index++) {
      ActionDescriptorDto action = actions[index];
      int selected = index;
      clientRun(() -> tab.act(ControlsTab.SELECT, selected));
      until("action form " + action.id, () -> action.id.equals(tab.formId()) ? Boolean.TRUE : null);
      String values = client(() -> tab.form().valid() ? tab.form().values().toString() : null);
      if (values == null) {
        skip("action " + action.id + ": no default for required " + client(() -> invalid(tab.form())));
        continue;
      }
      clientRun(() -> tab.act(ControlsTab.RUN, 0));
      if (action.destructive) {
        clientRun(() -> console.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0)));
      }
      until("run " + action.id, () -> tab.idle() ? Boolean.TRUE : null);
      if (!client(tab::ticketQueued)) {
        fail("action " + action.id + " params=" + values + " was not queued: " + client(tab::notice));
        continue;
      }
      boolean finished = poll(() -> client(() -> tab.ticket() != null && tab.ticket().finished()), ACTION_MS);
      Bodies.TicketView ticket = client(tab::ticket);
      String outcome = ticket == null ? "no ticket" : ticket.state() + " " + ticket.message();
      if (finished && !ticket.failed()) {
        pass("action " + action.id + (action.destructive ? " (destructive, confirmed)" : "") + " params=" + values
            + " -> " + outcome);
      } else {
        fail("action " + action.id + " params=" + values + " -> " + (finished ? outcome : "timed out: " + outcome));
      }
    }
  }

  private void profiler() {
    ProfilerTab tab = show(ProfilerTab.class, "profiler");
    if (read(Bodies.PROFILER).path("data").path("running").asBoolean()) {
      click(tab, ProfilerTab.STOP);
      poll(() -> !read(Bodies.PROFILER).path("data").path("running").asBoolean(), STEP_MS);
    }
    for (int run = 1; run <= profilerRuns; run++) {
      click(tab, ProfilerTab.START);
      boolean started = poll(() -> read(Bodies.PROFILER).path("data").path("running").asBoolean(), STEP_MS);
      poll(() -> read(Bodies.PROFILER).path("data").path("samples").asLong() >= 50L, STEP_MS);
      long running = read(Bodies.PROFILER).path("data").path("samples").asLong();
      click(tab, ProfilerTab.STOP);
      boolean stopped = poll(() -> !read(Bodies.PROFILER).path("data").path("running").asBoolean(), STEP_MS);
      JsonNode state = read(Bodies.PROFILER).path("data");
      String line = "profiler run " + run + ": start -> running=" + started + " samples=" + running + " -> stop -> running="
          + state.path("running").asBoolean() + " samples=" + state.path("samples").asLong() + " duration="
          + state.path("durationMs").asLong() + "ms";
      if (started && stopped && state.path("samples").asLong() > 0L) {
        pass(line);
      } else {
        fail(line);
      }
    }
  }

  private void pose() {
    if ("controls".equals(pose)) {
      ControlsTab tab = show(ControlsTab.class, "controls");
      clientRun(() -> tab.act(ControlsTab.SECTION, ControlsTab.Section.FEATURES.ordinal()));
      ControlItemDto[] items = until("features list", () -> tab.listed(ControlsTab.Section.FEATURES));
      for (int index = 0; index < items.length; index++) {
        if (items[index].knobs != null && items[index].knobs.length >= 4) {
          int row = index;
          clientRun(() -> tab.act(ControlsTab.SELECT, row));
          until("form", () -> items[row].id.equals(tab.formId()) ? Boolean.TRUE : null);
          posed(tab, client(tab::form));
          pass("posed controls on " + items[row].id);
          return;
        }
      }
      fail("no feature with four knobs to pose");
    } else if ("config".equals(pose)) {
      ConfigTab tab = show(ConfigTab.class, "config");
      clientRun(() -> tab.act(ConfigTab.SECTION, 1));
      until("config section", () -> tab.form().size() > 0 ? Boolean.TRUE : null);
      posed(tab, client(tab::form));
      pass("posed config");
    } else {
      ConfigTab config = show(ConfigTab.class, "config");
      clientRun(() -> config.act(ConfigTab.REVERT, 0));
      ControlsTab controls = show(ControlsTab.class, "controls");
      clientRun(() -> controls.act(ControlsTab.REVERT, 0));
      pass("reverted both tabs");
    }
  }

  /** Flips the first switch, steps the first enum, and leaves the first number focused with a new value typed. */
  private void posed(ConsoleTab tab, Form form) {
    clientRun(() -> {
      boolean flipped = false;
      boolean stepped = false;
      for (int index = 0; index < form.size(); index++) {
        FormField field = form.field(index);
        if (!flipped && field.kind() == FormField.Kind.BOOL) {
          act(tab, FormView.TOGGLE, index);
          flipped = true;
        } else if (!stepped && field.kind() == FormField.Kind.ENUM) {
          act(tab, FormView.NEXT, index);
          stepped = true;
        }
      }
      for (int index = 0; index < form.size(); index++) {
        FormField field = form.field(index);
        if (field.kind() == FormField.Kind.INT || field.kind() == FormField.Kind.DOUBLE) {
          String target = changed(field);
          act(tab, FormView.FOCUS, index);
          while (!field.draft().isEmpty()) {
            console.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.BACKSPACE, 0, 0));
          }
          target.codePoints().forEach((int codePoint) -> console.character(codePoint, 0));
          return;
        }
      }
    });
  }

  /** Waits for the button with {@code code} to be drawn enabled, then clicks its centre through the console. */
  private void click(ProfilerTab tab, int code) {
    until("button " + code, () -> {
      Hits hits = tab.hits();
      int hit = hits.indexOf(code, 0);
      if (hit == Hits.NONE) {
        return null;
      }
      double x = hits.centerX(hit);
      double y = hits.centerY(hit);
      console.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
      console.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, UiKeys.MOUSE_LEFT, 0));
      return Boolean.TRUE;
    });
  }

  private static String invalid(Form form) {
    StringBuilder keys = new StringBuilder();
    for (FormField field : form.fields()) {
      if (!field.valid()) {
        keys.append(keys.length() == 0 ? "" : ", ").append(field.key()).append(':').append(field.kind());
      }
    }
    return keys.toString();
  }

  /** Picks a changed value for every editable field; the originals undo it. */
  private Plan plan(Form form, String prefix) {
    Plan plan = new Plan();
    for (FormField field : client(form::fields)) {
      String target = changed(field);
      if (target == null) {
        skip(prefix + field.key() + " " + field.kind() + " has no other value to try");
        continue;
      }
      plan.targets.put(field.key(), target);
      plan.originals.put(field.key(), field.draft());
    }
    return plan;
  }

  private static String changed(FormField field) {
    String draft = field.draft();
    switch (field.kind()) {
      case BOOL:
        return "true".equals(draft) ? "false" : "true";
      case ENUM: {
        String[] options = field.options();
        if (options.length < 2) {
          return null;
        }
        int at = java.util.Arrays.asList(options).indexOf(draft);
        return options[Math.floorMod(at + 1, options.length)];
      }
      case INT: {
        long value = draft.isBlank() ? 0L : Long.parseLong(draft.trim());
        return Long.toString(value + 1L);
      }
      case DOUBLE: {
        double value = draft.isBlank() ? 0.0D : Double.parseDouble(draft.trim());
        return FormField.text(FormField.Kind.DOUBLE, value == 0.0D ? 0.5D : value / 2.0D);
      }
      case STRING:
        return draft + "q";
      default:
        return null;
    }
  }

  /** Sets each field to its target through the editor's own controls: switch, stepper or typing. */
  private void edit(ConsoleTab tab, Form form, Map<String, String> targets) {
    client(() -> {
      for (Map.Entry<String, String> entry : targets.entrySet()) {
        int index = fieldIndex(form, entry.getKey());
        FormField field = form.field(index);
        String target = entry.getValue();
        switch (field.kind()) {
          case BOOL:
            if (!field.draft().equals(target)) {
              act(tab, FormView.TOGGLE, index);
            }
            break;
          case ENUM:
            for (int step = 0; step < field.options().length && !field.draft().equals(target); step++) {
              act(tab, FormView.NEXT, index);
            }
            break;
          default:
            act(tab, FormView.FOCUS, index);
            while (!field.draft().isEmpty()) {
              console.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.BACKSPACE, 0, 0));
            }
            target.codePoints().forEach((int codePoint) -> console.character(codePoint, 0));
            console.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0));
            break;
        }
      }
      return null;
    });
  }

  private static void act(ConsoleTab tab, int code, int arg) {
    if (tab instanceof ControlsTab) {
      ((ControlsTab) tab).act(code, arg);
    } else {
      ((ConfigTab) tab).act(code, arg);
    }
  }

  private void report(Form form, Plan plan, Map<String, JsonNode> changed, Map<String, JsonNode> restored,
                      String prefix) {
    for (Map.Entry<String, String> entry : plan.targets.entrySet()) {
      String key = entry.getKey();
      FormField field = client(() -> form.field(fieldIndex(form, key)));
      String original = plan.originals.get(key);
      String readChanged = text(field, changed.get(key) == null ? null : changed.get(key).get("value"));
      String readRestored = text(field, restored.get(key) == null ? null : restored.get(key).get("value"));
      String line = prefix + key + " " + field.kind().name().toLowerCase(java.util.Locale.ROOT) + " " + original
          + " -> " + entry.getValue() + " (read " + readChanged + ") -> " + original + " (read " + readRestored + ")";
      if (same(field.kind(), readChanged, entry.getValue()) && same(field.kind(), readRestored, original)) {
        pass(line);
      } else {
        fail(line);
      }
    }
  }

  private static boolean same(FormField.Kind kind, String read, String expected) {
    if (read == null || expected == null) {
      return read == null && expected == null;
    }
    if (kind == FormField.Kind.DOUBLE) {
      try {
        double a = Double.parseDouble(read);
        double b = Double.parseDouble(expected);
        return Math.abs(a - b) <= TOLERANCE * Math.max(1.0D, Math.abs(b));
      } catch (NumberFormatException invalid) {
        return false;
      }
    }
    return read.equals(expected);
  }

  private static String text(FormField field, JsonNode value) {
    if (value == null || value.isNull() || value.isMissingNode()) {
      return field.kind() == FormField.Kind.STRING ? null : "";
    }
    Object plain = value.isNumber() ? value.numberValue() : value.isBoolean() ? (Object) value.booleanValue()
        : value.asText();
    return FormField.text(field.kind(), plain);
  }

  private static int fieldIndex(Form form, String key) {
    for (int index = 0; index < form.size(); index++) {
      if (form.field(index).key().equals(key)) {
        return index;
      }
    }
    return -1;
  }

  private Snapshot snapshot() {
    Snapshot snapshot = new Snapshot();
    for (ControlsTab.Section section : new ControlsTab.Section[]{ControlsTab.Section.FEATURES,
        ControlsTab.Section.TWEAKS}) {
      for (JsonNode item : read(section.path).path("data")) {
        String id = item.path("id").asText();
        snapshot.values.put(new Difference(section, id, null, null).name(), item.path("enabled"));
        for (JsonNode knob : item.path("knobs")) {
          snapshot.values.put(new Difference(section, id, knob.path("key").asText(), null).name(), knob.path("value"));
        }
      }
    }
    for (Map.Entry<String, JsonNode> node : configNodes(read(Bodies.CONFIG)).entrySet()) {
      snapshot.values.put(new Difference(null, null, node.getKey(), null).name(), node.getValue().path("value"));
    }
    return snapshot;
  }

  private static Map<String, JsonNode> configNodes(JsonNode config) {
    Map<String, JsonNode> nodes = new LinkedHashMap<>();
    for (JsonNode section : config.path("data").path("sections")) {
      nodes.putAll(byKey(section.path("nodes"), "key"));
    }
    return nodes;
  }

  private static Map<String, JsonNode> byKey(JsonNode array, String field) {
    Map<String, JsonNode> out = new LinkedHashMap<>();
    for (JsonNode node : array) {
      out.put(node.path(field).asText(), node);
    }
    return out;
  }

  private static String summary(List<Difference> changes) {
    StringBuilder text = new StringBuilder("[");
    for (int index = 0; index < changes.size() && index < 8; index++) {
      text.append(index == 0 ? "" : ", ").append(changes.get(index).name());
    }
    return text.append(changes.size() > 8 ? ", ...]" : "]").toString();
  }

  /** A fresh GET of {@code path}, decoded as JSON; a failed read is an empty node. */
  private JsonNode read(String path) {
    ApiHandle<JsonNode> handle = client(() -> ReactClient.api().send(RequestMethod.GET, path, null, JsonNode.class));
    until("GET " + path, () -> handle.state() == ApiHandle.State.READY || handle.state() == ApiHandle.State.ERROR
        ? Boolean.TRUE : null);
    JsonNode value = client(handle::value);
    return value == null ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : value;
  }

  private <T extends ConsoleTab> T show(Class<T> type, String id) {
    return client(() -> {
      console.open(id, null);
      ConsoleTab selected = console.selected();
      if (!type.isInstance(selected)) {
        throw new IllegalStateException("tab " + id + " is not open");
      }
      return type.cast(selected);
    });
  }

  private static ControlItemDto find(ControlItemDto[] items, String id) {
    if (items != null) {
      for (ControlItemDto item : items) {
        if (item.id.equals(id)) {
          return item;
        }
      }
    }
    return null;
  }

  private static int index(ControlItemDto[] items, String id) {
    for (int index = 0; items != null && index < items.length; index++) {
      if (items[index].id.equals(id)) {
        return index;
      }
    }
    return -1;
  }

  private static String encode(String id) {
    return URLEncoder.encode(id, StandardCharsets.UTF_8);
  }

  /** Waits for {@code probe}, evaluated on the client thread, to answer non-null. */
  private <T> T until(String what, Supplier<T> probe) {
    long deadline = System.currentTimeMillis() + STEP_MS;
    while (true) {
      T value = client(probe);
      if (value != null) {
        return value;
      }
      if (System.currentTimeMillis() >= deadline) {
        throw new IllegalStateException(what + " timed out");
      }
      pause();
    }
  }

  private boolean poll(BooleanSupplier condition, long timeoutMs) {
    long deadline = System.currentTimeMillis() + timeoutMs;
    while (!condition.getAsBoolean()) {
      if (System.currentTimeMillis() >= deadline) {
        return false;
      }
      pause();
    }
    return true;
  }

  private <T> T client(Supplier<T> work) {
    FutureTask<T> task = new FutureTask<>(work::get);
    calls.add(task);
    try {
      return task.get();
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("interrupted");
    } catch (ExecutionException failure) {
      throw new IllegalStateException(failure.getCause().toString(), failure.getCause());
    }
  }

  private void clientRun(Runnable work) {
    client(() -> {
      work.run();
      return null;
    });
  }

  private static void pause() {
    try {
      Thread.sleep(POLL_MS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  private void pass(String line) {
    passed++;
    log.accept("PASS " + line);
  }

  private void fail(String line) {
    failed++;
    log.accept("FAIL " + line);
  }

  private void skip(String line) {
    skipped++;
    log.accept("SKIP " + line);
  }

  private static final class Plan {
    final Map<String, String> targets = new LinkedHashMap<>();
    final Map<String, String> originals = new LinkedHashMap<>();
  }

  /** One value that differs between two snapshots: an item's switch (no key), a knob, or a config node (no section). */
  private static final class Difference {
    final ControlsTab.Section section;
    final String id;
    final String key;
    final JsonNode before;

    Difference(ControlsTab.Section section, String id, String key, JsonNode before) {
      this.section = section;
      this.id = id;
      this.key = key;
      this.before = before;
    }

    String name() {
      return section == null ? key : section.id + "/" + id + (key == null ? "" : "." + key);
    }
  }

  private static final class Snapshot {
    final Map<String, JsonNode> values = new LinkedHashMap<>();

    List<Difference> differences(Snapshot other) {
      List<Difference> out = new ArrayList<>();
      for (Map.Entry<String, JsonNode> entry : values.entrySet()) {
        JsonNode now = other.values.get(entry.getKey());
        if (now != null && !now.equals(entry.getValue())) {
          out.add(parse(entry.getKey(), entry.getValue()));
        }
      }
      return out;
    }

    private static Difference parse(String name, JsonNode before) {
      for (ControlsTab.Section section : ControlsTab.Section.values()) {
        String prefix = section.id + "/";
        if (name.startsWith(prefix)) {
          String rest = name.substring(prefix.length());
          int dot = rest.indexOf('.');
          return dot < 0 ? new Difference(section, rest, null, before)
              : new Difference(section, rest.substring(0, dot), rest.substring(dot + 1), before);
        }
      }
      return new Difference(null, null, name, before);
    }
  }
}
