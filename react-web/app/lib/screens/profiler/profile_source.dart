import '../../model/call_tree.dart';
import '../../model/profiler.dart';
import '../../plot/share_bar.dart';
import '../../plot/share_layout.dart';
import '../../routes/place.dart' show ProfileViewKind;
import '../../state/notifier.dart';
import '../../state/server_identity.dart';

/// What the dock says more about.
sealed class ProfilePick {
  const ProfilePick();
}

final class PickedOwner extends ProfilePick {
  const PickedOwner(this.id);

  final String id;

  @override
  bool operator ==(Object other) => other is PickedOwner && other.id == id;

  @override
  int get hashCode => id.hashCode;
}

/// A method by its full name, wherever it is called from.
final class PickedMethod extends ProfilePick {
  const PickedMethod(this.method, {required this.owner, required this.plugin});

  final String method;

  /// The id of its plugin, and its name.
  final String owner;
  final String plugin;

  @override
  bool operator ==(Object other) =>
      other is PickedMethod && other.method == method;

  @override
  int get hashCode => method.hashCode;
}

/// A profile, of a sampler that runs or out of a snapshot, and what a person
/// has picked, typed and opened in it. The five views draw either.
abstract class ProfileSource extends Notifier {
  ProfileSource({
    required this._identity,
    required this.onView,
    required this.onDetails,
  }) {
    _identity.addListener(notifyListeners);
  }

  /// Says whether the server has plugins or mods, once it has answered.
  final ServerIdentity _identity;

  /// Leads to another view, also from the dock.
  final void Function(ProfileViewKind view) onView;

  /// Brings the dock on screen that says more about the pick.
  final void Function() onDetails;

  ProfileViewKind _view = ProfileViewKind.plugins;
  ProfilePick? _pick;
  String _methodQuery = '';
  String _methodOwner = '';
  String _treeQuery = '';
  String _flameQuery = '';
  Set<String>? _open;
  Set<String> _hot = const <String>{};
  Set<String> _unfolded = const <String>{};
  List<String> _zoom = const <String>[];
  String? _found;

  ProfilerOwners? _shared;
  List<SharePart> _parts = const <SharePart>[];
  ProfilerTree? _readable;
  List<ProfilerNode> _roots = const <ProfilerNode>[];
  int _samples = 0;

  /// Null until the first answer. The same object until something in it is
  /// another.
  ProfileData? get profile;

  /// The plugin whose part shows alone, by its id and its name.
  (String id, String name)? get only => null;

  /// Shows everything again. Null where nothing is narrowed.
  void Function()? get onAll => null;

  /// Whether the server calls them mods.
  bool get mods => _identity.modded;

  /// Whether there is anything to show.
  bool get sampled => switch (profile) {
    final ProfileData profile =>
      profile.status.samples > 0 ||
          profile.owners.samples > 0 ||
          roots.isNotEmpty,
    null => false,
  };

  ProfileViewKind get view => _view;

  set view(ProfileViewKind view) => _set(view != _view, () => _view = view);

  ProfilePick? get pick => _pick;

  set pick(ProfilePick? pick) => _set(pick != _pick, () => _pick = pick);

  String get methodQuery => _methodQuery;

  set methodQuery(String text) =>
      _set(text != _methodQuery, () => _methodQuery = text);

  /// The plugin that the list of methods is about, empty for all.
  String get methodOwner => _methodOwner;

  set methodOwner(String owner) =>
      _set(owner != _methodOwner, () => _methodOwner = owner);

  String get treeQuery => _treeQuery;

  set treeQuery(String text) =>
      _set(text != _treeQuery, () => _treeQuery = text);

  String get flameQuery => _flameQuery;

  set flameQuery(String text) =>
      _set(text != _flameQuery, () => _flameQuery = text);

  /// The plugins as the parts of one bar. A plugin has the colour of its part
  /// in every view.
  List<SharePart> get parts {
    final ProfilerOwners? owners = profile?.owners;
    if (!identical(owners, _shared)) {
      _shared = owners;
      _parts = shareParts(<ShareItem>[
        if (owners != null)
          for (final ProfilerOwner owner in owners.owners)
            ShareItem(
              owner.id,
              '${owner.name}, ${profilerPercentText(owner.percent)}',
              owner.samples.toDouble(),
            ),
      ]);
    }
    return _parts;
  }

  /// The part of the bar that [owner] is in.
  SharePart? partOf(String owner) {
    SharePart? rest;
    for (final SharePart part in parts) {
      if (part.id == owner) return part;
      if (part.id == SharePart.other) rest = part;
    }
    return rest;
  }

  /// The threads with everything under them, as the tree and the flame graph
  /// show them.
  List<ProfilerNode> get roots {
    _read();
    return _roots;
  }

  /// What a share of the tree is of.
  int get samples {
    _read();
    return _samples;
  }

  void _read() {
    final ProfilerTree? tree = profile?.tree;
    if (identical(tree, _readable)) return;
    _readable = tree;
    _roots = tree == null ? const <ProfilerNode>[] : readableRoots(tree);
    _samples = tree == null ? 0 : treeSamples(tree);
    _hot = hotPathKeys(_roots, samples: _samples);
  }

  /// The open rows of the tree: the hottest way down until a person opens or
  /// closes one.
  Set<String> get open {
    _read();
    return _open ?? _hot;
  }

  void setOpen(String key, bool open) {
    _open = _turned(this.open, key, open);
    notifyListeners();
  }

  void closeAll() {
    _open = const <String>{};
    _unfolded = const <String>{};
    notifyListeners();
  }

  /// Rows like "(12 frames)" whose frames show.
  Set<String> get unfolded => _unfolded;

  void setUnfolded(String key, bool unfolded) {
    _unfolded = _turned(_unfolded, key, unfolded);
    notifyListeners();
  }

  /// A set of its own for each change, so that a view sees that there is one.
  static Set<String> _turned(Set<String> keys, String key, bool within) =>
      <String>{
        for (final String each in keys)
          if (each != key) each,
        if (within) key,
      };

  /// The names of the frames down to the one that fills the flame graph. It
  /// holds across a refresh, where the places of the frames change.
  List<String> get zoom => _zoom;

  set zoom(List<String> names) {
    _zoom = List<String>.unmodifiable(names);
    notifyListeners();
  }

  /// The row that the tree was asked for. It is there once, for the tree that
  /// brings it on screen.
  String? takeFound() {
    final String? found = _found;
    _found = null;
    return found;
  }

  bool get finds => _found != null;

  /// Opens the tree where [method] takes the most time.
  void showInTree(String method) {
    final List<String>? way = hottestWay(roots, method);
    if (way == null) return;
    _treeQuery = '';
    _open = <String>{...open, ...way.take(way.length - 1)};
    _found = way.last;
    notifyListeners();
    onView(ProfileViewKind.tree);
  }

  /// Another tree has other rows.
  void forgetRows() {
    _open = null;
    _unfolded = const <String>{};
    _zoom = const <String>[];
    _found = null;
    _methodOwner = '';
  }

  void _set(bool changes, void Function() change) {
    if (!changes) return;
    change();
    notifyListeners();
  }

  @override
  void dispose() {
    if (disposed) return;
    _identity.removeListener(notifyListeners);
    super.dispose();
  }
}

/// The keys of the rows down to the busiest place of [method]. Null when it
/// is nowhere in the tree.
List<String>? hottestWay(List<ProfilerNode> roots, String method) {
  List<String>? best;
  int most = -1;
  void visit(ProfilerNode node, List<String> above) {
    final List<String> way = <String>[
      ...above,
      callTreeKey(above.isEmpty ? '' : above.last, node),
    ];
    if (node.total > most && node.method == method) {
      best = way;
      most = node.total;
    }
    // Nothing below has more samples than this frame.
    if (node.total <= most) return;
    for (final ProfilerNode child in node.children) {
      visit(child, way);
    }
  }

  for (final ProfilerNode root in roots) {
    visit(root, const <String>[]);
  }
  return best;
}

/// How much of [samples] the server spends in [method] and under it, from the
/// list of methods or, for one that is not in it, from the tree.
({double self, double total}) methodShare(ProfileData profile, String method) {
  for (final ProfilerHotMethod hot in profile.hot.methods) {
    if (hot.method == method) {
      return (self: hot.selfPercent, total: hot.totalPercent);
    }
  }
  int self = 0;
  int total = 0;
  void visit(ProfilerNode node, bool within) {
    final bool here = node.method == method;
    if (here) {
      self += node.self;
      // A method that calls itself is counted once.
      if (!within) total += node.total;
    }
    for (final ProfilerNode child in node.children) {
      visit(child, within || here);
    }
  }

  for (final ProfilerNode root in profile.tree.roots) {
    visit(root, false);
  }
  final int samples = treeSamples(profile.tree);
  double share(int part) => samples <= 0 ? 0 : part * 100 / samples;
  return (self: share(self), total: share(total));
}

/// A profile out of a snapshot. It never changes.
final class SavedProfile extends ProfileSource {
  SavedProfile(
    this.profile, {
    required super.identity,
    required super.onView,
    required super.onDetails,
  });

  @override
  final ProfileData profile;
}
