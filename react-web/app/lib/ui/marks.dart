/// The marks of 4.3: an icon with a name, never a colour alone.
library;

import 'package:arcane_ui/arcane_ui.dart';
import 'package:arcane_ui/workbench.dart';

import '../localization/reactor_text.dart';
import '../localization/text/shared_text.dart';
import '../model/alert.dart';
import '../state/standing.dart';

IconData standingIcon(Standing standing) => switch (standing) {
  Standing.ended => ArcaneIcon.lock,
  Standing.otherServer => ArcaneIcon.octagonX,
  Standing.noAnswer => ArcaneIcon.unplug,
  Standing.critical => ArcaneIcon.octagonAlert,
  Standing.warning => ArcaneIcon.triangleAlert,
  Standing.checking || Standing.waiting => ArcaneIcon.clock,
  Standing.healthy => ArcaneIcon.circleCheck,
};

/// How a server stands.
class StandingMark extends StatelessWidget {
  const StandingMark(this.standing, {super.key});

  final Standing standing;

  @override
  Widget build(BuildContext context) => WorkMark(
    standing.text,
    tone: standing.tone,
    icon: standingIcon(standing),
  );
}

/// How bad an alert or a problem is.
class SeverityMark extends StatelessWidget {
  const SeverityMark(this.tone, {super.key});

  SeverityMark.of(AlertSeverity severity, {super.key})
    : tone = toneOfSeverity(severity);

  final WorkTone tone;

  @override
  Widget build(BuildContext context) => switch (tone) {
    WorkTone.problem => WorkMark(
      reactorText(SharedText.statusCritical),
      tone: tone,
      icon: ArcaneIcon.octagonAlert,
    ),
    WorkTone.warning => WorkMark(
      reactorText(SharedText.commonWarning),
      tone: tone,
      icon: ArcaneIcon.triangleAlert,
    ),
    _ => WorkMark(
      reactorText(SharedText.commonHealthy),
      tone: tone,
      icon: ArcaneIcon.circleCheck,
    ),
  };
}

WorkTone toneOfSeverity(AlertSeverity severity) => switch (severity) {
  AlertSeverity.critical => WorkTone.problem,
  AlertSeverity.warning => WorkTone.warning,
  AlertSeverity.info => WorkTone.neutral,
};

/// A mark and a text that is cut where it does not fit.
const BoxStyle markedLine = BoxStyle(
  display: BoxDisplay.flex,
  align: BoxAlign.center,
  columnGap: Length.px(8),
  minWidth: Length.zero,
);
