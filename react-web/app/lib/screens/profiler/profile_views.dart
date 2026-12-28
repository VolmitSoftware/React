import 'package:arcane_ui/arcane_ui.dart';

import '../../routes/place.dart' show ProfileViewKind;
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'call_tree_view.dart';
import 'flame_graph.dart';
import 'method_table.dart';
import 'profile_source.dart';
import 'share_table.dart';
import 'thread_table.dart';

/// The chosen view of a profile, live or saved.
class ProfileViews extends StatelessWidget {
  const ProfileViews(this.source, {required this.empty, super.key});

  final ProfileSource source;

  /// Stands here while there are no samples.
  final Widget Function() empty;

  @override
  Widget build(BuildContext context) => Follow<(ProfileViewKind, bool, bool)>(
    of: <Watchable>[source],
    pick: () => (source.view, source.sampled, source.mods),
    builder: (BuildContext context, (ProfileViewKind, bool, bool) now) =>
        !now.$2
        ? empty()
        : switch (now.$1) {
            ProfileViewKind.plugins => ShareTable(source),
            ProfileViewKind.methods => MethodTable(source),
            ProfileViewKind.tree => CallTreeView(source),
            ProfileViewKind.flame => FlameGraph(source),
            ProfileViewKind.threads => ThreadTable(source),
          },
  );
}
