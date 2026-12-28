import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/error_text.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/operate_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/control_item.dart';
import '../../model/world_settings.dart';
import '../../state/edits.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'feature_rows.dart';
import 'knob_field.dart';
import 'tuning_model.dart';
import 'worlds_model.dart';

/// How much tick time each world may use.
class WorldLimits extends StatelessWidget {
  const WorldLimits(this.model, {super.key});

  final TuningModel model;

  @override
  Widget build(BuildContext context) {
    final WorldsModel worlds = model.worlds;
    return LoadArea(
      source: worlds.worlds,
      loading: reactorText(OperateText.worldsLoading),
      failed: reactorText(SharedText.worldsLoadFailed),
      isEmpty: () => worlds.worlds.worlds.isEmpty,
      empty: (BuildContext _) =>
          WorkEmpty(title: reactorText(OperateText.worldOverridesNoWorlds)),
      builder: (BuildContext context) => GrantBuilder(
        server: model.server,
        need: Need.operate,
        builder: (BuildContext context, Grant grant) =>
            Follow<(int, ControlItem?, List<WorldSettings>)>(
              of: <Watchable>[worlds, worlds.worlds, model.server.features],
              // The list is another one after each change of a limit.
              pick: () =>
                  (worlds.version, worlds.feature, worlds.worlds.worlds),
              builder:
                  (
                    BuildContext context,
                    (int, ControlItem?, List<WorldSettings>) now,
                  ) => PlaceScroll(
                    id: 'tuning-worlds',
                    width: settingsWidth,
                    child: StyledBox(
                      children: <Widget>[
                        if (now.$2 case final ControlItem feature
                            when !feature.enabled)
                          _Unwatched(model, feature, grant),
                        StyledBox(
                          semantics: BoxSemantics(
                            role: BoxRole.group,
                            label: reactorText(OperateText.worldsTab),
                          ),
                          styles: const <BoxStyle>[WorldLimitRow.table],
                          children: <Widget>[
                            const WorldLimitHead(),
                            for (final (int index, WorldSettings world)
                                in now.$3.indexed)
                              WorldLimitRow(
                                worlds,
                                world,
                                grant: grant,
                                odd: index.isOdd,
                                key: ValueKey<String>(world.name),
                              ),
                          ],
                        ),
                        if (now.$2 case final ControlItem feature)
                          _Defaults(model, feature),
                      ],
                    ),
                  ),
            ),
      ),
    );
  }
}

/// Says that the limits do nothing for now, and changes that.
class _Unwatched extends StatelessWidget {
  const _Unwatched(this.model, this.feature, this.grant);

  final TuningModel model;
  final ControlItem feature;
  final Grant grant;

  static const BoxStyle _row = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    align: BoxAlign.center,
    columnGap: Length.px(8),
    rowGap: Length.px(6),
    padding: Insets.symmetric(horizontal: Length.px(8), vertical: Length.px(6)),
    margin: Insets.only(bottom: Length.px(8)),
    corners: BoxCorners.all(Length.px(4)),
  );
  static const BoxStyle _text = BoxStyle(
    grow: 1,
    basis: Length.px(200),
    minWidth: Length.zero,
    leading: 1.45,
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final String on = reactorText(OperateText.worldsTurnOn);
    return StyledBox(
      semantics: const BoxSemantics(role: BoxRole.status),
      styles: <BoxStyle>[
        _row,
        BoxStyle(background: c.groundOf(WorkTone.warning)),
      ],
      children: <Widget>[
        Icon.catalogue(
          ArcaneIcon.triangleAlert,
          size: IconSize.sm,
          tint: c.warning,
        ),
        StyledBox.text(
          reactorText(OperateText.worldsUnwatched, <String, Object?>{
            'feature': feature.name,
          }),
          styles: const <BoxStyle>[_text],
        ),
        Gated(
          grant: grant,
          label: on,
          builder: (bool enabled) => Button.outline(
            label: on,
            disabled: !enabled,
            onPressed: () => model.features
                .toggle(FeatureRow(feature, tweak: false), true)
                .ignore(),
          ),
        ),
      ],
    );
  }
}

class _Defaults extends StatelessWidget {
  const _Defaults(this.model, this.feature);

  final TuningModel model;
  final ControlItem feature;

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[
      BoxStyle(
        display: BoxDisplay.flex,
        wrap: true,
        align: BoxAlign.center,
        columnGap: Length.px(4),
        padding: Insets.symmetric(
          horizontal: Length.px(8),
          vertical: Length.px(12),
        ),
      ),
    ],
    children: <Widget>[
      StyledBox.text(
        reactorText(OperateText.worldsDefaults),
        styles: <BoxStyle>[BoxStyle(color: WorkColors.of(context).muted)],
      ),
      Button.link(label: feature.name, onPressed: model.showDefaults),
    ],
  );
}

abstract final class _Grid {
  static const String container = 'world-limits';

  /// With the place for the arrow beside it.
  static const Length _field = Length.px(158);
  static const BoxWhen narrow = BoxWhen.boxAtMost(
    Length.px(640),
    container: container,
  );
  static const BoxStyle row = BoxStyle(
    display: BoxDisplay.grid,
    columns: <Track>[
      Track.share(2, min: Length.px(100)),
      Track.share(1, min: Length.px(90)),
      Track.sized(_field),
      Track.sized(_field),
      Track.sized(_field),
    ],
    columnGap: Length.px(10),
    align: BoxAlign.start,
    padding: Insets.symmetric(horizontal: Length.px(8), vertical: Length.px(4)),
    on: <BoxOn>[
      BoxOn(
        narrow,
        BoxStyle(
          columns: <Track>[
            Track.share(1, min: Length.zero),
            Track.share(1, min: Length.zero),
          ],
          rowGap: Length.px(4),
          padding: Insets.symmetric(
            horizontal: Length.px(8),
            vertical: Length.px(8),
          ),
        ),
      ),
    ],
  );
  static const BoxStyle cell = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    minHeight: Length.px(WorkSize.row),
    minWidth: Length.zero,
  );
}

/// The names of the columns, where there are any.
class WorldLimitHead extends StatelessWidget {
  const WorldLimitHead({super.key});

  static const BoxStyle _words = BoxStyle(
    align: BoxAlign.center,
    minHeight: Length.px(WorkSize.row),
    padding: Insets.symmetric(horizontal: Length.px(8)),
    fontSize: Length.rem(.75),
    on: <BoxOn>[BoxOn(_Grid.narrow, BoxStyle(display: BoxDisplay.none))],
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    return StyledBox(
      semantics: BoxSemantics.decoration,
      styles: <BoxStyle>[
        _Grid.row,
        _words,
        BoxStyle(
          color: c.muted,
          border: BoxLines.only(bottom: BoxLine(1, c.divider)),
        ),
      ],
      children: <Widget>[
        StyledBox.text(reactorText(OperateText.worldsColumnWorld)),
        StyledBox.text(reactorText(SharedText.commonState)),
        for (final WorldLimit limit in WorldLimitRow.order)
          StyledBox.text(WorldLimitRow.words(limit)),
      ],
    );
  }
}

/// A world, how it does and its three limits.
class WorldLimitRow extends StatelessWidget {
  const WorldLimitRow(
    this.model,
    this.world, {
    required this.grant,
    required this.odd,
    super.key,
  });

  final WorldsModel model;
  final WorldSettings world;
  final Grant grant;

  /// Whether it lies on a stripe.
  final bool odd;

  static const List<WorldLimit> order = <WorldLimit>[
    WorldLimit.budget,
    WorldLimit.panic,
    WorldLimit.release,
  ];

  static const BoxStyle table = BoxStyle(container: _Grid.container);

  static String words(WorldLimit limit) => reactorText(switch (limit) {
    WorldLimit.budget => SharedText.commonBudget,
    WorldLimit.panic => SharedText.pressurePanic,
    WorldLimit.release => OperateText.worldsRelease,
  });

  static const BoxStyle _state = BoxStyle(
    on: <BoxOn>[BoxOn(_Grid.narrow, BoxStyle(justify: BoxAlign.end))],
  );
  static const BoxStyle _rounded = BoxStyle(
    corners: BoxCorners.all(Length.px(4)),
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final bool watched = model.watched;
    final (String state, WorkTone tone) = !watched
        ? (reactorText(OperateText.worldsNotWatched), WorkTone.neutral)
        : switch (world.pressureMode) {
            PressureMode.normal => (
              reactorText(SharedText.pressureNormal),
              WorkTone.neutral,
            ),
            PressureMode.pressure => (
              reactorText(SharedText.pressurePressure),
              WorkTone.warning,
            ),
            PressureMode.panic => (
              reactorText(SharedText.pressurePanic),
              WorkTone.problem,
            ),
          };
    return StyledBox(
      semantics: BoxSemantics(role: BoxRole.group, label: world.name),
      styles: <BoxStyle>[
        _Grid.row,
        _rounded,
        BoxStyle(background: c.row(0, odd: odd)),
      ],
      children: <Widget>[
        StyledBox(
          styles: const <BoxStyle>[_Grid.cell],
          children: <Widget>[
            StyledBox.text(
              world.name,
              reading: BoxReading.ofText,
              title: world.name,
              styles: const <BoxStyle>[oneLine],
            ),
          ],
        ),
        StyledBox(
          styles: <BoxStyle>[
            _Grid.cell,
            _state,
            BoxStyle(
              color: watched && tone != WorkTone.neutral
                  ? c.inkOf(tone)
                  : c.muted,
            ),
          ],
          children: <Widget>[TextRun(state)],
        ),
        for (final WorldLimit limit in order)
          _LimitField(model, world, limit, grant),
      ],
    );
  }
}

class _LimitField extends StatelessWidget {
  const _LimitField(this.model, this.world, this.limit, this.grant);

  final WorldsModel model;
  final WorldSettings world;
  final WorldLimit limit;
  final Grant grant;

  static const BoxStyle _cell = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(2),
    minWidth: Length.zero,
    on: <BoxOn>[BoxOn(_Grid.narrow, BoxStyle(column: GridSpan(2)))],
  );
  static const BoxStyle _line = BoxStyle(
    display: BoxDisplay.flex,
    align: BoxAlign.center,
    columnGap: Length.px(4),
  );
  static const BoxStyle _name = BoxStyle(
    display: BoxDisplay.none,
    grow: 1,
    on: <BoxOn>[BoxOn(_Grid.narrow, BoxStyle(display: BoxDisplay.block))],
  );
  static const BoxStyle _field = BoxStyle(
    grow: 1,
    minWidth: Length.zero,
    on: <BoxOn>[BoxOn(_Grid.narrow, BoxStyle(grow: 0, width: Length.px(178)))],
  );
  static const BoxStyle _marked = BoxStyle(
    maxWidth: Length.px(130),
    corners: BoxCorners.all(Length.px(4)),
    outlineGap: -1,
  );
  static const BoxStyle _note = BoxStyle(
    fontSize: Length.rem(.75),
    leading: 1.35,
  );

  @override
  Widget build(BuildContext context) {
    final WorkColors c = WorkColors.of(context);
    final String name = WorldLimitRow.words(limit);
    final StagedEdit? edit = model.editOf(world, limit);
    final LimitFault? fault = world.fault;
    final String id = 'limit-${world.name}-${limit.name}';
    final String? wrong =
        model.wrongOf(world, limit) ??
        (fault != null && fault.limit == limit
            ? reactorText(
                limit == WorldLimit.panic
                    ? OperateText.worldsAboveBudget
                    : OperateText.worldsBelowBudget,
                <String, Object?>{
                  'value': '${WorkNumber.write(fault.budget)} ms',
                },
              )
            : switch (edit?.error) {
                final Object error => fullReactorError(error),
                null => null,
              });
    final String label = '$name, ${world.name}';
    return StyledBox(
      styles: const <BoxStyle>[_cell],
      children: <Widget>[
        StyledBox(
          styles: const <BoxStyle>[_line],
          children: <Widget>[
            StyledBox.text(
              name,
              semantics: BoxSemantics.decoration,
              styles: const <BoxStyle>[_name],
            ),
            StyledBox(
              styles: const <BoxStyle>[_field],
              children: <Widget>[
                FieldLine(
                  undo: '${reactorText(SharedText.frameUndo)} $label',
                  onUndo: edit == null ? null : () => model.undo(world, limit),
                  width: 130,
                  // The field itself takes no description and no mark, so the
                  // box around it has both.
                  child: StyledBox(
                    semantics: wrong == null
                        ? const BoxSemantics()
                        : BoxSemantics(
                            role: BoxRole.group,
                            label: label,
                            describedBy: '$id-problem',
                          ),
                    styles: <BoxStyle>[
                      if (wrong != null) _marked,
                      if (wrong != null)
                        BoxStyle(outline: BoxLine(1, c.problem)),
                    ],
                    children: <Widget>[
                      Gated(
                        grant: grant,
                        label: label,
                        builder: (bool enabled) => WorkNumber(
                          id: id,
                          label: label,
                          value: limit.of(world),
                          min: 0,
                          unit: 'ms',
                          width: 130,
                          required: true,
                          live: true,
                          disabled: !enabled,
                          words: numberWords(whole: false),
                          onProblem: (String? problem) =>
                              model.say(world, limit, problem),
                          onChanged: (double? value) {
                            if (value != null) model.write(world, limit, value);
                          },
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ],
        ),
        if (wrong != null)
          StyledBox.text(
            wrong,
            id: '$id-problem',
            semantics: const BoxSemantics(role: BoxRole.alert),
            styles: <BoxStyle>[
              _note,
              BoxStyle(color: c.problem),
            ],
          ),
        if (edit != null && edit.moved) ...<Widget>[
          StyledBox.text(
            reactorText(OperateText.settingMoved, <String, Object?>{
              'value':
                  '${WorkNumber.write(model.serverValue(world, limit))} ms',
            }),
            styles: <BoxStyle>[
              _note,
              BoxStyle(color: c.muted),
            ],
          ),
          Button.outline(
            label: reactorText(OperateText.settingTake),
            onPressed: () => model.undo(world, limit),
          ),
        ],
      ],
    );
  }
}
