import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../../console.dart';
import '../../frame/frame_state.dart';
import '../../frame/place_view.dart';
import '../../localization/reactor_text.dart';
import '../../localization/text/code_text.dart';
import '../../localization/text/shared_text.dart';
import '../../routes/place.dart';
import '../../state/notifier.dart';
import '../../state/server_session.dart';
import '../../ui/ui.dart';
import 'live_profile.dart';
import 'profile_details.dart';
import 'profile_views.dart';
import 'profile_words.dart';
import 'profiler_model.dart';
import 'sampler_panel.dart';

/// Stands for the snapshots among the views.
const String snapshotsTab = 'snapshots';

/// The views of a profile, and the snapshots beside those of the live one.
List<HeaderTab> profileTabs({required bool mods, bool snapshots = false}) =>
    <HeaderTab>[
      for (final ProfileViewKind view in ProfileViewKind.values)
        HeaderTab(view.name, profileViewName(view, mods: mods)),
      if (snapshots)
        HeaderTab(snapshotsTab, reactorText(CodeText.profilerSnapshots)),
    ];

/// About how wide a header must be to hold [tabs] beside the lead and the
/// buttons.
double profileTabsRoom(List<HeaderTab> tabs) => tabs.fold(
  330,
  (double all, HeaderTab tab) => all + tab.label.length * 7.2 + 20,
);

String profileViewName(ProfileViewKind view, {required bool mods}) =>
    reactorText(switch (view) {
      ProfileViewKind.plugins =>
        mods ? SharedText.pageModsTitle : SharedText.pagePluginsTitle,
      ProfileViewKind.methods => CodeText.profilerMethods,
      ProfileViewKind.tree => CodeText.profilerCallTree,
      ProfileViewKind.flame => CodeText.profilerFlameGraph,
      ProfileViewKind.threads => CodeText.profilerThreads,
    });

class ProfilerView extends PlaceView<ProfilerModel> {
  const ProfilerView();

  @override
  ProfilerModel create(ReactConsole console, ServerSession? server) =>
      ProfilerModel(console, server!);

  @override
  HeaderView header(BuildContext context, ProfilerModel model) {
    final String title = reactorText(SharedText.pageProfilerTitle);
    final LiveProfile? source = model.source;
    if (source == null || !model.offered) return HeaderView(title: title);
    final bool known = source.status != null;
    final bool phone = model.console.frame.fit == FrameFit.phone;
    final HeaderAction save = HeaderAction(
      reactorText(CodeText.snapshotSave),
      icon: ArcaneIcon.camera,
      reason:
          model.refusal ??
          (known && model.samples == 0
              ? reactorText(CodeText.profilerNoSamples)
              : null),
      busy: model.saver.busy,
      onPressed: known ? () => model.saveSnapshot().ignore() : null,
    );
    final bool saves = model.saver.offered;
    final List<HeaderTab> tabs = profileTabs(
      mods: source.mods,
      snapshots: model.saver.offered,
    );
    return HeaderView(
      title: title,
      lead: <Widget>[if (model.leadText case final String text) LeadText(text)],
      tabs: tabs,
      tabsBelow: profileTabsRoom(tabs),
      tab: source.view.name,
      onTab: (String id) => id == snapshotsTab
          ? model.console.route.change(SnapshotsPlace(model.server.serverId))
          : model.showView(ProfileViewKind.values.byName(id)),
      primary: _switch(model, known: known),
      tools: <HeaderAction>[if (saves && !phone) save],
      more: <ArcaneMenuItem>[
        if (saves && phone)
          MenuItemAction(
            label: save.label,
            icon: ArcaneIcon.camera(size: IconSize.sm),
            description: save.reason,
            disabled: !known || save.reason != null || save.busy,
            onSelect: save.onPressed,
          ),
        MenuItemAction(
          label: reactorText(CodeText.profilerRefreshNow),
          icon: ArcaneIcon.refreshCw(size: IconSize.sm),
          onSelect: () => source.control.load(force: true).ignore(),
        ),
        if (known && !model.running && model.samples > 0)
          MenuItemAction(
            label: reactorText(CodeText.profilerClear, <String, Object?>{
              'samples': samplesText(model.samples),
            }),
            icon: ArcaneIcon.trash2(size: IconSize.sm),
            description: model.refusal,
            disabled: model.refusal != null,
            destructive: true,
            onSelect: () => model.clear().ignore(),
          ),
      ],
      readAt: known ? source.control.updatedAt : null,
      stale: switch ((model.staleError, source.control.updatedAt)) {
        (final Object error, final DateTime at) => StaleMark(
          readAt: at,
          error: error,
          retry: () => source.control.load(force: true).ignore(),
        ),
        _ => null,
      },
    );
  }

  /// Both stand in one place, and before the first answer there is one of
  /// them, so that the tabs beside it do not move.
  static HeaderAction _switch(ProfilerModel model, {required bool known}) =>
      model.running
      ? HeaderAction(
          reactorText(CodeText.profilerStop),
          swaps: reactorText(CodeText.profilerStart),
          icon: ArcaneIcon.circleStop,
          reason: model.refusal,
          busy: model.source!.control.busy,
          onPressed: () => model.stop().ignore(),
        )
      : HeaderAction(
          reactorText(CodeText.profilerStart),
          swaps: reactorText(CodeText.profilerStop),
          icon: ArcaneIcon.play,
          reason: model.refusal,
          busy: model.source!.control.busy,
          onPressed: known ? () => model.start().ignore() : null,
        );

  @override
  Widget body(BuildContext context, ProfilerModel model) =>
      switch (model.source) {
        null => const _NoProfiler(),
        final LiveProfile source => Follow<bool>(
          of: <Watchable>[source],
          pick: () => model.offered,
          builder: (BuildContext context, bool offered) => offered
              ? ProfileViews(source, empty: () => _empty(model))
              : const _NoProfiler(),
        ),
      };

  /// Nothing was sampled yet, or nothing has come from the server.
  static Widget _empty(ProfilerModel model) =>
      Follow<(bool, Object?, bool, String?)>(
        of: <Watchable>[...model.watches],
        pick: () => (
          model.status != null,
          model.status == null ? model.source!.control.error : null,
          model.running || model.source!.control.busy,
          model.refusal,
        ),
        builder: (BuildContext context, (bool, Object?, bool, String?) now) =>
            switch (now) {
              (_, final Object error, _, _) => FailedArea(
                title: reactorText(CodeText.profilerLoadFailed),
                error: error,
                retry: () => model.source!.control.load(force: true),
              ),
              (false, _, _, _) => WorkLoading(
                reactorText(CodeText.profilerLoading),
              ),
              (_, _, final bool runs, final String? refusal) => WorkEmpty(
                title: reactorText(CodeText.profilerNoSamples),
                actions: <Widget>[
                  if (!runs && refusal == null)
                    Button.outline(
                      label: reactorText(CodeText.profilerStart),
                      onPressed: () => model.start().ignore(),
                    ),
                ],
              ),
            },
      );

  @override
  DockView? dock(BuildContext context, ProfilerModel model) =>
      switch (model.source) {
        final LiveProfile source when model.offered => DockView(
          id: ProfilerModel.dock,
          title: reactorText(
            model.console.frame.fit == FrameFit.phone
                ? CodeText.details
                : CodeText.profilerSampler,
          ),
          child: StyledBox(
            children: <Widget>[
              StyledBox(
                styles: const <BoxStyle>[
                  BoxStyle(padding: Insets.only(bottom: Length.px(12))),
                ],
                children: <Widget>[SamplerPanel(model)],
              ),
              ProfileDetails(
                source,
                hrefOf: (String owner) => model.console.route.href(
                  PluginsPlace(model.server.serverId, owner: owner),
                ),
                onOpen: (String owner) => model.console.route.go(
                  PluginsPlace(model.server.serverId, owner: owner),
                ),
                onOnly: (String owner) {
                  model.console.frame.arrive();
                  model.showOwner(owner);
                },
              ),
            ],
          ),
        ),
        _ => null,
      };
}

class _NoProfiler extends StatelessWidget {
  const _NoProfiler();

  @override
  Widget build(BuildContext context) =>
      WorkEmpty(title: reactorText(CodeText.profilerUnsupported));
}
