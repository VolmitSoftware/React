import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../model/call_tree.dart';
import '../../model/profiler.dart';
import '../../model/units.dart';
import '../../routes/place.dart' show ProfileViewKind;
import '../../ui/ui.dart';
import 'profile_parts.dart';
import 'profile_source.dart';

/// More about the plugin or the method that is picked in a view.
class ProfileDetails extends StatelessWidget {
  const ProfileDetails(
    this.source, {
    this.hrefOf,
    this.onOpen,
    this.onOnly,
    this.empty,
    super.key,
  });

  final ProfileSource source;

  /// The way to a plugin among those of the server. Not for one of a saved
  /// profile, which can be gone.
  final String Function(String owner)? hrefOf;
  final ValueChanged<String>? onOpen;

  /// Narrows the views to one plugin.
  final ValueChanged<String>? onOnly;

  /// Stands here while nothing is picked.
  final Widget? empty;

  @override
  Widget build(BuildContext context) =>
      Follow<(ProfilePick?, ProfileData?, String?, bool, bool)>(
        of: <ProfileSource>[source],
        pick: () => (
          source.pick,
          source.profile,
          source.only?.$1,
          source.view == ProfileViewKind.tree,
          source.mods,
        ),
        builder:
            (
              BuildContext context,
              (ProfilePick?, ProfileData?, String?, bool, bool) now,
            ) {
              final ProfileData? profile = now.$2;
              if (profile == null || !source.sampled) return empty ?? nothing;
              return switch (now.$1) {
                PickedOwner(:final String id) => switch (profile.owners.byId(
                  id,
                )) {
                  final ProfilerOwner owner => _owner(profile, owner, now.$3),
                  null => empty ?? nothing,
                },
                final PickedMethod pick => _method(
                  profile,
                  pick,
                  now.$3,
                  inTree: now.$4,
                ),
                null => empty ?? nothing,
              };
            },
      );

  static const BoxStyle _actions = BoxStyle(
    display: BoxDisplay.flex,
    wrap: true,
    columnGap: Length.px(6),
    rowGap: Length.px(6),
    padding: Insets.only(
      top: Length.px(10),
      left: Length.px(8),
      right: Length.px(8),
    ),
  );

  static const BoxStyle _apart = BoxStyle(
    padding: Insets.only(top: Length.px(8)),
  );

  /// Narrows the views to the plugin [id], unless they are already.
  List<Widget> _narrow(String id, String name, String? only) => <Widget>[
    if (onOnly case final ValueChanged<String> narrow when only != id)
      Button.outline(
        label: reactorText(CodeText.profilerOnly, <String, Object?>{
          'plugin': name,
        }),
        onPressed: () => narrow(id),
      ),
  ];

  Widget _owner(ProfileData profile, ProfilerOwner owner, String? only) =>
      StyledBox(
        children: <Widget>[
          WorkHeading(owner.name),
          DockPart.plain(
            rows: <Widget>[
              FactRow(
                reactorText(CodeText.profilerShare),
                profilerPercentText(owner.percent),
              ),
              FactRow(
                reactorText(CodeText.profilerSamples),
                groupThousands(owner.samples),
              ),
            ],
          ),
          if (owner.top.isNotEmpty) ...<Widget>[
            StyledBox(
              styles: const <BoxStyle>[_apart],
              children: <Widget>[
                WorkHeading(
                  reactorText(CodeText.profilerHotMethods),
                  tag: BoxTag.h3,
                ),
              ],
            ),
            WorkList(
              label: reactorText(CodeText.profilerHotMethods),
              children: <Widget>[
                for (final ProfilerMethodCount each in owner.top)
                  _hot(profile, owner, each),
              ],
            ),
          ],
          StyledBox(
            styles: const <BoxStyle>[_actions],
            children: <Widget>[
              ..._narrow(owner.id, owner.name, only),
              if (hrefOf != null && !isPlatformOwner(owner.id))
                Button.outline(
                  label: reactorText(CodeText.profilerOpenIn, <String, Object?>{
                    'page': reactorText(
                      source.mods
                          ? SharedText.pageModsTitle
                          : SharedText.pagePluginsTitle,
                    ),
                  }),
                  href: hrefOf!(owner.id),
                  onNavigate: (Uri _) => onOpen!(owner.id),
                ),
            ],
          ),
        ],
      );

  Widget _hot(
    ProfileData profile,
    ProfilerOwner owner,
    ProfilerMethodCount hot,
  ) {
    final int samples = profile.owners.samples;
    final String share = profilerPercentText(
      samples == 0 ? 0 : hot.samples * 100 / samples,
    );
    final String name = splitFrame(hot.method).short;
    return WorkRow(
      id: 'profile-hot-${hot.method}',
      name: '$name, $share',
      content: StyledBox(
        tag: BoxTag.span,
        title: hot.method,
        styles: const <BoxStyle>[
          BoxStyle(
            display: BoxDisplay.flex,
            align: BoxAlign.center,
            columnGap: Length.px(8),
            minWidth: Length.zero,
            grow: 1,
          ),
        ],
        children: <Widget>[
          StyledBox.text(
            name,
            styles: const <BoxStyle>[oneLine, BoxStyle(grow: 1)],
          ),
          StyledBox.text(
            share,
            reading: BoxReading.ofText,
            styles: const <BoxStyle>[BoxStyle(tabularFigures: true, shrink: 0)],
          ),
        ],
      ),
      onTap: () => source.pick = PickedMethod(
        hot.method,
        owner: owner.id,
        plugin: owner.name,
      ),
    );
  }

  Widget _method(
    ProfileData profile,
    PickedMethod pick,
    String? only, {
    required bool inTree,
  }) {
    final ({double self, double total}) share = methodShare(
      profile,
      pick.method,
    );
    final List<Widget> actions = <Widget>[
      if (!inTree && hottestWay(source.roots, pick.method) != null)
        Button.outline(
          label: reactorText(CodeText.profilerShowInTree),
          onPressed: () => source.showInTree(pick.method),
        ),
      if (pick.owner.isNotEmpty) ..._narrow(pick.owner, pick.plugin, only),
    ];
    return StyledBox(
      children: <Widget>[
        WorkHeading(
          splitFrame(pick.method).short,
          actions: <Widget>[
            CopyButton(pick.method, name: reactorText(CodeText.profilerMethod)),
          ],
        ),
        Builder(
          builder: (BuildContext context) => StyledBox.text(
            pick.method,
            styles: <BoxStyle>[
              const BoxStyle(
                display: BoxDisplay.block,
                fontSize: Length.rem(.75),
                wordBreaking: WordBreaking.anywhere,
                textPicking: TextPicking.all,
                padding: Insets.only(
                  left: Length.px(8),
                  right: Length.px(8),
                  bottom: Length.px(8),
                ),
              ),
              BoxStyle(color: WorkColors.of(context).muted),
            ],
          ),
        ),
        DockPart.plain(
          rows: <Widget>[
            if (pick.plugin.isNotEmpty) FactRow(ownerWord(source), pick.plugin),
            FactRow(
              reactorText(CodeText.profilerSelf),
              profilerPercentText(share.self),
            ),
            FactRow(
              reactorText(CodeText.profilerTotal),
              profilerPercentText(share.total),
            ),
          ],
        ),
        if (actions.isNotEmpty)
          StyledBox(styles: const <BoxStyle>[_actions], children: actions),
      ],
    );
  }
}
