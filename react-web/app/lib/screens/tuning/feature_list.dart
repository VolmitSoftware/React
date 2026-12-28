import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'feature_row_view.dart';
import 'feature_rows.dart';
import 'features_model.dart';
import 'setting_row.dart';
import 'tuning_model.dart';

/// Features and tweaks in one list, by the category that the server gives
/// them.
class FeatureList extends StatelessWidget {
  const FeatureList(this.model, {super.key});

  final TuningModel model;

  @override
  Widget build(BuildContext context) {
    final FeaturesModel features = model.features;
    final ReactConsole console = model.console;
    return LoadArea(
      source: features.loads,
      loading: reactorText(OperateText.optimizationLoading),
      failed: reactorText(OperateText.featuresLoadFailed),
      isEmpty: () => features.loads.hasValue && features.count == 0,
      empty: (BuildContext _) =>
          WorkEmpty(title: reactorText(OperateText.optimizationNoneAvailable)),
      builder: (BuildContext context) => Follow<(int, String?, bool)>(
        of: <Watchable>[
          features,
          console.frame,
          ...grantSources(console, model.server),
        ],
        pick: () => (
          features.version,
          switch (features.grant) {
            Allowed() => null,
            Refused(:final String reason) => reason,
          },
          console.frame.fit == FrameFit.phone,
        ),
        builder: (BuildContext context, (int, String?, bool) now) =>
            PlaceScroll(
              id: 'tuning-list',
              child: features.groups.isEmpty ? _none() : _list(now),
            ),
      ),
    );
  }

  Widget _none() => NoneFound(
    model.query,
    title: model.query.trim().isEmpty
        ? reactorText(OperateText.featuresNoneOfKind)
        : null,
    searchId: 'tuning-search',
    clear: model.showAll,
  );

  Widget _list((int, String?, bool) now) {
    final (int version, String? reason, bool phone) = now;
    final FeaturesModel features = model.features;
    final Grant grant = reason == null ? const Allowed() : Refused(reason);
    return WorkColumns(
      heights: <int>[
        for (final FeatureGroup group in features.groups)
          features.isFolded(group) ? 1 : group.rows.length + 1,
      ],
      children: <Widget>[
        for (final FeatureGroup group in features.groups)
          WorkList(
            key: ValueKey<String>(group.category),
            label: group.category,
            onKey: (KeyPress press, String id) => _onKey(press, id, grant),
            children: <Widget>[
              WorkRow(
                key: ValueKey<String>('group ${group.category}'),
                id: 'group-${group.category}',
                name: group.category,
                content: StyledBox.text(
                  group.category,
                  styles: <BoxStyle>[_groupName],
                ),
                expanded: !features.isFolded(group),
                onTap: () => features.toggleFold(group),
                marks: <Widget>[
                  if (group.moved && features.isFolded(group))
                    const MovedMark(),
                  LeadText(
                    reactorText(OperateText.featuresOnOf, <String, Object?>{
                      'on': group.on,
                      'count': group.rows.length,
                    }),
                    quiet: true,
                  ),
                ],
              ),
              if (!features.isFolded(group))
                for (final (int index, FeatureRow row) in group.rows.indexed)
                  _row(row, grant, version, phone: phone, odd: index.isOdd),
            ],
          ),
      ],
    );
  }

  Widget _row(
    FeatureRow row,
    Grant grant,
    int version, {
    required bool phone,
    required bool odd,
  }) {
    final bool unfolds = row.item.knobs.isNotEmpty;
    final bool open = unfolds && model.features.isOpen(row);
    return WorkMemo(
      key: ValueKey<String>(row.key),
      inputs: (
        row.item,
        row.edits,
        row.moved,
        unfolds,
        phone,
        odd,
        // The settings follow the server and each edit.
        open ? version : -1,
        switch (grant) {
          Allowed() => null,
          Refused(:final String reason) => reason,
        },
      ),
      builder: () => FeatureRowView(
        model.features,
        row,
        grant: grant,
        unfolds: unfolds,
        open: open,
        phone: phone,
        odd: odd,
      ),
    );
  }

  /// Space switches a row, where Enter opens it.
  bool _onKey(KeyPress press, String id, Grant grant) {
    if (press.key != BoxKey.space || grant is! Allowed) return false;
    for (final FeatureRow row in model.features.shown) {
      if (FeatureRowView.idOf(row) != id) continue;
      model.features.toggle(row, !row.item.enabled).ignore();
      return true;
    }
    return false;
  }

  static final BoxStyle _groupName = const BoxStyle(weight: 600).under(oneLine);
}
