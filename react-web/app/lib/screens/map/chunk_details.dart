import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/player_navigation.dart';
import '../../state/grants.dart';
import '../../state/notifier.dart';
import '../../state/polled.dart';
import '../../ui/ui.dart';
import 'cell_facts.dart';
import 'map_model.dart';

/// The dock of the map: the picked cell, the way there, and the colours.
class ChunkDetails extends StatelessWidget {
  const ChunkDetails(this.model, {super.key});

  final MapModel model;

  static const BoxStyle _column = BoxStyle(
    display: BoxDisplay.flex,
    direction: FlexDirection.column,
    rowGap: Length.px(8),
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    styles: const <BoxStyle>[_column],
    children: <Widget>[
      CellFacts(
        plane: model.plane,
        unit: () => model.unit,
        onCopy: model.copyPosition,
      ),
      if (model.players case final Polled<List<OnlinePlayerInfo>> players)
        _Teleport(model, players),
      MapLegend(plane: model.plane, unit: () => model.unit),
    ],
  );
}

/// Sends a player to the picked cell.
class _Teleport extends StatelessWidget {
  const _Teleport(this.model, this.players);

  final MapModel model;
  final Polled<List<OnlinePlayerInfo>> players;

  static const String _field = 'teleport-player';
  static const BoxStyle _action = BoxStyle(
    display: BoxDisplay.flex,
    padding: Insets.symmetric(vertical: Length.px(8), horizontal: Length.px(8)),
  );
  static const BoxStyle _note = BoxStyle(
    padding: Insets.symmetric(vertical: Length.px(6), horizontal: Length.px(8)),
  );

  @override
  Widget build(BuildContext context) => StyledBox(
    children: <Widget>[
      WorkHeading(reactorText(CodeText.heatmapTeleport), tag: BoxTag.h3),
      GrantBuilder(
        server: model.server,
        need: Need.teleport,
        builder: (BuildContext context, Grant grant) => switch (grant) {
          Refused(:final String reason) => _form(
            context,
            const <OnlinePlayerInfo>[],
            reason: reason,
          ),
          Allowed() =>
            Follow<(List<OnlinePlayerInfo>?, Object?, String?, bool, bool)>(
              of: <Watchable>[model, model.plane, players],
              pick: () => (
                players.value,
                players.hasValue ? null : players.error,
                model.player?.id,
                model.teleports,
                model.plane.picked != null,
              ),
              builder:
                  (
                    BuildContext context,
                    (List<OnlinePlayerInfo>?, Object?, String?, bool, bool) now,
                  ) => switch (now) {
                    (_, final Object error, _, _, _) => _failed(context, error),
                    (null, _, _, _, _) => _words(
                      context,
                      reactorText(CodeText.heatmapPlayersLoading),
                    ),
                    (final List<OnlinePlayerInfo> all, _, _, _, _)
                        when all.isEmpty =>
                      _words(
                        context,
                        reactorText(CodeText.heatmapNoOnlinePlayers),
                      ),
                    (
                      final List<OnlinePlayerInfo> all,
                      _,
                      _,
                      final bool busy,
                      final bool picked,
                    ) =>
                      _form(
                        context,
                        all,
                        busy: busy,
                        reason: picked
                            ? null
                            : reactorText(CodeText.mapPickCell),
                      ),
                  },
            ),
        },
      ),
    ],
  );

  Widget _words(BuildContext context, String text) => StyledBox.text(
    text,
    styles: <BoxStyle>[
      _note,
      BoxStyle(color: WorkColors.of(context).muted),
    ],
  );

  Widget _failed(BuildContext context, Object error) => FailedArea(
    title: reactorText(CodeText.mapPlayersFailed),
    error: error,
    retry: players.now,
  );

  Widget _form(
    BuildContext context,
    List<OnlinePlayerInfo> all, {
    bool busy = false,
    String? reason,
  }) => StyledBox(
    children: <Widget>[
      DockProperties(
        children: <Widget>[
          WorkProperty(
            label: reactorText(CodeText.heatmapPlayer),
            controlId: _field,
            control: ArcaneSelect(
              id: _field,
              fullWidth: true,
              ariaLabel: reactorText(CodeText.heatmapPlayer),
              disabled: all.isEmpty || busy,
              value: model.player?.id,
              options: <ArcaneSelectOption>[
                for (final OnlinePlayerInfo player in all)
                  ArcaneSelectOption(label: player.name, value: player.id),
              ],
              onChanged: model.choosePlayer,
            ),
          ),
        ],
      ),
      StyledBox(
        styles: const <BoxStyle>[_action],
        children: <Widget>[
          ActionButton(
            HeaderAction(
              reactorText(CodeText.heatmapTeleport),
              icon: ArcaneIcon.mapPin,
              reason: reason,
              busy: busy,
              onPressed: () => model.teleport().ignore(),
            ),
          ),
        ],
      ),
    ],
  );
}
