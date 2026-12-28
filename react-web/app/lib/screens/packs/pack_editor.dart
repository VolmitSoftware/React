import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/plugin_api_pack.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'pack_model.dart';
import 'pack_text.dart';
import 'pack_words.dart';

/// The text of a pack between the facts about it and what is wrong with it.
class PackEditor extends StatelessWidget {
  const PackEditor(this.model, {super.key});

  final PackModel model;

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    grow: 1,
    minHeight: Length.zero,
    minWidth: Length.zero,
  );

  @override
  Widget build(BuildContext context) => Follow<_Case>(
    of: <Watchable>[model],
    pick: () => model.refused
        ? _Case.refused
        : model.unknown
        ? _Case.unknown
        : model.waits
        ? _Case.waits
        : _Case.text,
    builder: (BuildContext context, _Case now) => switch (now) {
      _Case.refused => NotAllowed(reactorText(OperateText.packsNeedRole)),
      _Case.unknown => WorkEmpty(
        title: reactorText(OperateText.packUnknown, <String, Object?>{
          'pack': model.id,
        }),
        actions: <Widget>[
          Button.outline(
            label: reactorText(SharedText.pagePluginsApiPacks),
            onPressed: () =>
                model.console.route.back(PacksPlace(model.server.serverId)),
          ),
        ],
      ),
      _Case.waits => LoadArea(
        source: model.packs,
        loading: reactorText(OperateText.pluginApiLoading),
        failed: reactorText(OperateText.pluginApiLoadFailed),
        builder: (BuildContext _) => nothing,
      ),
      _Case.text => StyledBox(
        styles: const <BoxStyle>[_column],
        children: <Widget>[_Facts(model), _Text(model), _Verdict(model)],
      ),
    },
  );
}

enum _Case { refused, unknown, waits, text }

class _Text extends StatelessWidget {
  const _Text(this.model);

  final PackModel model;

  @override
  Widget build(BuildContext context) => Follow<(String, String, Object?)>(
    of: <Watchable>[model],
    pick: () => (model.id, model.text, (model.verdict, model.problemPlace)),
    builder: (BuildContext context, (String, String, Object?) now) {
      final PackVerdict? verdict = model.verdict;
      return WorkCode(
        // Each pack has its own caret and its own steps back.
        key: ValueKey<String>(now.$1),
        id: PackModel.fieldId,
        semantics: BoxSemantics(
          invalid: verdict?.valid == false,
          describedBy: verdict == null ? null : _Verdict.wordsId,
        ),
        label: reactorText(OperateText.pluginApiContent),
        text: now.$2,
        control: model.caret,
        coloring: tomlColoring,
        checked: now.$2,
        problems: switch (model.problemPlace) {
          (:final int line, :final int? column) => <WorkProblem>[
            WorkProblem.at(verdict!.words, line: line, column: column),
          ],
          null => const <WorkProblem>[],
        },
        onChanged: model.write,
        words: WorkCodeWords(
          leave: reactorText(OperateText.codeLeave),
          find: reactorText(OperateText.codeFind),
          next: reactorText(OperateText.codeNext),
          previous: reactorText(OperateText.codePrevious),
          close: reactorText(SharedText.frameClose),
          nothing: reactorText(OperateText.codeNothing),
          found: (int at, int count) => reactorText(
            OperateText.featuresOnOf,
            <String, Object?>{'on': at, 'count': count},
          ),
        ),
      );
    },
  );
}

/// What the server knows about the pack.
class _Facts extends StatelessWidget {
  const _Facts(this.model);

  final PackModel model;

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    align: BoxAlign.center,
    columnGap: Length.px(18),
    rowGap: Length.px(2),
    padding: Insets.symmetric(
      horizontal: Length.px(12),
      vertical: Length.px(6),
    ),
    shrink: 0,
  );
  static const BoxStyle _fact = BoxStyle(
    display: BoxDisplay.flex,
    columnGap: Length.px(6),
    minWidth: Length.zero,
    wordBreaking: WordBreaking.anywhere,
  );
  static const BoxStyle _full = BoxStyle(basis: Length.full);

  @override
  Widget build(BuildContext context) => Follow<PluginApiPack?>(
    of: <Watchable>[model],
    pick: () => model.pack,
    builder: (BuildContext context, PluginApiPack? pack) {
      if (pack == null) return nothing;
      final WorkColors c = WorkColors.of(context);
      final WorkTone tone = packTone(pack.state);
      final List<(String, String, WorkTone)> facts =
          <(String, String, WorkTone)>[
            (
              reactorText(SharedText.commonState),
              packStateText(pack.state),
              isTrouble(tone) ? tone : WorkTone.neutral,
            ),
            (
              reactorText(OperateText.pluginApiTarget),
              <String>[
                pack.targetPlugin,
                pack.targetVersion,
              ].where((String part) => part.isNotEmpty).join(' '),
              WorkTone.neutral,
            ),
            (
              reactorText(SharedText.metricsTitle),
              packMetricsText(pack),
              WorkTone.neutral,
            ),
            (
              reactorText(OperateText.ownersVersion),
              pack.version,
              WorkTone.neutral,
            ),
            (
              reactorText(OperateText.packAuthors),
              pack.authors.join(', '),
              WorkTone.neutral,
            ),
            (
              reactorText(OperateText.packFile),
              pack.fileName,
              WorkTone.neutral,
            ),
          ];
      return StyledBox(
        styles: <BoxStyle>[
          _line,
          BoxStyle(border: BoxLines.only(bottom: BoxLine(1, c.divider))),
        ],
        children: <Widget>[
          for (final (String name, String value, WorkTone tone) in facts)
            if (value.trim().isNotEmpty)
              StyledBox(
                styles: const <BoxStyle>[_fact],
                children: <Widget>[
                  StyledBox.text(
                    name,
                    styles: <BoxStyle>[BoxStyle(color: c.muted)],
                  ),
                  StyledBox.text(
                    value,
                    reading: sideFor(context, value),
                    styles: <BoxStyle>[
                      if (tone != WorkTone.neutral)
                        BoxStyle(color: c.inkOf(tone)),
                    ],
                  ),
                ],
              ),
          if (packNote(pack) case final String note)
            StyledBox.text(
              note,
              styles: <BoxStyle>[
                _full,
                BoxStyle(color: c.muted),
              ],
            ),
        ],
      );
    },
  );
}

/// What the check says. It is there without words as well, because a screen
/// reader hears only a line that it knows already.
class _Verdict extends StatelessWidget {
  const _Verdict(this.model);

  final PackModel model;

  static const String wordsId = 'pack-verdict';

  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    minHeight: Length.px(34),
    padding: Insets.symmetric(
      horizontal: Length.px(12),
      vertical: Length.px(4),
    ),
    shrink: 0,
  );
  static const BoxStyle _words = BoxStyle(
    minWidth: Length.zero,
    wordBreaking: WordBreaking.anywhere,
  );

  @override
  Widget build(BuildContext context) => Follow<(PackVerdict?, int?)>(
    of: <Watchable>[model],
    pick: () => (model.verdict, model.problemPlace?.line),
    builder: (BuildContext context, (PackVerdict?, int?) now) {
      final WorkColors c = WorkColors.of(context);
      final (PackVerdict? verdict, int? line) = now;
      final WorkTone tone = verdict?.valid ?? true
          ? WorkTone.success
          : WorkTone.problem;
      return StyledBox(
        semantics: const BoxSemantics(role: BoxRole.status),
        styles: <BoxStyle>[
          if (verdict != null) ...<BoxStyle>[
            _line,
            BoxStyle(border: BoxLines.only(top: BoxLine(1, c.divider))),
          ],
        ],
        children: <Widget>[
          if (verdict != null) ...<Widget>[
            Icon.catalogue(
              verdict.valid ? ArcaneIcon.circleCheck : ArcaneIcon.octagonAlert,
              size: IconSize.sm,
              tint: c.inkOf(tone),
            ),
            StyledBox.text(
              verdict.words,
              id: wordsId,
              styles: <BoxStyle>[
                _words,
                BoxStyle(color: c.inkOf(tone)),
              ],
            ),
            if (line != null)
              Button.ghost(
                label: reactorText(OperateText.packGoToLine, <String, Object?>{
                  'line': line,
                }),
                onPressed: () => model.caret.goTo(line),
              ),
          ],
        ],
      );
    },
  );
}
