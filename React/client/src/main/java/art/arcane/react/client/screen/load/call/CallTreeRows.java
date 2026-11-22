package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.data.Format;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The visible rows of a call tree. Expansion is kept by frame path, so it survives the live tree being refetched. Until
 * the player toggles a node, nodes holding at least {@link #AUTO_EXPAND_SHARE} of all samples open by themselves.
 */
final class CallTreeRows {
  static final double AUTO_EXPAND_SHARE = 0.10D;
  static final int AUTO_EXPAND_DEPTH = 12;
  /** Connector bits fit a long; deeper rows draw without ancestor lines. */
  static final int MAX_CONNECTOR_DEPTH = 63;
  static final char SEPARATOR = '\u0000';

  private final Map<String, Boolean> expanded = new HashMap<>();
  private final List<Row> rows = new ArrayList<>();
  private final List<Row> view = Collections.unmodifiableList(rows);
  private ProfileDtos.Tree tree;
  private String owner;
  private long samples;
  private int revision;

  /** Takes a new tree; returns true when the rows changed. */
  boolean tree(ProfileDtos.Tree value) {
    if (value == tree) {
      return false;
    }
    tree = value;
    rebuild();
    return true;
  }

  ProfileDtos.Tree source() {
    return tree;
  }

  /** Keeps only paths through frames of {@code ownerId}, with their ancestors; null shows everything. */
  void owner(String ownerId) {
    if (ownerId == null ? owner != null : !ownerId.equals(owner)) {
      owner = ownerId;
      rebuild();
    }
  }

  List<Row> rows() {
    return view;
  }

  int size() {
    return rows.size();
  }

  Row row(int index) {
    return rows.get(index);
  }

  long samples() {
    return samples;
  }

  /** Counts rebuilds, so callers can cache what they derive from the rows. */
  int revision() {
    return revision;
  }

  void toggle(int index) {
    if (index < 0 || index >= rows.size()) {
      return;
    }
    Row row = rows.get(index);
    if (!row.expandable) {
      return;
    }
    expanded.put(row.key, !row.expanded);
    rebuild();
  }

  /** Opens or closes the row at {@code index}; returns true when that changed anything. */
  boolean expand(int index, boolean open) {
    if (index < 0 || index >= rows.size() || !rows.get(index).expandable || rows.get(index).expanded == open) {
      return false;
    }
    toggle(index);
    return true;
  }

  /** The row index of frame path {@code key}, or -1 when it is not visible. */
  int index(String key) {
    if (key == null) {
      return -1;
    }
    for (int index = 0; index < rows.size(); index++) {
      if (rows.get(index).key.equals(key)) {
        return index;
      }
    }
    return -1;
  }

  /** Opens every ancestor of frame path {@code key} and returns its row index, or -1 when the tree lacks it. */
  int reveal(String key) {
    if (key == null) {
      return -1;
    }
    for (int at = key.indexOf(SEPARATOR, 1); at > 0; at = key.indexOf(SEPARATOR, at + 1)) {
      String ancestor = key.substring(0, at);
      int index = index(ancestor);
      if (index >= 0 && !rows.get(index).expanded) {
        expanded.put(ancestor, Boolean.TRUE);
        rebuild();
      }
    }
    return index(key);
  }

  /** The index of the row's parent row, or -1 for a root. */
  int parent(int index) {
    if (index < 0 || index >= rows.size()) {
      return -1;
    }
    int depth = rows.get(index).depth;
    for (int at = index - 1; at >= 0; at--) {
      if (rows.get(at).depth < depth) {
        return at;
      }
    }
    return -1;
  }

  private void rebuild() {
    revision++;
    rows.clear();
    if (tree == null || tree.roots() == null) {
      samples = 0L;
      return;
    }
    samples = tree.samples();
    List<ProfileDtos.Node> roots = visible(tree.roots());
    for (int index = 0; index < roots.size(); index++) {
      walk(roots.get(index), 0, "", 0L, index == roots.size() - 1);
    }
  }

  private void walk(ProfileDtos.Node node, int depth, String parentKey, long continues, boolean last) {
    String key = parentKey + SEPARATOR + node.method();
    List<ProfileDtos.Node> children = visible(node.children());
    boolean expandable = !children.isEmpty();
    Boolean chosen = expanded.get(key);
    boolean open = expandable && (chosen != null ? chosen : automatic(node, depth));
    rows.add(new Row(node, key, depth, continues, last, expandable, open, samples));
    if (!open) {
      return;
    }
    long childContinues = depth < MAX_CONNECTOR_DEPTH && !last ? continues | (1L << depth) : continues;
    for (int index = 0; index < children.size(); index++) {
      walk(children.get(index), depth + 1, key, childContinues, index == children.size() - 1);
    }
  }

  private boolean automatic(ProfileDtos.Node node, int depth) {
    return depth < AUTO_EXPAND_DEPTH && samples > 0L && node.total() >= AUTO_EXPAND_SHARE * samples;
  }

  private List<ProfileDtos.Node> visible(List<ProfileDtos.Node> nodes) {
    if (nodes == null) {
      return List.of();
    }
    if (owner == null) {
      return nodes;
    }
    List<ProfileDtos.Node> kept = new ArrayList<>(nodes.size());
    for (ProfileDtos.Node node : nodes) {
      if (holds(node, owner)) {
        kept.add(node);
      }
    }
    return kept;
  }

  /** True when {@code node} or a frame under it belongs to {@code ownerId}. */
  static boolean holds(ProfileDtos.Node node, String ownerId) {
    if (ownerId.equals(node.owner())) {
      return true;
    }
    if (node.children() != null) {
      for (ProfileDtos.Node child : node.children()) {
        if (holds(child, ownerId)) {
          return true;
        }
      }
    }
    return false;
  }

  /** One visible node with its preformatted strings. */
  static final class Row implements Detail {
    final ProfileDtos.Node node;
    final String key;
    final int depth;
    /** Bit {@code d} is set when the ancestor at depth {@code d} has later siblings, so its line continues. */
    final long continues;
    final boolean last;
    final boolean expandable;
    final boolean expanded;
    final float share;
    final String method;
    final String ownerName;
    final String total;
    final String self;
    final String count;

    Row(ProfileDtos.Node node, String key, int depth, long continues, boolean last, boolean expandable,
        boolean expanded, long samples) {
      this.node = node;
      this.key = key;
      this.depth = depth;
      this.continues = continues;
      this.last = last;
      this.expandable = expandable;
      this.expanded = expanded;
      this.share = samples <= 0L ? 0.0F : (float) node.total() / samples;
      this.method = Format.method(node.method());
      this.ownerName = node.ownerName() == null ? "" : node.ownerName();
      this.total = samples <= 0L ? Format.percent(0.0D) : Format.percent(100.0D * node.total() / samples);
      this.self = samples <= 0L ? Format.percent(0.0D) : Format.percent(100.0D * node.self() / samples);
      this.count = Format.count(node.total());
    }

    boolean continuesAt(int level) {
      return level < MAX_CONNECTOR_DEPTH && (continues & (1L << level)) != 0L;
    }

    @Override
    public String title() {
      return method;
    }

    @Override
    public void facts(Detail.Sink facts, TraceWords words) {
      facts.add(words.self, self);
      facts.add(words.total, total);
      facts.add(words.samples, count);
      facts.add(words.owner, ownerName);
    }
  }
}
