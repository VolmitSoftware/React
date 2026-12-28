import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/call_tree.dart';
import '../../model/profiler.dart';
import '../../model/units.dart';
import '../../plot/share_bar.dart';
import '../../state/notifier.dart';
import '../../ui/ui.dart';
import 'profile_parts.dart';
import 'profile_source.dart';

/// Which plugin uses the time of the server.
class ShareTable extends StatefulWidget {
  const ShareTable(this.source, {super.key});

  final ProfileSource source;

  @override
  State<ShareTable> createState() => _ShareTableState();
}

class _ShareTableState extends State<ShareTable> {
  TableSort _sort = const TableSort('share', descending: true);
  String? _pointed;

  ProfileSource get _source => widget.source;

  static const BoxStyle _barBox = BoxStyle(
    padding: Insets.only(
      top: Length.px(12),
      left: Length.px(8),
      right: Length.px(8),
      bottom: Length.px(8),
    ),
    shrink: 0,
  );

  void _point(String? owner) {
    if (owner == _pointed) return;
    setState(() => _pointed = owner);
  }

  @override
  Widget build(BuildContext context) => PlaceScroll(
    id: 'profile-plugins-scroll',
    child: Follow<(ProfilerOwners?, ProfilePick?, bool)>(
      of: <Watchable>[_source, ReactConsole.of(context).frame],
      pick: () => (
        _source.profile?.owners,
        _source.pick,
        ReactConsole.of(context).frame.fit == FrameFit.phone,
      ),
      builder:
          (BuildContext context, (ProfilerOwners?, ProfilePick?, bool) now) {
            final List<ProfilerOwner> owners =
                now.$1?.owners ?? const <ProfilerOwner>[];
            final String? picked = switch (now.$2) {
              PickedOwner(:final String id) => id,
              _ => null,
            };
            final String? lit = _pointed ?? picked;
            return StyledBox(
              children: <Widget>[
                if (owners.isNotEmpty)
                  StyledBox(
                    styles: const <BoxStyle>[_barBox],
                    children: <Widget>[
                      ShareBar(
                        _source.parts,
                        lit: lit == null ? null : _source.partOf(lit)?.id,
                        onLit: _point,
                      ),
                    ],
                  ),
                _table(owners, picked, phone: now.$3),
              ],
            );
          },
    ),
  );

  Widget _table(
    List<ProfilerOwner> owners,
    String? picked, {
    required bool phone,
  }) => WorkTable<ProfilerOwner>(
    id: 'profile-plugins',
    label: reactorText(
      _source.mods ? SharedText.pageModsTitle : SharedText.pagePluginsTitle,
    ),
    columns: <TableColumn<ProfilerOwner>>[
      TableColumn<ProfilerOwner>(
        'name',
        ownerWord(_source),
        text: (ProfilerOwner row) => row.name,
        cell: (ProfilerOwner row) =>
            OwnerName(row.name, _source.partOf(row.id)),
        look: (ProfilerOwner row) => _source.partOf(row.id)?.color,
        order: (ProfilerOwner row) => row.name.toLowerCase(),
        width: 140,
        share: 2,
      ),
      TableColumn<ProfilerOwner>(
        'share',
        reactorText(CodeText.profilerShare),
        text: (ProfilerOwner row) => profilerPercentText(row.percent),
        cell: (ProfilerOwner row) => ShareCell(row.percent),
        order: (ProfilerOwner row) => row.percent,
        priority: 1,
        width: ShareCell.width,
      ),
      if (!phone) ...<TableColumn<ProfilerOwner>>[
        TableColumn<ProfilerOwner>(
          'samples',
          reactorText(CodeText.profilerSamples),
          text: (ProfilerOwner row) => groupThousands(row.samples),
          order: (ProfilerOwner row) => row.samples,
          priority: 2,
          width: 80,
          end: true,
        ),
        TableColumn<ProfilerOwner>(
          'top',
          reactorText(CodeText.profilerTopMethod),
          text: (ProfilerOwner row) => row.top.firstOrNull?.method ?? '',
          cell: (ProfilerOwner row) => StyledBox.text(
            splitFrame(row.top.firstOrNull?.method ?? '').short,
            styles: const <BoxStyle>[oneLine],
          ),
          order: (ProfilerOwner row) =>
              splitFrame(row.top.firstOrNull?.method ?? '').short,
          priority: 3,
          width: 160,
          share: 3,
        ),
      ],
    ],
    rows: owners,
    keyOf: (ProfilerOwner row) => row.id,
    active: picked,
    sort: _sort,
    onSort: (TableSort sort) => setState(() => _sort = sort),
    onOpen: (ProfilerOwner row) {
      _source
        ..pick = PickedOwner(row.id)
        ..onDetails();
    },
    onPoint: (ProfilerOwner? row) => _point(row?.id),
    empty: WorkEmpty(title: reactorText(CodeText.profilerNoSamples)),
  );
}
