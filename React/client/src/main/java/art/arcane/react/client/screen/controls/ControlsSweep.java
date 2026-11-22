package art.arcane.react.client.screen.controls;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Scripted QA over CONTROLS, driven through the panes' own controls so every request leaves the way a click sends it,
 * each change read back afterwards. {@code sweep}: every feature and tweak off and on, every knob and config value
 * changed and restored, one preset applied and undone, every action run with its defaults. {@code monitor}: a group
 * added, renamed, recoloured, given samplers, reordered, its header moved, a sampler removed and the group deleted,
 * each read back from the server's menu. {@code language}: the player's and the server's language switched and back.
 * {@code pose}: leaves a pane mid-edit for screenshots. Runs on its own thread; UI work runs on the client thread
 * through {@link QaTask#pump()}.
 */
final class ControlsSweep {
  static final String PRESET = "high";
  private static final long STEP_MS = 20_000L;
  private static final long ACTION_MS = 120_000L;
  private static final long POLL_MS = 25L;
  private static final double TOLERANCE = 1.0E-5;

  private final String mode;
  private final String[] args;
  private final Queue<FutureTask<?>> calls = new ConcurrentLinkedQueue<>();
  private volatile boolean done;
  private int passed;
  private int failed;
  private int skipped;

  private ControlsSweep(String mode, String[] args) {
    this.mode = mode;
    this.args = args;
  }

  /** Starts {@code mode} over the open CONTROLS place; the task ends when the run does. */
  static QaTask start(String mode, String[] args) {
    if (ControlsPlace.shown() == null) {
      Qa.log("FAIL " + mode + ": controls not open");
      return QaTask.DONE;
    }
    ControlsSweep sweep = new ControlsSweep(mode, args);
    Thread thread = new Thread(sweep::run, "React QA " + mode);
    thread.setDaemon(true);
    thread.start();
    Qa.log("ok " + mode + " started");
    return () -> {
      sweep.pump();
      return sweep.done;
    };
  }

  private void pump() {
    FutureTask<?> call;
    while ((call = calls.poll()) != null) {
      call.run();
    }
  }

  private void run() {
    try {
      switch (mode) {
        case "monitor":
          monitor();
          break;
        case "language":
          language();
          break;
        case "menu":
          menuConfig();
          break;
        case "pose":
          pose(args.length > 0 ? args[0] : "");
          break;
        default:
          items(ControlsPlace.FEATURES, ControlBodies.FEATURES);
          items(ControlsPlace.TWEAKS, ControlBodies.TWEAKS);
          config();
          preset();
          actions();
          break;
      }
    } catch (RuntimeException failure) {
      fail(mode + " aborted: " + failure);
    } finally {
      Qa.log(mode + " total=" + (passed + failed + skipped) + " pass=" + passed + " fail=" + failed + " skip="
          + skipped);
      done = true;
    }
  }

  // Features, tweaks, config.

  private Route itemRoute(String section, JsonNode item) {
    String id = item.path("id").asText();
    if (section.equals(ControlsPlace.TWEAKS)) {
      return Route.of("controls", ControlsPlace.TWEAKS, id);
    }
    String category = item.path("category").asText("");
    return Route.of("controls", ControlsPlace.FEATURES, category.isBlank()
        ? art.arcane.react.client.Lang.get("react.client.controls.other") : category, id);
  }

  private void items(String section, String path) {
    for (JsonNode item : read(path).path("data")) {
      String id = item.path("id").asText();
      String label = section + "/" + id;
      ItemsView view = open(itemRoute(section, item), id);
      toggleTwice(view, id, path + "/" + ApiControlSource.encode(id), label, item.path("enabled").asBoolean());
      int knobs = item.path("knobs").size();
      List<Field> fields = client(() -> view.source().fields(view.group(), id));
      if (fields == null || fields.size() != knobs) {
        fail(label + " editor shows " + (fields == null ? "none" : fields.size()) + " knobs, server lists " + knobs);
        continue;
      }
      cycle(view, fields, () -> byKey(read(path + "/" + ApiControlSource.encode(id)).path("data").path("knobs")),
          label + " knob ");
    }
  }

  /** Opens {@code route} and waits for its items view to show {@code id} with its fields. */
  private ItemsView open(Route route, String id) {
    return until("open " + route, () -> {
      ControlsPlace place = ControlsPlace.shown();
      if (place == null) {
        return null;
      }
      if (!route.equals(place.route())) {
        place.go(route);
      }
      ControlView view = place.view();
      return view instanceof ItemsView items && items.item(id) != null && id.equals(items.shown())
          && items.source().fields(items.group(), id) != null && items.idle() ? items : null;
    });
  }

  private void toggleTwice(ItemsView view, String id, String path, String label, boolean original) {
    StringBuilder trail = new StringBuilder().append(original);
    for (boolean target : new boolean[] {!original, original}) {
      until("switch " + id, () -> view.idle() ? Boolean.TRUE : null);
      boolean pressed = client(() -> view.press(id, target));
      until("switch " + id + " answer", () -> view.idle() ? Boolean.TRUE : null);
      boolean read = read(path).path("data").path("enabled").asBoolean(!target);
      trail.append("->").append(read);
      if (!pressed || read != target) {
        fail(label + " enabled " + trail + " expected " + target);
        return;
      }
    }
    pass(label + " enabled " + trail);
  }

  /** Commits a changed value for every field, reads them back, restores the originals and reads again. */
  private void cycle(ItemsView view, List<Field> fields, Supplier<Map<String, JsonNode>> readBack, String prefix) {
    Map<String, String> originals = new LinkedHashMap<>();
    Map<String, String> targets = new LinkedHashMap<>();
    for (Field field : fields) {
      String target = changed(field);
      if (target == null) {
        skip(prefix + field.key() + " " + field.kind() + " has no other value to try");
        continue;
      }
      originals.put(field.key(), client(field::value));
      targets.put(field.key(), target);
    }
    if (targets.isEmpty()) {
      return;
    }
    edit(view, fields, targets);
    Map<String, JsonNode> changed = readBack.get();
    Map<String, String> retries = new LinkedHashMap<>();
    for (Field field : fields) {
      String key = field.key();
      if (!targets.containsKey(key)) {
        continue;
      }
      String other = otherWay(field.kind(), originals.get(key));
      if (other != null && same(field.kind(), text(field, changed.get(key)), originals.get(key))) {
        retries.put(key, other);
      }
    }
    if (!retries.isEmpty()) {
      targets.putAll(retries);
      edit(view, fields, retries);
      changed.putAll(readBack.get());
    }
    edit(view, fields, originals);
    Map<String, JsonNode> restored = readBack.get();
    for (Field field : fields) {
      String key = field.key();
      if (!targets.containsKey(key)) {
        continue;
      }
      String readChanged = text(field, changed.get(key));
      String readRestored = text(field, restored.get(key));
      String line = prefix + key + " " + field.kind().name().toLowerCase(java.util.Locale.ROOT) + " "
          + originals.get(key) + " -> " + targets.get(key) + " (read " + readChanged + ") -> " + originals.get(key)
          + " (read " + readRestored + ")";
      if (same(field.kind(), readChanged, targets.get(key)) && same(field.kind(), readRestored, originals.get(key))) {
        pass(line);
      } else {
        fail(line);
      }
    }
  }

  /** Sets each field through its editor: the switch, the enum's option, or typing and Enter. */
  private void edit(ItemsView view, List<Field> fields, Map<String, String> values) {
    for (Field field : fields) {
      String target = values.get(field.key());
      if (target == null || same(field.kind(), client(field::value), target)) {
        continue;
      }
      until("idle " + field.key(), () -> view.idle() ? Boolean.TRUE : null);
      boolean sent = client(() -> {
        if (field.kind() == Field.Kind.BOOL) {
          return view.editors().press(field.key(), null);
        }
        if (field.kind() == Field.Kind.ENUM) {
          return view.editors().press(field.key(), target);
        }
        return view.editors().type(field.key(), target);
      });
      if (!sent) {
        fail("editor " + field.key() + " took no input");
      }
      until("answer " + field.key(), () -> view.idle() ? Boolean.TRUE : null);
    }
  }

  private void config() {
    JsonNode sections = read(ControlBodies.CONFIG).path("data").path("sections");
    for (JsonNode section : sections) {
      String name = section.path("name").asText();
      ItemsView view = open(Route.of("controls", ControlsPlace.SERVER, ApiControlSource.MAIN, name), name);
      List<Field> fields = client(() -> view.source().fields(view.group(), name));
      cycle(view, fields, () -> configNodes(read(ControlBodies.CONFIG)), "config ");
    }
  }

  private void preset() {
    Map<String, JsonNode> before = snapshot();
    PresetsView view = until("presets", () -> {
      ControlsPlace place = ControlsPlace.shown();
      Route route = Route.of("controls", ControlsPlace.SERVER, "presets");
      if (place != null && !route.equals(place.route().prefix(3))) {
        place.go(route);
      }
      return place != null && place.view() instanceof PresetsView presets ? presets : null;
    });
    if (!client(() -> view.press(PRESET))) {
      fail("preset " + PRESET + " could not be pressed");
      return;
    }
    until("preset " + PRESET, () -> view.idle() ? Boolean.TRUE : null);
    Map<String, JsonNode> applied = snapshot();
    List<String> changes = differences(before, applied);
    if (changes.isEmpty()) {
      fail("preset " + PRESET + " changed nothing");
      return;
    }
    for (String change : changes) {
      restore(change, before.get(change));
    }
    List<String> residual = differences(before, snapshot());
    if (residual.isEmpty()) {
      pass("preset " + PRESET + " changed " + changes.size() + " values " + summary(changes) + "; all restored");
    } else {
      fail("preset " + PRESET + " changed " + changes.size() + ", left " + residual.size() + " unrestored "
          + summary(residual));
    }
  }

  /** Puts one snapshot value back through the panes: an item's switch, a knob or a config node. */
  private void restore(String name, JsonNode value) {
    String[] parts = name.split("\\|", 3);
    if (parts[0].equals("config")) {
      for (JsonNode section : read(ControlBodies.CONFIG).path("data").path("sections")) {
        if (byKey(section.path("nodes")).containsKey(parts[1])) {
          String sectionName = section.path("name").asText();
          ItemsView view = open(Route.of("controls", ControlsPlace.SERVER, ApiControlSource.MAIN, sectionName),
              sectionName);
          List<Field> fields = client(() -> view.source().fields(view.group(), sectionName));
          setOne(view, fields, parts[1], value);
          return;
        }
      }
      return;
    }
    String path = parts[0].equals(ControlsPlace.TWEAKS) ? ControlBodies.TWEAKS : ControlBodies.FEATURES;
    JsonNode item = read(path + "/" + ApiControlSource.encode(parts[1])).path("data");
    ItemsView view = open(itemRoute(parts[0], item), parts[1]);
    if (parts.length == 2) {
      until("idle", () -> view.idle() ? Boolean.TRUE : null);
      client(() -> view.press(parts[1], value.asBoolean()));
      until("restore " + name, () -> view.idle() ? Boolean.TRUE : null);
      return;
    }
    setOne(view, client(() -> view.source().fields(view.group(), parts[1])), parts[2], value);
  }

  private void setOne(ItemsView view, List<Field> fields, String key, JsonNode value) {
    for (Field field : fields) {
      if (field.key().equals(key)) {
        Map<String, String> target = new LinkedHashMap<>();
        target.put(key, text(field, value));
        edit(view, fields, target);
        return;
      }
    }
  }

  private Map<String, JsonNode> snapshot() {
    Map<String, JsonNode> values = new LinkedHashMap<>();
    for (String section : new String[] {ControlsPlace.FEATURES, ControlsPlace.TWEAKS}) {
      String path = section.equals(ControlsPlace.TWEAKS) ? ControlBodies.TWEAKS : ControlBodies.FEATURES;
      for (JsonNode item : read(path).path("data")) {
        String id = item.path("id").asText();
        values.put(section + "|" + id, item.path("enabled"));
        for (JsonNode knob : item.path("knobs")) {
          values.put(section + "|" + id + "|" + knob.path("key").asText(), knob.path("value"));
        }
      }
    }
    for (Map.Entry<String, JsonNode> node : configNodes(read(ControlBodies.CONFIG)).entrySet()) {
      values.put("config|" + node.getKey(), node.getValue().path("value"));
    }
    return values;
  }

  private static List<String> differences(Map<String, JsonNode> before, Map<String, JsonNode> after) {
    List<String> out = new ArrayList<>();
    for (Map.Entry<String, JsonNode> entry : before.entrySet()) {
      JsonNode now = after.get(entry.getKey());
      if (now != null && !now.equals(entry.getValue())) {
        out.add(entry.getKey());
      }
    }
    return out;
  }

  // Actions.

  private void actions() {
    for (JsonNode action : read(ControlBodies.ACTIONS).path("data")) {
      String id = action.path("id").asText();
      boolean destructive = action.path("destructive").asBoolean();
      ActionsView view = until("action " + id, () -> {
        ControlsPlace place = ControlsPlace.shown();
        Route route = Route.of("controls", ControlsPlace.ACTIONS, id);
        if (place != null && !route.equals(place.route())) {
          place.go(route);
        }
        return place != null && place.view() instanceof ActionsView actions && id.equals(actions.selected())
            && actions.action(id) != null ? actions : null;
      });
      String refusal = client(() -> view.refusal(view.action(id)));
      if (refusal != null) {
        skip("action " + id + ": " + refusal);
        continue;
      }
      client(view::pressRun);
      if (destructive) {
        client(() -> {
          ControlsPlace place = ControlsPlace.shown();
          place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.TAB, 0, 0));
          place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0));
          return null;
        });
      }
      until("run " + id, () -> view.idle() ? Boolean.TRUE : null);
      if (!client(view::ticketQueued)) {
        fail("action " + id + " was not queued");
        continue;
      }
      boolean finished = poll(() -> client(() -> view.ticket() != null && view.ticket().finished()), ACTION_MS);
      ControlBodies.TicketView ticket = client(view::ticket);
      String outcome = ticket == null ? "no ticket" : ticket.state() + " " + ticket.message();
      if (finished && !ticket.failed()) {
        pass("action " + id + (destructive ? " (destructive, confirmed)" : "") + " -> " + outcome);
      } else {
        fail("action " + id + " -> " + (finished ? outcome : "timed out: " + outcome));
      }
    }
  }

  // Monitor groups.

  private MonitorView monitorView() {
    return until("monitor", () -> {
      ControlsPlace place = ControlsPlace.shown();
      Route route = Route.of("controls", ControlsPlace.CLIENT, "monitor");
      if (place != null && !route.equals(place.route().prefix(3))) {
        place.go(route);
      }
      if (place == null || !(place.view() instanceof MonitorView monitor)) {
        return null;
      }
      return monitor.level(0) != null && monitor.attached() && monitor.idle() ? monitor : null;
    });
  }

  private void monitor() {
    MonitorView view = monitorView();
    String name = "QA" + (System.currentTimeMillis() % 10000L);
    client(() -> {
      view.commit(MonitorView.NEW);
      view.create(name);
      return null;
    });
    check("monitor add " + name, () -> view.groupModel() != null && hasGroup(view, name));
    String renamed = name + "R";
    client(() -> {
      view.renameTo(renamed);
      return null;
    });
    check("monitor rename " + name + " -> " + renamed, () -> view.groupModel() != null
        && renamed.equals(view.groupModel().text("group")) && hasGroup(view, renamed) && !hasGroup(view, name));
    client(() -> {
      view.openColors();
      return null;
    });
    until("colour menu", () -> view.swatches().isEmpty() || !view.idle() ? null : Boolean.TRUE);
    String colour = client(() -> view.swatches().size() > 1 ? view.swatches().get(1).path("color").asText() : "");
    client(() -> view.swatch(1));
    check("monitor recolour " + colour, () -> view.groupModel() != null
        && colour.equalsIgnoreCase(view.groupModel().text("color")));
    client(() -> {
      view.back();
      return null;
    });
    List<String> added = new ArrayList<>();
    for (int round = 0; round < 3; round++) {
      client(() -> {
        view.openPicker();
        return null;
      });
      until("picker", () -> view.idle() && view.pickerIds().size() > 0 ? Boolean.TRUE : null);
      String id = client(() -> {
        for (String candidate : view.pickerIds()) {
          if (!view.samplerIds().contains(candidate) && !added.contains(candidate)) {
            return candidate;
          }
        }
        return "";
      });
      client(() -> view.pickId(id));
      added.add(id);
      check("monitor add sampler " + id, () -> view.samplerIds().contains(id));
    }
    String last = added.get(added.size() - 1);
    client(() -> {
      view.samplerOp(last, "header");
      return null;
    });
    check("monitor header " + last, () -> last.equals(view.headId()));
    List<String> order = client(view::samplerIds);
    int from = order.indexOf(last);
    client(() -> {
      view.move(from, 0);
      return null;
    });
    check("monitor reorder " + last + " " + from + " -> 0", () -> !view.samplerIds().isEmpty()
        && last.equals(view.samplerIds().get(0)));
    String removed = added.get(0);
    client(() -> {
      view.samplerOp(removed, "remove");
      return null;
    });
    check("monitor remove sampler " + removed, () -> !view.samplerIds().contains(removed));
    client(() -> {
      view.deleteGroup();
      return null;
    });
    check("monitor delete " + renamed, () -> view.level(0) != null && !hasGroup(view, renamed));
  }

  private static boolean hasGroup(MonitorView view, String name) {
    MenuModel root = view.level(0);
    if (root == null) {
      return false;
    }
    for (MenuModel.Tile tile : root.role("group")) {
      if (tile.text("name").equals(name)) {
        return true;
      }
    }
    return false;
  }

  /** Waits for the server's answer to show {@code condition}; a pass when it does. */
  private void check(String what, Supplier<Boolean> condition) {
    boolean seen = poll(() -> Boolean.TRUE.equals(client(() -> condition.get() && ScreenClient.get().session().open()
        && !ScreenClient.get().session().busy())), STEP_MS);
    if (seen) {
      pass(what);
    } else {
      fail(what + " not read back");
      client(() -> {
        MenuSession session = ScreenClient.get().session();
        for (int index = 0; index < session.levels(); index++) {
          Qa.log("level " + index + " key=" + session.keyOf(index) + " " + MenuSession.identity(session.level(index)));
        }
        ControlsPlace.dump(session);
        return null;
      });
    }
  }

  // Language.

  private LanguageView languageView(String scope) {
    Route route = Route.of("controls", scope.equals("server") ? ControlsPlace.SERVER : ControlsPlace.CLIENT,
        "language");
    return until("language " + scope, () -> {
      ControlsPlace place = ControlsPlace.shown();
      if (place != null && !route.equals(place.route().prefix(3))) {
        place.go(route);
      }
      return place != null && place.view() instanceof LanguageView language && language.model() != null
          && language.idle() ? language : null;
    });
  }

  private void language() {
    for (String scope : new String[] {"self", "server"}) {
      LanguageView view = languageView(scope);
      String original = client(view::current);
      String other = client(() -> {
        for (MenuModel.Tile tile : view.model().role("locale")) {
          String code = tile.text("locale");
          if (!code.equals(original) && tile.has("pick-locale")) {
            return code;
          }
        }
        return null;
      });
      if (other == null) {
        skip("language " + scope + ": no other language offered");
        continue;
      }
      for (String target : new String[] {other, original}) {
        boolean chosen = client(() -> view.choose(target));
        if (chosen && scope.equals("server")) {
          client(() -> {
            ControlsPlace place = ControlsPlace.shown();
            place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.TAB, 0, 0));
            place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0));
            return null;
          });
        }
        check("language " + scope + " -> " + target, () -> view.model() != null && target.equals(view.current()));
      }
    }
  }

  // Settings menu, for a role without the config API.

  private void menuConfig() {
    ItemsView view = until("server menu", () -> {
      ControlsPlace place = ControlsPlace.shown();
      if (place == null) {
        return null;
      }
      if (!"server".equals(place.route().segment(1))) {
        place.go(Route.of("controls", ControlsPlace.SERVER));
      }
      return place.view() instanceof ItemsView items && items.source() instanceof MenuControlSource
          && items.source().items(items.group()) != null && !items.source().items(items.group()).isEmpty()
          && items.idle() ? items : null;
    });
    List<ControlSource.Item> items = client(() -> new ArrayList<>(view.source().items(view.group())));
    int changed = 0;
    for (ControlSource.Item item : items) {
      if (changed >= 3) {
        break;
      }
      client(() -> {
        view.commit(item.id());
        return null;
      });
      List<Field> fields = until("menu fields " + item.id(), () -> ScreenClient.get().session().busy() ? null
          : view.source().fields(view.group(), item.id()));
      for (Field field : fields) {
        if (changed >= 3 || field.kind() != Field.Kind.BOOL && field.kind() != Field.Kind.INT) {
          continue;
        }
        String original = client(field::value);
        String target = changed(field);
        for (String value : new String[] {target, original}) {
          Map<String, String> one = new LinkedHashMap<>();
          one.put(field.key(), value);
          edit(view, fields, one);
          check("menu " + view.group() + " " + field.key() + " -> " + value, () -> {
            List<Field> fresh = view.source().fields(view.group(), item.id());
            for (Field each : fresh == null ? List.<Field>of() : fresh) {
              if (each.key().equals(field.key())) {
                return same(each.kind(), each.value(), value);
              }
            }
            return false;
          });
        }
        changed++;
      }
    }
    if (changed == 0) {
      fail("menu offered no field to change");
    }
  }

  // Pose.

  private void pose(String which) {
    if (which.equals("controls")) {
      for (JsonNode item : read(ControlBodies.FEATURES).path("data")) {
        if (item.path("knobs").size() >= 4) {
          String id = item.path("id").asText();
          ItemsView view = open(itemRoute(ControlsPlace.FEATURES, item), id);
          posed(view);
          pass("posed controls on " + id);
          return;
        }
      }
      fail("no feature with four knobs to pose");
    } else if (which.equals("config")) {
      JsonNode sections = read(ControlBodies.CONFIG).path("data").path("sections");
      String name = sections.size() > 1 ? sections.get(1).path("name").asText() : sections.path(0).path("name")
          .asText();
      posed(open(Route.of("controls", ControlsPlace.SERVER, ApiControlSource.MAIN, name), name));
      pass("posed config");
    } else {
      client(() -> {
        ControlsPlace place = ControlsPlace.shown();
        if (place != null && place.view() instanceof ItemsView items) {
          items.editors().stopEditing(false);
        }
        return null;
      });
      pass("reverted");
    }
  }

  /** Leaves the first number of the view being typed, a new value entered and not committed. */
  private void posed(ItemsView view) {
    client(() -> {
      List<Field> fields = view.editors().fields();
      for (int index = 0; index < fields.size(); index++) {
        Field field = fields.get(index);
        if (field.kind().numeric()) {
          view.editors().startEditing(index);
          String target = changed(field);
          ControlsPlace place = ControlsPlace.shown();
          place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.BACKSPACE, 0, 0));
          target.codePoints().forEach((int codePoint) -> place.character(codePoint, 0));
          return null;
        }
      }
      return null;
    });
  }

  // Values.

  private static String changed(Field field) {
    String value = field.value();
    switch (field.kind()) {
      case BOOL:
        return "true".equals(value) ? "false" : "true";
      case ENUM: {
        List<String> options = field.options();
        if (options.size() < 2) {
          return null;
        }
        return options.get(Math.floorMod(options.indexOf(value) + 1, options.size()));
      }
      case INT:
        return Long.toString((value.isBlank() ? 0L : Long.parseLong(value.trim())) + 1L);
      case DOUBLE: {
        double number = value.isBlank() ? 0.0D : Double.parseDouble(value.trim());
        return Field.text(Field.Kind.DOUBLE, number == 0.0D ? 0.5D : number / 2.0D);
      }
      case STRING:
        return value + "q";
      default:
        return null;
    }
  }

  private static String otherWay(Field.Kind kind, String original) {
    if (original == null || original.isBlank()) {
      return null;
    }
    if (kind == Field.Kind.INT) {
      return Long.toString(Long.parseLong(original.trim()) - 1L);
    }
    if (kind == Field.Kind.DOUBLE) {
      double number = Double.parseDouble(original.trim());
      return number == 0.0D ? null : Field.text(Field.Kind.DOUBLE, number * 2.0D);
    }
    return null;
  }

  private static boolean same(Field.Kind kind, String read, String expected) {
    if (read == null || expected == null) {
      return read == null && expected == null;
    }
    if (kind == Field.Kind.DOUBLE) {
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

  private static String text(Field field, JsonNode node) {
    JsonNode value = node == null ? null : node.has("value") ? node.get("value") : node;
    if (value == null || value.isNull() || value.isMissingNode()) {
      return field.kind() == Field.Kind.STRING ? null : "";
    }
    Object plain = value.isNumber() ? value.numberValue() : value.isBoolean() ? (Object) value.booleanValue()
        : value.asText();
    return Field.text(field.kind(), plain);
  }

  private static Map<String, JsonNode> configNodes(JsonNode config) {
    Map<String, JsonNode> nodes = new LinkedHashMap<>();
    for (JsonNode section : config.path("data").path("sections")) {
      nodes.putAll(byKey(section.path("nodes")));
    }
    return nodes;
  }

  private static Map<String, JsonNode> byKey(JsonNode array) {
    Map<String, JsonNode> out = new LinkedHashMap<>();
    for (JsonNode node : array) {
      out.put(node.path("key").asText(), node);
    }
    return out;
  }

  private static String summary(List<String> changes) {
    StringBuilder text = new StringBuilder("[");
    for (int index = 0; index < changes.size() && index < 8; index++) {
      text.append(index == 0 ? "" : ", ").append(changes.get(index));
    }
    return text.append(changes.size() > 8 ? ", ...]" : "]").toString();
  }

  // Plumbing.

  /** A fresh GET of {@code path}, decoded as JSON; a failed read is an empty node. */
  private JsonNode read(String path) {
    ApiHandle<JsonNode> handle = client(() -> ReactClient.api().send(RequestMethod.GET, path, null, JsonNode.class));
    until("GET " + path, () -> handle.state() == ApiHandle.State.READY || handle.state() == ApiHandle.State.ERROR
        ? Boolean.TRUE : null);
    JsonNode value = client(handle::value);
    return value == null ? MissingNode.getInstance() : value;
  }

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

  private static void pause() {
    try {
      Thread.sleep(POLL_MS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  private void pass(String line) {
    passed++;
    Qa.log("PASS " + line);
  }

  private void fail(String line) {
    failed++;
    Qa.log("FAIL " + line);
  }

  private void skip(String line) {
    skipped++;
    Qa.log("SKIP " + line);
  }
}
