package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.SnapshotStore;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiKeys;

import java.util.List;
import java.util.Set;

/**
 * {@code trace-captures [phase...]}: drives the CALL dimension through its own controls. Phases, in order when none are
 * named: {@code start} (runs the profiler until it holds samples), {@code stop}, {@code save} (saves a capture and opens
 * it), {@code export} (copies it to the clipboard), {@code delete} (through the sheet), {@code reset} (through the
 * sheet).
 */
final class CaptureCycle extends QaScript {
  static final List<String> PHASES = List.of("start", "stop", "save", "export", "delete", "reset");
  private static final long STEP_MS = 15_000L;
  private static final long MIN_SAMPLES = 20L;
  private final CallDimension dimension;
  private final Profiler profiler;
  private int before;
  private String savedId;
  private String previousClipboard;

  CaptureCycle(CallDimension dimension, String[] args) {
    this.dimension = dimension;
    this.profiler = dimension.profiler();
    Set<String> phases = args.length == 0 ? Set.copyOf(PHASES) : Set.of(args);
    act("route", () -> {
      if (dimension.host() == null) {
        fail("trace-captures: console not open");
      } else if (!"call".equals(dimension.route().segment(1)) || dimension.route().depth() < 2) {
        dimension.host().go(Route.of("load", "call"));
      }
    });
    await("state", STEP_MS, () -> profiler.state() != null && profiler.captures() != null && !profiler.busy());
    if (phases.contains("start")) {
      start();
    }
    if (phases.contains("stop")) {
      stop();
    }
    if (phases.contains("save")) {
      save();
    }
    if (phases.contains("export")) {
      export();
    }
    if (phases.contains("delete")) {
      delete();
    }
    if (phases.contains("reset")) {
      reset();
    }
  }

  private void start() {
    act("start", () -> {
      if (!profiler.running()) {
        click(dimension.controls().run());
      }
    });
    await("samples", 2 * STEP_MS, () -> profiler.running() && profiler.samples() >= MIN_SAMPLES && !profiler.busy());
    act("started", () -> pass("profiler running, samples=" + profiler.samples()));
  }

  private void stop() {
    act("stop", () -> {
      if (profiler.running()) {
        click(dimension.controls().run());
      }
    });
    await("stopped", STEP_MS, () -> !profiler.running() && !profiler.busy());
    act("halted", () -> pass("profiler stopped, samples=" + profiler.samples()));
  }

  private void save() {
    act("save", () -> {
      if (dimension.captureId() != null) {
        dimension.host().go(Route.of("load", "call"));
      }
      before = dimension.captures().captures();
      click(dimension.saveButton());
    });
    await("saved", STEP_MS, () -> !profiler.busy() && dimension.captures().captures() == before + 1);
    act("open", () -> {
      List<SnapshotStore.Meta> listed = profiler.captures();
      savedId = listed.get(0).id();
      pass("capture saved " + savedId + " (" + before + " -> " + dimension.captures().captures() + ")");
      CaptureList list = dimension.captures();
      clickAt(list.x() + list.w() / 2.0, list.y() + Tokens.ROW + Tokens.ROW / 2.0);
    });
    await("opened", STEP_MS, () -> savedId.equals(dimension.captureId())
        && profiler.document(savedId).state() == ApiHandle.State.READY
        && dimension.model().loaded(ProfileView.View.TREE));
    act("shown", () -> pass("capture opened " + dimension.route().format() + " tree rows="
        + dimension.model().tree().size() + " flame bars=" + dimension.model().flame().size()));
  }

  private void export() {
    act("export", () -> {
      savedId = dimension.captureId();
      if (savedId == null) {
        fail("capture export: no capture open");
        return;
      }
      previousClipboard = ReactClient.host().clipboard();
      click(dimension.exportButton());
    });
    await("exported", STEP_MS, () -> !profiler.busy());
    act("copied", () -> {
      String copied = ReactClient.host().clipboard();
      int length = copied == null ? 0 : copied.length();
      ReactClient.host().clipboard(previousClipboard == null ? "" : previousClipboard);
      if (length > 0 && copied.contains("\"" + savedId + "\"")) {
        pass("capture exported to clipboard, " + length + " chars, clipboard restored");
      } else {
        fail("capture export: clipboard=" + length + " chars");
      }
    });
  }

  private void delete() {
    act("delete", () -> {
      savedId = dimension.captureId();
      before = dimension.captures().captures();
      if (savedId == null) {
        fail("capture delete: no capture open");
        return;
      }
      click(dimension.deleteButton());
    });
    await("delete sheet", STEP_MS, () -> dimension.sheet().isOpen());
    act("confirm delete", () -> {
      press(UiKeys.TAB);
      press(UiKeys.ENTER);
    });
    await("deleted", STEP_MS, () -> !profiler.busy() && dimension.captures().captures() == before - 1
        && dimension.captureId() == null);
    act("gone", () -> pass("capture deleted, back on " + dimension.route().format()));
  }

  private void reset() {
    act("reset", () -> click(dimension.controls().reset()));
    await("reset sheet", STEP_MS, () -> dimension.sheet().isOpen());
    act("confirm reset", () -> {
      press(UiKeys.TAB);
      press(UiKeys.ENTER);
    });
    await("reset", STEP_MS, () -> !profiler.busy() && profiler.samples() == 0L);
    act("cleared", () -> pass("profiler reset through the sheet, samples=" + profiler.samples()));
  }
}
