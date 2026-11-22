package art.arcane.react.client.screen.operate;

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

  private final Map<String, Boolean> expanded = new HashMap<>();
  private final List<Row> rows = new ArrayList<>();
  private final List<Row> view = Collections.unmodifiableList(rows);
  private ProfileDtos.Tree tree;
  private String owner;
  private long samples;

  /** Takes a new tree; returns true when the rows changed. */
  boolean tree(ProfileDtos.Tree value) {
    if (value == tree) {
      return false;
    }
    tree = value;
    rebuild();
    return true;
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

  private void rebuild() {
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
    String key = parentKey + '\u0000' + node.method();
    List<ProfileDtos.Node> children = visible(node.children());
    boolean expandable = !children.isEmpty();
    Boolean chosen = expanded.get(key);
    boolean open = expandable && (chosen != null ? chosen : automatic(node, depth));
    rows.add(new Row(node, key, depth, continues, last, expandable, open, samples));
    if (!open) {
      continues = 0L;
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
      if (holds(node)) {
        kept.add(node);
      }
    }
    return kept;
  }

  private boolean holds(ProfileDtos.Node node) {
    if (owner.equals(node.owner())) {
      return true;
    }
    if (node.children() != null) {
      for (ProfileDtos.Node child : node.children()) {
        if (holds(child)) {
          return true;
        }
      }
    }
    return false;
  }

  /** One visible node with its preformatted strings. */
  static final class Row {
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
    }

    boolean continuesAt(int level) {
      return level < MAX_CONNECTOR_DEPTH && (continues & (1L << level)) != 0L;
    }
  }
}
