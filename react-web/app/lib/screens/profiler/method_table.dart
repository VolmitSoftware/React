import 'package:arcane_ui/arcane_ui.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../model/profiler.dart';
import '../../ui/ui.dart';
import 'profile_parts.dart';
import 'profile_source.dart';

/// The methods that the server spends the most time in.
class MethodTable extends StatefulWidget {
  const MethodTable(this.source, {super.key});

  final ProfileSource source;

  @override
  State<MethodTable> createState() => _MethodTableState();
}

typedef _Now = (
  ProfilerHot?,
  (String, String)? only,
  String query,
  String owner,
  ProfilePick?,
);

class _MethodTableState extends State<MethodTable> {
  static const String _filter = 'profile-methods-filter';

  TableSort _sort = const TableSort('self', descending: true);

  ProfileSource get _source => widget.source;

  @override
  Widget build(BuildContext context) => Follow<_Now>(
    of: <ProfileSource>[_source],
    pick: () => (
      _source.profile?.hot,
      _source.only,
      _source.methodQuery,
      _source.methodOwner,
      _source.pick,
    ),
    builder: (BuildContext context, _Now now) {
      final List<ProfilerHotMethod> all =
          now.$1?.methods ?? const <ProfilerHotMethod>[];
      final String needle = now.$3.trim().toLowerCase();
      final String owner = now.$2 == null ? now.$4 : '';
      final List<ProfilerHotMethod> rows = <ProfilerHotMethod>[
        for (final ProfilerHotMethod each in all)
          if ((owner.isEmpty || each.owner == owner) &&
              (needle.isEmpty || each.method.toLowerCase().contains(needle)))
            each,
      ];
      return StyledBox(
        styles: const <BoxStyle>[profileColumn],
        children: <Widget>[
          ProfileBar(
            _source,
            filter: MethodFilter(
              id: _filter,
              value: now.$3,
              matches: rows.length,
              onChanged: (String text) => _source.methodQuery = text,
            ),
            tools: <Widget>[if (now.$2 == null) _owners(all, owner)],
          ),
          PlaceScroll(
            id: 'profile-methods-scroll',
            child: _table(rows, now, owner),
          ),
        ],
      );
    },
  );

  Widget _owners(List<ProfilerHotMethod> methods, String owner) {
    final Map<String, String> names = <String, String>{
      for (final ProfilerHotMethod each in methods) each.owner: each.ownerName,
    };
    final List<MapEntry<String, String>> sorted = names.entries.toList()
      ..sort(
        (MapEntry<String, String> a, MapEntry<String, String> b) =>
            a.value.toLowerCase().compareTo(b.value.toLowerCase()),
      );
    return ArcaneSelect(
      id: 'profile-methods-owner',
      ariaLabel: ownerWord(_source),
      value: owner,
      options: <ArcaneSelectOption>[
        ArcaneSelectOption(
          value: '',
          label: reactorText(
            _source.mods
                ? CodeText.profilerAllMods
                : CodeText.profilerAllPlugins,
          ),
        ),
        for (final MapEntry<String, String> each in sorted)
          if (each.key.isNotEmpty)
            ArcaneSelectOption(value: each.key, label: each.value),
      ],
      onChanged: (String owner) => _source.methodOwner = owner,
    );
  }

  Widget _table(List<ProfilerHotMethod> rows, _Now now, String owner) =>
      WorkTable<ProfilerHotMethod>(
        id: 'profile-methods',
        label: reactorText(CodeText.profilerMethods),
        columns: <TableColumn<ProfilerHotMethod>>[
          TableColumn<ProfilerHotMethod>(
            'method',
            reactorText(CodeText.profilerMethod),
            text: (ProfilerHotMethod row) => row.method,
            cell: (ProfilerHotMethod row) => MethodName(row.method),
            order: (ProfilerHotMethod row) =>
                profilerShortMethod(row.method).toLowerCase(),
            width: 200,
            share: 4,
          ),
          if (now.$2 == null)
            TableColumn<ProfilerHotMethod>(
              'plugin',
              ownerWord(_source),
              text: (ProfilerHotMethod row) => row.ownerName,
              cell: (ProfilerHotMethod row) =>
                  OwnerName(row.ownerName, _source.partOf(row.owner)),
              order: (ProfilerHotMethod row) => row.ownerName.toLowerCase(),
              priority: 2,
              width: 130,
              share: 1,
            ),
          _share(
            'self',
            CodeText.profilerSelf,
            (ProfilerHotMethod row) => row.selfPercent,
            priority: 1,
          ),
          _share(
            'total',
            CodeText.profilerTotal,
            (ProfilerHotMethod row) => row.totalPercent,
            priority: 3,
          ),
        ],
        rows: rows,
        keyOf: (ProfilerHotMethod row) => '${row.owner}/${row.method}',
        active: switch (now.$5) {
          PickedMethod(:final String method, :final String owner) =>
            '$owner/$method',
          _ => null,
        },
        sort: _sort,
        onSort: (TableSort sort) => setState(() => _sort = sort),
        arrangedBy: (now.$3, owner),
        onOpen: (ProfilerHotMethod row) {
          _source
            ..pick = PickedMethod(
              row.method,
              owner: row.owner,
              plugin: row.ownerName,
            )
            ..onDetails();
        },
        empty: noMethod(
          now.$3,
          _filter,
          (String text) => _source.methodQuery = text,
        ),
      );

  static TableColumn<ProfilerHotMethod> _share(
    String id,
    CodeText name,
    double Function(ProfilerHotMethod row) of, {
    required int priority,
  }) => TableColumn<ProfilerHotMethod>(
    id,
    reactorText(name),
    text: (ProfilerHotMethod row) => profilerPercentText(of(row)),
    order: of,
    priority: priority,
    width: 72,
    end: true,
  );
}
