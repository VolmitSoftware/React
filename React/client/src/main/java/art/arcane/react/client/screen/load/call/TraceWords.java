package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.Format;

import java.util.Locale;

/** The CALL dimension's strings, resolved once per dimension. */
final class TraceWords {
  final String dimension = text("dimension");
  final String running = text("state.running");
  final String stopped = text("state.stopped");
  final String start = text("start");
  final String stop = text("stop");
  final String reset = text("reset");
  final String samplesUnit = text("samples");
  final String captures = text("captures");
  final String live = text("live");
  final String flame = text("flame");
  final String save = text("save");
  final String export = text("export");
  final String delete = text("delete");
  final String allThreads = text("all_threads");
  final String self = text("fact.self");
  final String total = text("fact.total");
  final String samples = text("fact.samples");
  final String owner = text("fact.owner");
  final String share = text("fact.share");
  final String top = text("fact.top");
  final String state = text("fact.state");
  final String methodHead = head("col.method");
  final String selfHead = head("col.self");
  final String totalHead = head("col.total");
  final String samplesHead = head("col.samples");
  final String shareHead = head("col.share");
  final String ownerHead = head("col.owner");
  final String threadHead = head("col.thread");
  final String stateHead = head("col.state");
  final String nothingMeasured = text("empty.samples");
  final String noCapture = text("empty.captures");
  final String needsOperator = text("refuse.operator");
  final String noCaptureSelected = text("refuse.capture");
  final String profilerRunning = text("refuse.running");
  final String resetTitle = text("sheet.reset");
  final String deleteTitle = text("sheet.delete");
  final String starting = text("slip.starting");
  final String stopping = text("slip.stopping");
  final String resetting = text("slip.resetting");
  final String saving = text("slip.saving");
  final String deleting = text("slip.deleting");
  final String copying = text("slip.copying");
  final String started = text("slip.started");
  final String stoppedDone = text("slip.stopped");
  final String resetDone = text("slip.reset");
  final String denied = text("error.denied");
  final String retry = text("retry");
  final String paletteRun = text("palette.run");
  final String paletteSave = text("palette.save");
  final String paletteReset = text("palette.reset");
  final String[] intervals = new String[Profiler.INTERVALS.length];
  final String[] minimums = new String[ProfileView.MIN_PERCENTS.length];
  final String[] views = new String[ProfileView.View.values().length];

  TraceWords() {
    for (int index = 0; index < intervals.length; index++) {
      intervals[index] = Lang.get("react.client.trace.interval", Profiler.INTERVALS[index]);
    }
    for (int index = 0; index < minimums.length; index++) {
      minimums[index] = Lang.get("react.client.trace.min", Format.percent(ProfileView.MIN_PERCENTS[index]));
    }
    for (ProfileView.View view : ProfileView.View.values()) {
      views[view.ordinal()] = text("view." + view.id);
    }
  }

  String resetBody(String samplesText) {
    return Lang.get("react.client.trace.sheet.reset.body", samplesText);
  }

  String saved(String label) {
    return Lang.get("react.client.trace.slip.saved", label);
  }

  String deleted(String label) {
    return Lang.get("react.client.trace.slip.deleted", label);
  }

  String copied(String label) {
    return Lang.get("react.client.trace.slip.copied", label);
  }

  String status(int code) {
    return code == 401 || code == 403 ? denied : Lang.get("react.client.trace.error.status", code);
  }

  private static String text(String key) {
    return Lang.get("react.client.trace." + key);
  }

  private static String head(String key) {
    return text(key).toUpperCase(Locale.ROOT);
  }
}
