import 'dart:convert';

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../console.dart';
import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/alert.dart';
import '../state/notices.dart';
import '../state/notifier.dart';
import '../ui/follow.dart';
import 'go_to.dart';

/// The line under the toolbar with what needs an answer. It says what the
/// [NoticeBoard] has worked out.
class NoticeStrip extends StatelessWidget {
  const NoticeStrip({super.key});

  @override
  Widget build(BuildContext context) {
    final ReactConsole console = ReactConsole.of(context);
    return Follow<List<Notice>>(
      of: <Watchable>[console.notices],
      pick: () => console.notices.notices,
      builder: (BuildContext context, List<Notice> notices) => WorkNotices(
        <WorkNotice>[
          for (final Notice notice in notices)
            WorkNotice(
              id: notice.id,
              tone: notice.tone,
              text: notice.text,
              actions: <WorkAction>[
                for (final NoticeDeed deed in notice.deeds)
                  WorkAction(deed.label, () => _do(console, notice, deed)),
              ],
              onDismiss: notice.closes == NoticeEnd.never
                  ? null
                  : () => _close(console, notice),
            ),
        ],
        more: (int count) => reactorText(
          SharedText.noticeMore,
          <String, Object?>{'count': count},
        ),
        less: reactorText(SharedText.noticeLess),
        dismiss: reactorText(SharedText.noticeDismiss),
      ),
    );
  }

  static void _do(ReactConsole console, Notice notice, NoticeDeed deed) {
    switch (deed) {
      case NoticeDeed.tryNow:
        for (final String id in notice.servers) {
          console.fleet.sessionFor(id)?.connection.retryNow();
        }
      case NoticeDeed.open || NoticeDeed.show || NoticeDeed.pairAgain:
        if (notice.place case final place?) openPlace(console, place);
        console.notices.followed(notice);
      case NoticeDeed.save:
        for (final String id in notice.servers) {
          console.save(id).ignore();
        }
      case NoticeDeed.saveCopy:
        if (console.fleet.unreadable case final String raw) {
          console
              .saveFile(
                'react-servers.json',
                'application/json',
                utf8.encode(raw),
              )
              .ignore();
        }
      case NoticeDeed.startEmpty:
        console.fleet.startEmpty();
    }
  }

  static void _close(ReactConsole console, Notice notice) {
    if (notice.closes != NoticeEnd.acknowledges) {
      console.notices.close(notice);
      return;
    }
    console.acknowledge(<FleetAlert>[
      for (final FleetAlert alert in console.alerts.open)
        if (alert.severity == AlertSeverity.critical &&
            notice.servers.contains(alert.serverId))
          alert,
    ]);
  }
}
