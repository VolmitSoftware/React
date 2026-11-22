package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.data.Format;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Flame graph bars from a call tree: row 0 holds the roots side by side, each child sits under its parent spanning its
 * share. Bars narrower than {@link #MIN_WIDTH} are dropped with their subtrees. Focusing a bar re-roots the layout on it.
 */
final class FlameLayout {
  static final float MIN_WIDTH = 0.002F;

  private final List<Bar> bars = new ArrayList<>();
  private ProfileDtos.Tree tree;
  private String focus;
  private int maxRows = 32;
  private final ToIntFunction<String> ranks;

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

  private void rebuild() {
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
      place(root, '\u0000' + root.method(), 0, start, width, whole);
      start += width;
    }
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
      place(child, key + '\u0000' + child.method(), row + 1, childStart, childWidth, whole);
      childStart += childWidth;
    }
  }

  private static ProfileDtos.Node find(List<ProfileDtos.Node> nodes, String parentKey, String key) {
    if (nodes == null) {
      return null;
    }
    for (ProfileDtos.Node node : nodes) {
      String nodeKey = parentKey + '\u0000' + node.method();
      if (nodeKey.equals(key)) {
        return node;
      }
      if (key.startsWith(nodeKey + '\u0000')) {
        return find(node.children(), nodeKey, key);
      }
    }
    return null;
  }

  static final class Bar {
    final ProfileDtos.Node node;
    final String key;
    final int row;
    final float start;
    final float width;
    final int rank;
    final String label;
    final String percent;

    Bar(ProfileDtos.Node node, String key, int row, float start, float width, int rank, long whole) {
      this.node = node;
      this.key = key;
      this.row = row;
      this.start = start;
      this.width = width;
      this.rank = rank;
      this.label = Format.method(node.method());
      this.percent = Format.percent(100.0D * node.total() / whole);
    }
  }
}
