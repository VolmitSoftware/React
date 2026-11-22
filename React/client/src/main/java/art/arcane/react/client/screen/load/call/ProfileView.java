package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.ui.Tokens;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Hot methods, call tree, owners, threads and flame bars of one profile, live or frozen, with one selection shared by
 * every view: picking a frame in the tree marks its flame bar and the reverse, and a hot method marks its widest bar.
 */
final class ProfileView {
  static final double[] MIN_PERCENTS = {0.1D, 0.25D, 0.5D, 1.0D, 2.0D, 5.0D};
  static final int DEFAULT_MIN = 2;

  private final CallTreeRows tree = new CallTreeRows();
  private final FlameLayout flame = new FlameLayout(this::rank);
  private final List<OwnerRow> owners = new ArrayList<>();
  private final List<HotRow> hot = new ArrayList<>();
  private final List<ThreadRow> threads = new ArrayList<>();
  private final Map<String, Integer> ranks = new HashMap<>();
  private final Map<String, String> ownerNames = new HashMap<>();
  private View view = View.TREE;
  private String owner;
  private int minIndex = DEFAULT_MIN;
  private ProfileDtos.Owners ownersSource;
  private ProfileDtos.Hot hotSource;
  private String hotOwner;
  private ProfileDtos.Threads threadsSource;
  private String focusKey;
  private String focusMethod;
  private String focusOwner;
  private String focusThread;
  private boolean dirty = true;
  private int treeSelected = -1;
  private int hotSelected = -1;
  private int ownerSelected = -1;
  private int threadSelected = -1;
  private int barSelected = -1;

  View view() {
    return view;
  }

  void view(View value) {
    view = value;
  }

  /** The owner every list is narrowed to, or null. */
  String owner() {
    return owner;
  }

  void owner(String ownerId) {
    if (ownerId == null ? owner == null : ownerId.equals(owner)) {
      return;
    }
    owner = ownerId;
    tree.owner(ownerId);
    flame.owner(ownerId);
    if (hotSource != null) {
      rebuildHot();
    }
    dirty = true;
  }

  /** The owner's display name once the owners list named it, else its id. */
  String ownerName(String ownerId) {
    return ownerId == null ? "" : ownerNames.getOrDefault(ownerId, ownerId);
  }

  int minIndex() {
    return minIndex;
  }

  double minPercent() {
    return MIN_PERCENTS[minIndex];
  }

  void min(int index) {
    minIndex = Math.max(0, Math.min(MIN_PERCENTS.length - 1, index));
  }

  CallTreeRows tree() {
    return tree;
  }

  FlameLayout flame() {
    return flame;
  }

  List<OwnerRow> owners() {
    return owners;
  }

  List<HotRow> hot() {
    return hot;
  }

  List<ThreadRow> threads() {
    return threads;
  }

  /** True once the view's data arrived, even when it holds no rows. */
  boolean loaded(View which) {
    switch (which) {
      case HOT:
        return hotSource != null;
      case OWNERS:
        return ownersSource != null;
      case THREADS:
        return threadsSource != null;
      default:
        return tree.source() != null;
    }
  }

  /** Rows of {@code which}. */
  int size(View which) {
    switch (which) {
      case HOT:
        return hot.size();
      case OWNERS:
        return owners.size();
      case THREADS:
        return threads.size();
      case FLAME:
        return flame.size();
      default:
        return tree.size();
    }
  }

  /** Forgets every source, as when the profile shown changes. */
  void clear() {
    ownersSource = null;
    hotSource = null;
    threadsSource = null;
    owners.clear();
    hot.clear();
    threads.clear();
    tree.tree(null);
    flame.tree(null, 32);
    dirty = true;
  }

  /** Data for the lists; any may be null while it loads. Identical objects are not reformatted. */
  void data(ProfileDtos.Owners ownersValue, ProfileDtos.Hot hotValue, ProfileDtos.Tree treeValue) {
    if (ownersValue != null && ownersValue != ownersSource) {
      ownersSource = ownersValue;
      rebuildOwners();
    }
    if (hotValue != null && (hotValue != hotSource || !same(owner, hotOwner))) {
      hotSource = hotValue;
      rebuildHot();
    }
    if (treeValue != null && tree.tree(treeValue)) {
      dirty = true;
    }
  }

  void threads(ProfileDtos.Threads value) {
    if (value == null || value == threadsSource) {
      return;
    }
    threadsSource = value;
    threads.clear();
    if (value.threads() != null) {
      for (ProfileDtos.ThreadSamples thread : value.threads()) {
        if (thread.samples() > 0L) {
          threads.add(new ThreadRow(thread));
        }
      }
    }
    dirty = true;
  }

  /** Lays the flame out for {@code rows} rows of bars. */
  void flameRows(int rows) {
    if (flame.tree(tree.source(), Math.max(1, rows))) {
      dirty = true;
    }
  }

  void toggle(int row) {
    tree.toggle(row);
    dirty = true;
  }

  boolean expand(int row, boolean open) {
    boolean changed = tree.expand(row, open);
    dirty |= changed;
    return changed;
  }

  /** Re-roots the flame on {@code bar}, or back on the whole tree for -1. */
  void focusFlame(int bar) {
    flame.focus(bar);
    dirty = true;
  }

  void selectTree(int row) {
    if (row >= 0 && row < tree.size()) {
      CallTreeRows.Row picked = tree.row(row);
      focusKey = picked.key;
      focusMethod = picked.node.method();
      dirty = true;
    }
  }

  void selectHot(int row) {
    if (row >= 0 && row < hot.size()) {
      focusKey = null;
      focusMethod = hot.get(row).fullMethod;
      dirty = true;
    }
  }

  void selectBar(int bar) {
    if (bar >= 0 && bar < flame.size()) {
      FlameLayout.Bar picked = flame.bar(bar);
      focusKey = picked.key;
      focusMethod = picked.node.method();
      tree.reveal(picked.key);
      dirty = true;
    }
  }

  void selectOwner(int row) {
    if (row >= 0 && row < owners.size()) {
      focusOwner = owners.get(row).id;
      dirty = true;
    }
  }

  void selectThread(int row) {
    if (row >= 0 && row < threads.size()) {
      focusThread = threads.get(row).name;
      dirty = true;
    }
  }

  /** Selects row {@code row} of {@code which}. */
  void select(View which, int row) {
    switch (which) {
      case HOT:
        selectHot(row);
        break;
      case OWNERS:
        selectOwner(row);
        break;
      case THREADS:
        selectThread(row);
        break;
      case FLAME:
        selectBar(row);
        break;
      default:
        selectTree(row);
        break;
    }
  }

  /** The selected row of {@code which}, or -1. */
  int selected(View which) {
    sync();
    switch (which) {
      case HOT:
        return hotSelected;
      case OWNERS:
        return ownerSelected;
      case THREADS:
        return threadSelected;
      case FLAME:
        return barSelected;
      default:
        return treeSelected;
    }
  }

  /** The row of {@code which} at {@code index} as an inspector detail, or null. */
  Detail detail(View which, int index) {
    if (index < 0 || index >= size(which)) {
      return null;
    }
    switch (which) {
      case HOT:
        return hot.get(index);
      case OWNERS:
        return owners.get(index);
      case THREADS:
        return threads.get(index);
      case FLAME:
        return flame.bar(index);
      default:
        return tree.row(index);
    }
  }

  private void sync() {
    if (!dirty) {
      return;
    }
    dirty = false;
    treeSelected = tree.index(focusKey);
    barSelected = focusKey == null ? flame.widest(focusMethod) : flame.index(focusKey);
    if (barSelected < 0 && focusKey != null) {
      barSelected = flame.widest(focusMethod);
    }
    hotSelected = -1;
    for (int index = 0; index < hot.size() && focusMethod != null; index++) {
      if (focusMethod.equals(hot.get(index).fullMethod)) {
        hotSelected = index;
        break;
      }
    }
    ownerSelected = -1;
    for (int index = 0; index < owners.size() && focusOwner != null; index++) {
      if (focusOwner.equals(owners.get(index).id)) {
        ownerSelected = index;
        break;
      }
    }
    threadSelected = -1;
    for (int index = 0; index < threads.size() && focusThread != null; index++) {
      if (focusThread.equals(threads.get(index).name)) {
        threadSelected = index;
        break;
      }
    }
  }

  /** An owner's series rank, negative when it is not ranked. */
  int rank(String ownerId) {
    Integer rank = ranks.get(ownerId);
    return rank == null ? -1 : rank;
  }

  private void rebuildOwners() {
    owners.clear();
    ranks.clear();
    long samples = ownersSource.samples();
    if (ownersSource.owners() != null) {
      for (ProfileDtos.OwnerRank rank : ownersSource.owners()) {
        int index = owners.size();
        ranks.put(rank.id(), index);
        ownerNames.put(rank.id(), rank.name() == null ? rank.id() : rank.name());
        owners.add(new OwnerRow(rank, index, samples));
      }
    }
    flame.refresh();
    dirty = true;
  }

  private void rebuildHot() {
    hot.clear();
    hotOwner = owner;
    if (hotSource.methods() != null) {
      long samples = hotSource.samples();
      for (ProfileDtos.HotMethod method : hotSource.methods()) {
        if (owner == null || owner.equals(method.owner())) {
          hot.add(new HotRow(method, samples));
        }
      }
    }
    dirty = true;
  }

  private static boolean same(String a, String b) {
    return a == null ? b == null : a.equals(b);
  }

  enum View {
    HOT("hot"),
    TREE("tree"),
    OWNERS("owners"),
    THREADS("threads"),
    FLAME("flame");

    final String id;

    View(String id) {
      this.id = id;
    }

    static View of(String id) {
      for (View value : values()) {
        if (value.id.equals(id)) {
          return value;
        }
      }
      return null;
    }
  }

  static final class OwnerRow implements Detail {
    final String id;
    final String name;
    final String samples;
    final String percent;
    final String top;
    final float share;
    final int rank;

    OwnerRow(ProfileDtos.OwnerRank rank, int index, long total) {
      this.id = rank.id();
      this.name = rank.name() == null ? rank.id() : rank.name();
      this.samples = Format.count(rank.samples());
      this.percent = Format.percent(rank.percent());
      this.top = rank.top() == null || rank.top().isEmpty() ? Tokens.MISSING : Format.method(rank.top().get(0).method());
      this.share = total <= 0L ? 0.0F : (float) rank.samples() / total;
      this.rank = index;
    }

    @Override
    public String title() {
      return name;
    }

    @Override
    public void facts(Detail.Sink facts, TraceWords words) {
      facts.add(words.samples, samples);
      facts.add(words.share, percent);
      facts.add(words.top, top);
    }
  }

  static final class ThreadRow implements Detail {
    final String name;
    final String state;
    final String samples;
    final String percent;
    final float share;

    ThreadRow(ProfileDtos.ThreadSamples thread) {
      this.name = thread.name() == null ? Tokens.MISSING : thread.name();
      this.state = thread.state() == null ? Tokens.MISSING : thread.state();
      this.samples = Format.count(thread.samples());
      this.percent = Format.percent(thread.percent());
      this.share = (float) (thread.percent() / 100.0D);
    }

    @Override
    public String title() {
      return name;
    }

    @Override
    public void facts(Detail.Sink facts, TraceWords words) {
      facts.add(words.samples, samples);
      facts.add(words.share, percent);
      facts.add(words.state, state);
    }
  }

  static final class HotRow implements Detail {
    final String fullMethod;
    final String method;
    final String owner;
    final String ownerName;
    final String self;
    final String total;
    final String count;
    final float selfShare;

    HotRow(ProfileDtos.HotMethod method, long samples) {
      this.fullMethod = method.method();
      this.method = Format.method(method.method());
      this.owner = method.owner();
      this.ownerName = method.ownerName() == null ? method.owner() : method.ownerName();
      this.self = Format.percent(method.selfPercent());
      this.total = Format.percent(method.totalPercent());
      this.count = Format.count(method.total());
      this.selfShare = samples <= 0L ? 0.0F : (float) method.self() / samples;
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
