package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Tokens;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * One server menu shown across console panes. The server holds a single screen per player and addresses tiles by
 * slot in that screen, while the panes show several levels at once: this keeps the chain of levels the player opened
 * (root first) with the last model of each, and runs every act at the level it belongs to. When the server is on
 * another level it first moves there, by the root crumb and the keys that opened each level, or by the back tile in
 * menus whose back always returns to the parent, then sends the act once that screen arrives.
 */
public final class MenuSession {
  /** Which family of server menu the session holds. */
  public enum Kind {
    SETTINGS,
    MONITOR,
    LANGUAGE,
    OTHER;

    public static Kind of(String view) {
      if (view == null) {
        return OTHER;
      }
      if (view.startsWith("settings.")) {
        return SETTINGS;
      }
      if (view.startsWith("monitor.")) {
        return MONITOR;
      }
      return view.equals("language") ? LANGUAGE : OTHER;
    }
  }

  /** Sends what the session asks for to the server. */
  public interface Sender {
    void click(int screenId, int slot, ScreenClickKind kind);

    void input(int screenId, int slot, String text);

    void closed(int screenId);
  }

  static final String ROOT_CRUMB = "cfg-crumb-";

  private enum Type {
    OPEN,
    CLICK,
    INPUT,
    UP
  }

  private record Level(MenuModel model, String key, String op) {
  }

  private static final class Step implements Request {
    private final Type type;
    private final int depth;
    private final String key;
    private final String op;
    private final String text;
    private State state = State.PENDING;
    private String message = "";

    private Step(Type type, int depth, String key, String op, String text) {
      this.type = type;
      this.depth = depth;
      this.key = key;
      this.op = op;
      this.text = text;
    }

    @Override
    public State state() {
      return state;
    }

    @Override
    public String message() {
      return message;
    }
  }

  private final Sender sender;
  private final List<Level> chain = new ArrayList<>();
  private final Deque<Step> queue = new ArrayDeque<>();
  private MenuModel current;
  private int depth = -1;
  private Step waiting;
  private long waitingSinceMs;
  private boolean open;
  private long revision;

  public MenuSession(Sender sender) {
    this.sender = sender;
  }

  public Kind kind() {
    return chain.isEmpty() ? Kind.OTHER : Kind.of(chain.get(0).model().view);
  }

  /** True while the server holds the menu open for this player. */
  public boolean open() {
    return open;
  }

  /** Counts every model that arrived; panes rebuild when it moves. */
  public long revision() {
    return revision;
  }

  /** The server's screen now, or null. */
  public MenuModel current() {
    return current;
  }

  /** The level of the chain the server is on, -1 when none. */
  public int depth() {
    return depth;
  }

  /** How many levels are known. */
  public int levels() {
    return chain.size();
  }

  /** The last model of level {@code index}, or null. */
  public MenuModel level(int index) {
    return index >= 0 && index < chain.size() ? chain.get(index).model() : null;
  }

  /** The key of the tile that opened level {@code index}, or null. */
  public String keyOf(int index) {
    return index > 0 && index < chain.size() ? chain.get(index).key() : null;
  }

  /** Forgets the levels from {@code levels} down; the server is moved back up before the next act there. */
  public void trim(int levels) {
    while (chain.size() > Math.max(1, levels)) {
      chain.remove(chain.size() - 1);
    }
    if (depth >= chain.size()) {
      depth = -1;
    }
    revision++;
  }

  /** True while an act waits for its screen. */
  public boolean busy() {
    return waiting != null || !queue.isEmpty();
  }

  /** A screen of this player's menu arrived. */
  public void accept(MenuModel model) {
    revision++;
    open = true;
    current = model;
    if (chain.isEmpty() || Kind.of(chain.get(0).model().view) != Kind.of(model.view)) {
      reset(model);
      return;
    }
    Step step = waiting;
    waiting = null;
    if (step == null) {
      int at = find(model);
      if (at >= 0) {
        replace(at, model);
      } else if (root(model.view) || depth < 0) {
        reset(model);
      } else {
        place(depth + 1, model, null, null);
      }
      return;
    }
    switch (step.type) {
      case OPEN:
        place(step.depth + 1, model, step.key, step.op);
        break;
      case UP: {
        int at = find(model);
        if (at < 0) {
          reset(model);
        } else {
          replace(at, model);
        }
        break;
      }
      default: {
        int at = find(model);
        if (at >= 0) {
          replace(at, model);
        } else if (step.depth < chain.size() && chain.get(step.depth).model().view.equals(model.view)) {
          replace(step.depth, model);
        } else {
          place(step.depth + 1, model, step.key, step.op);
        }
        break;
      }
    }
    if (step.type != Type.UP) {
      step.state = Request.State.OK;
    }
    pump();
  }

  /** The server closed the menu; the chain stays for display and acts fail until a screen arrives. */
  public void detach() {
    open = false;
    fail(Lang.get("react.client.controls.menu.closed"));
  }

  /** The player left the panes: tells the server and forgets everything. */
  public void close() {
    if (open && current != null) {
      sender.closed(current.screenId);
    }
    open = false;
    fail(Lang.get("react.client.controls.menu.closed"));
    chain.clear();
    current = null;
    depth = -1;
  }

  /** Clicks {@code op} on tile {@code key} of level {@code level}; the screen that comes back opens the next level. */
  public Request open(int level, String key, String op) {
    return enqueue(new Step(Type.OPEN, level, key, op, null));
  }

  public Request click(int level, String key, String op) {
    return enqueue(new Step(Type.CLICK, level, key, op, null));
  }

  public Request input(int level, String key, String text) {
    return enqueue(new Step(Type.INPUT, level, key, null, text));
  }

  /** Times out an act the server never answered. */
  public void tick(long nowMs) {
    if (waiting != null && nowMs - waitingSinceMs >= Tokens.REQUEST_TIMEOUT_MS) {
      fail(Lang.get("react.client.ui.no_answer"));
    }
  }

  private Request enqueue(Step step) {
    if (!open || current == null) {
      step.state = Request.State.ERROR;
      step.message = Lang.get("react.client.controls.menu.closed");
      return step;
    }
    queue.add(step);
    pump();
    return step;
  }

  private void pump() {
    while (waiting == null && !queue.isEmpty()) {
      Step step = queue.peek();
      if (depth == step.depth) {
        queue.poll();
        if (send(step)) {
          wait(step);
        }
        continue;
      }
      Step move = move(step.depth);
      if (move == null || !send(move)) {
        fail(Lang.get("react.client.controls.menu.lost"));
        return;
      }
      wait(move);
    }
  }

  /** The next hop from the server's level towards {@code target}, or null when no way is known. */
  private Step move(int target) {
    if (current == null || target >= chain.size() || target < 0) {
      return null;
    }
    if (depth >= 0 && depth < target) {
      Level next = chain.get(depth + 1);
      return new Step(Type.OPEN, depth, next.key(), next.op(), null);
    }
    MenuModel.Tile root = current.key(ROOT_CRUMB);
    if (root != null && root.has("open")) {
      return new Step(Type.UP, depth, ROOT_CRUMB, "open", null);
    }
    MenuModel.Tile back = current.first("back");
    if (back != null && !back.ops().isEmpty() && kind() != Kind.SETTINGS) {
      return new Step(Type.UP, depth, back.key(), back.ops().keySet().iterator().next(), null);
    }
    return null;
  }

  private boolean send(Step step) {
    MenuModel.Tile tile = current.key(step.key);
    if (tile == null) {
      reject(step);
      return false;
    }
    if (step.type == Type.INPUT) {
      sender.input(current.screenId, tile.slot(), step.text);
      return true;
    }
    ScreenClickKind kind = tile.ops().get(step.op);
    if (kind == null) {
      reject(step);
      return false;
    }
    sender.click(current.screenId, tile.slot(), kind);
    return true;
  }

  private void wait(Step step) {
    waiting = step;
    waitingSinceMs = Motion.now();
  }

  private void reject(Step step) {
    step.state = Request.State.ERROR;
    step.message = Lang.get("react.client.controls.menu.lost");
  }

  private void fail(String message) {
    if (waiting != null) {
      waiting.state = Request.State.ERROR;
      waiting.message = message;
      waiting = null;
    }
    for (Step step : queue) {
      step.state = Request.State.ERROR;
      step.message = message;
    }
    queue.clear();
  }

  private void reset(MenuModel model) {
    fail(Lang.get("react.client.controls.menu.lost"));
    chain.clear();
    chain.add(new Level(model, null, null));
    depth = 0;
  }

  private void replace(int at, MenuModel model) {
    Level old = chain.get(at);
    chain.set(at, new Level(model, old.key(), old.op()));
    depth = at;
  }

  private void place(int at, MenuModel model, String key, String op) {
    int index = Math.min(at, chain.size());
    if (index < chain.size() && key != null && key.equals(chain.get(index).key())) {
      replace(index, model);
      return;
    }
    while (chain.size() > index) {
      chain.remove(chain.size() - 1);
    }
    chain.add(new Level(model, key, op));
    depth = index;
  }

  private int find(MenuModel model) {
    String wanted = identity(model);
    for (int index = chain.size() - 1; index >= 0; index--) {
      if (identity(chain.get(index).model()).equals(wanted)) {
        return index;
      }
    }
    return -1;
  }

  /** Views that start a menu: a screen of one of these that the session did not ask for begins a new chain. */
  static boolean root(String view) {
    return view.equals("settings.root") || view.equals("monitor.groups") || Kind.of(view) == Kind.LANGUAGE
        || Kind.of(view) == Kind.OTHER;
  }

  /** What makes two screens the same level: the view, and the settings path or monitor group it shows. */
  static String identity(MenuModel model) {
    return model.view + "|" + model.text("path") + "|" + model.text("group");
  }
}
