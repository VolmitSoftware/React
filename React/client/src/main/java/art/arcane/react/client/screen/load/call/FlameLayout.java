package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.ui.kit.FlameRows;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Flame graph bars from a call tree: row 0 holds the roots side by side, each child sits under its parent spanning its
 * share. Bars narrower than {@link #MIN_WIDTH} are dropped with their subtrees, and with an owner set so are frames
 * that hold none of its code. Focusing a bar re-roots the layout on it.
 */
final class FlameLayout implements FlameRows.Bars {
  static final float MIN_WIDTH = 0.002F;

  private final List<Bar> bars = new ArrayList<>();
  private final ToIntFunction<String> ranks;
  private ProfileDtos.Tree tree;
  private String owner;
  private String focus;
  private int maxRows = 32;
  private int revision;

  /** {@code ranks} gives an owner's series rank, negative for "other". */
  FlameLayout(ToIntFunction<String> ranks) {
    this.ranks = ranks;
  }

  /** Takes the tree and the rows that fit; returns true when the bars changed. */
  boolean tree(ProfileDtos.Tree value, int rows) {
    if (value == tree && rows == maxRows) {
      return false;
    }
    tree = value;
    maxRows = rows;
    rebuild();
    return true;
  }

  void owner(String ownerId) {
    if (ownerId == null ? owner != null : !ownerId.equals(owner)) {
      owner = ownerId;
      rebuild();
    }
  }

  /** Re-reads owner ranks. */
  void refresh() {
    rebuild();
  }

  void focus(int bar) {
    focus = bar < 0 || bar >= bars.size() ? null : bars.get(bar).key;
    rebuild();
  }

  boolean focused() {
    return focus != null;
  }

  int size() {
    return bars.size();
  }

  Bar bar(int index) {
    return bars.get(index);
  }

  int revision() {
    return revision;
  }

  /** The bar of frame path {@code key}, or -1. */
  int index(String key) {
    if (key == null) {
      return -1;
    }
    for (int index = 0; index < bars.size(); index++) {
      if (bars.get(index).key.equals(key)) {
        return index;
      }
    }
    return -1;
  }

  /** The widest bar of method {@code method}, or -1. */
  int widest(String method) {
    int best = -1;
    if (method == null) {
      return best;
    }
    for (int index = 0; index < bars.size(); index++) {
      Bar bar = bars.get(index);
      if (method.equals(bar.node.method()) && (best < 0 || bar.width > bars.get(best).width)) {
        best = index;
      }
    }
    return best;
  }

  @Override
  public int depth(int bar) {
    return bars.get(bar).row;
  }

  @Override
  public float start(int bar) {
    return bars.get(bar).start;
  }

  @Override
  public float width(int bar) {
    return bars.get(bar).width;
  }

  @Override
  public String label(int bar) {
    return bars.get(bar).label;
  }

  @Override
  public int rank(int bar) {
    int rank = bars.get(bar).rank;
    return rank < 0 ? Integer.MAX_VALUE : rank;
  }

  private void rebuild() {
    revision++;
    bars.clear();
    if (tree == null || tree.roots() == null) {
      return;
    }
    if (focus != null) {
      ProfileDtos.Node node = find(tree.roots(), "", focus);
      if (node != null && node.total() > 0L) {
        place(node, focus, 0, 0.0F, 1.0F, node.total());
        return;
      }
      focus = null;
    }
    long whole = 0L;
    for (ProfileDtos.Node root : tree.roots()) {
      whole += root.total();
    }
    if (whole <= 0L) {
      return;
    }
    float start = 0.0F;
    for (ProfileDtos.Node root : tree.roots()) {
      float width = (float) root.total() / whole;
      if (kept(root)) {
        place(root, CallTreeRows.SEPARATOR + root.method(), 0, start, width, whole);
      }
      start += width;
    }
  }

  private boolean kept(ProfileDtos.Node node) {
    return owner == null || CallTreeRows.holds(node, owner);
  }

  private void place(ProfileDtos.Node node, String key, int row, float start, float width, long whole) {
    if (row >= maxRows || width < MIN_WIDTH) {
      return;
    }
    bars.add(new Bar(node, key, row, start, width, ranks.applyAsInt(node.owner()), whole));
    if (node.children() == null) {
      return;
    }
    float childStart = start;
    for (ProfileDtos.Node child : node.children()) {
      float childWidth = (float) child.total() / whole;
      if (kept(child)) {
        place(child, key + CallTreeRows.SEPARATOR + child.method(), row + 1, childStart, childWidth, whole);
      }
      childStart += childWidth;
    }
  }

  private static ProfileDtos.Node find(List<ProfileDtos.Node> nodes, String parentKey, String key) {
    if (nodes == null) {
      return null;
    }
    for (ProfileDtos.Node node : nodes) {
      String nodeKey = parentKey + CallTreeRows.SEPARATOR + node.method();
      if (nodeKey.equals(key)) {
        return node;
      }
      if (key.startsWith(nodeKey + CallTreeRows.SEPARATOR)) {
        return find(node.children(), nodeKey, key);
      }
    }
    return null;
  }

  static final class Bar implements Detail {
    final ProfileDtos.Node node;
    final String key;
    final int row;
    final float start;
    final float width;
    final int rank;
    final String label;
    final String percent;
    final String self;
    final String count;
    final String ownerName;

    Bar(ProfileDtos.Node node, String key, int row, float start, float width, int rank, long whole) {
      this.node = node;
      this.key = key;
      this.row = row;
      this.start = start;
      this.width = width;
      this.rank = rank;
      this.label = Format.method(node.method());
      this.percent = Format.percent(100.0D * node.total() / whole);
      this.self = Format.percent(100.0D * node.self() / whole);
      this.count = Format.count(node.total());
      this.ownerName = node.ownerName() == null ? "" : node.ownerName();
    }

    @Override
    public String title() {
      return label;
    }

    @Override
    public void facts(Detail.Sink facts, TraceWords words) {
      facts.add(words.self, self);
      facts.add(words.total, percent);
      facts.add(words.samples, count);
      facts.add(words.owner, ownerName);
    }
  }
}
