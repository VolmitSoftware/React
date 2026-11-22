package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.screen.Route;

/**
 * {@code profiler-cycle <runs>}: opens LOAD's CALL dimension, stops a running profiler, then starts and stops it
 * {@code runs} times by pressing the START and STOP slot, checking each answer against the polled state.
 */
final class ProfilerCycle extends QaScript {
  private static final long STATE_MS = 10_000L;
  private static final long SAMPLES_MS = 30_000L;
  private static final long MIN_SAMPLES = 50L;
  private final CallDimension dimension;
  private int runX = -1;
  private long sampled;

  ProfilerCycle(CallDimension dimension, int runs) {
    this.dimension = dimension;
    Profiler profiler = dimension.profiler();
    act("route", () -> {
      if (dimension.host() == null) {
        fail("profiler-cycle: console not open");
      } else {
        dimension.host().go(Route.of("load", "call"));
      }
    });
    await("state", STATE_MS, () -> profiler.state() != null && dimension.controls().run().w() > 0
        && !profiler.busy());
    act("stop first", () -> {
      if (profiler.running()) {
        click(dimension.controls().run());
      }
    });
    await("stopped first", STATE_MS, () -> !profiler.running() && !profiler.busy());
    for (int run = 1; run <= runs; run++) {
      int number = run;
      act("start " + run, () -> {
        runX = dimension.controls().run().x();
        click(dimension.controls().run());
      });
      await("running " + run, STATE_MS, () -> profiler.running() && !profiler.busy());
      await("samples " + run, SAMPLES_MS, () -> profiler.samples() >= MIN_SAMPLES);
      act("stop " + run, () -> {
        sampled = profiler.samples();
        if (dimension.controls().run().x() != runX) {
          fail("profiler run " + number + ": the start or stop slot moved from x=" + runX + " to x="
              + dimension.controls().run().x());
        }
        click(dimension.controls().run());
      });
      await("stopped " + run, STATE_MS, () -> !profiler.running() && !profiler.busy());
      act("check " + run, () -> {
        String line = "profiler run " + number + ": start -> running samples=" + sampled + " -> stop -> samples="
            + profiler.samples() + " duration=" + profiler.durationText() + " slot x=" + runX;
        if (profiler.samples() > 0L) {
          pass(line);
        } else {
          fail(line);
        }
      });
    }
  }
}
