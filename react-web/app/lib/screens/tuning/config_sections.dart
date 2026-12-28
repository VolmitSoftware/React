import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../model/config_tree.dart';
import '../../model/knob.dart';
import '../../state/config_controller.dart';
import '../../state/edits.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'config_rows.dart';
import 'setting_row.dart';
import 'tuning_model.dart';

/// Every value of the configuration file, by its sections.
class ConfigSections extends StatelessWidget {
  const ConfigSections(this.model, {super.key});

  final TuningModel model;

  @override
  Widget build(BuildContext context) {
    final ConfigController config = model.config;
    return LoadArea(
      source: config,
      loading: reactorText(OperateText.configEditorLoading),
      failed: reactorText(OperateText.configLoadFailed),
      isEmpty: () => config.tree.sections.isEmpty,
      empty: (BuildContext _) =>
          WorkEmpty(title: reactorText(OperateText.configNoSections)),
      builder: (BuildContext context) => GrantBuilder(
        server: model.server,
        need: Need.administer,
        builder: (BuildContext context, Grant grant) => Follow<int>(
          of: <Watchable>[model],
          pick: () => model.version,
          builder: (BuildContext context, int _) {
            final List<ConfigSection> shown = configShown(
              config.tree,
              model.query,
            );
            return PlaceScroll(
              id: 'tuning-config',
              flush: true,
              child: shown.isEmpty
                  ? NoneFound(
                      model.query,
                      searchId: 'tuning-search',
                      clear: () => model.search(''),
                    )
                  : WorkColumns(
                      heights: <int>[
                        for (final ConfigSection section in shown)
                          model.isFolded(section.name)
                              ? 1
                              : section.nodes.length + 1,
                      ],
                      children: <Widget>[
                        for (final ConfigSection section in shown)
                          _section(section, grant),
                      ],
                    ),
            );
          },
        ),
      ),
    );
  }

  Widget _section(ConfigSection section, Grant grant) {
    final ConfigController config = model.config;
    final bool open = !model.isFolded(section.name);
    return WorkGroup(
      key: ValueKey<String>(section.name),
      id: 'config-${section.name}',
      label: sectionWords(section.name),
      open: open,
      onToggle: (bool _) => model.toggleSection(section.name),
      count: section.nodes.length,
      countLabel: (int count) => countedText(
        count,
        OperateText.featureOneSetting,
        OperateText.featureSettings,
      ),
      marks: <Widget>[
        if (!open &&
            section.nodes.any(
              (Knob node) => config.editOf(node.key)?.moved ?? false,
            ))
          const MovedMark(),
      ],
      builder: () => WorkProperties(
        children: <Widget>[
          for (final Knob node in section.nodes) _setting(node, grant),
        ],
      ),
    );
  }

  /// The file has hundreds of them, and a key changes one.
  Widget _setting(Knob node, Grant grant) {
    final ConfigController config = model.config;
    final StagedEdit? edit = config.editOf(node.key);
    return WorkMemo(
      key: ValueKey<String>(node.key),
      inputs: (
        node,
        edit,
        switch (grant) {
          Allowed() => null,
          Refused(:final String reason) => reason,
        },
      ),
      builder: () => SettingRow(
        Knob(
          key: node.key,
          label: settingWords(node),
          type: node.type,
          value: config.valueOf(node.key),
          options: node.options,
          doc: node.doc,
        ),
        id: 'config-${node.key}',
        grant: grant,
        edit: edit,
        server: node.value,
        onChanged: (Object? value) => config.edit(node.key, value),
        onUndo: () => config.unstage(node.key),
      ),
    );
  }
}
