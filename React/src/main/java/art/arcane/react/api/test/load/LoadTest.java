package art.arcane.react.api.test.load;

import art.arcane.react.React;
import art.arcane.react.api.test.DisposableTestWorld;
import art.arcane.react.api.test.TestReport;
import art.arcane.react.api.test.TestStatus;
import art.arcane.react.localization.ReactLanguage;
import art.arcane.react.localization.catalog.TestMessages;
import art.arcane.react.util.plugin.VolmitSender;
import art.arcane.volmlib.util.localization.MessageArgument;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitTask;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public final class LoadTest {
  private static LoadTest active;

  private final VolmitSender out;
  private final int players;
  private final int durationSeconds;
  private final DisposableTestWorld testWorld;
  private final TestReport report;
  private final Consumer<TestReport> onComplete;
  private final SyntheticPlayerLoad synthetic;
  private final WorldLoadGenerator worldLoad;
  private final LoadProfile profile;

  private BukkitTask task;
  private boolean baseline;
  private LoadSummary onSummary;
  private LoadSummary offSummary;

  private LoadTest(VolmitSender out, int players, int durationSeconds, DisposableTestWorld testWorld, TestReport report, Consumer<TestReport> onComplete) {
    this.out = out;
    this.players = players;
    this.durationSeconds = durationSeconds;
    this.testWorld = testWorld;
    this.report = report;
    this.onComplete = onComplete;
    this.synthetic = new SyntheticPlayerLoad();
    this.worldLoad = new WorldLoadGenerator();
    this.profile = LoadProfile.forPlayers(players);
  }

  public static void start(VolmitSender out, int players, int durationSeconds, DisposableTestWorld testWorld,
                           TestReport report, Consumer<TestReport> onComplete) {
    LoadTest test = new LoadTest(out, players, durationSeconds, testWorld, report, onComplete);
    active = test;
    try {
      test.run();
    } catch (RuntimeException | Error failure) {
      test.fail(failure);
    }
  }

  public static void stop() {
    if (active != null) {
      active.close();
    }
  }

  private void run() {
    ReactLanguage.sendPrefixed(
        out,
        TestMessages.LOAD_PASS_ON,
        MessageArgument.untrusted("players", players),
        MessageArgument.untrusted("seconds", durationSeconds)
    );
    runPass((LoadSummary summaryOn) -> {
      onSummary = summaryOn;
      ReactLanguage.sendPrefixed(
          out,
          TestMessages.LOAD_PASS_OFF,
          MessageArgument.untrusted("seconds", durationSeconds)
      );
      baseline = true;
      React.instance.setLoadTestMonitoringOnly(true);
      runPass((LoadSummary summaryOff) -> {
        offSummary = summaryOff;
        finish();
      });
    });
  }

  private void runPass(Consumer<LoadSummary> onPassDone) {
    World world = testWorld.world();
    Location center = world.getSpawnLocation();
    LoadRecorder recorder = new LoadRecorder(System.currentTimeMillis());
    synthetic.begin(players, world, 256L);
    worldLoad.begin(world, center, profile);
    long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(durationSeconds);
    task = Bukkit.getScheduler().runTaskTimer(React.instance, () -> {
      try {
        if (!Bukkit.getOnlinePlayers().isEmpty()) {
          throw new IllegalStateException("A player joined during the load test.");
        }
        if (System.nanoTime() - deadline >= 0) {
          task.cancel();
          task = null;
          endPass();
          onPassDone.accept(recorder.summarize());
          return;
        }
        synthetic.tickMovement();
        worldLoad.tick();
        recorder.sampleTick();
      } catch (RuntimeException | Error failure) {
        fail(failure);
      }
    }, 1L, 1L);
  }

  private void endPass() {
    try {
      synthetic.end();
    } finally {
      worldLoad.end();
    }
  }

  private void close() {
    if (active != this) {
      return;
    }
    active = null;
    if (task != null) {
      task.cancel();
      task = null;
    }
    try {
      endPass();
    } finally {
      try {
        if (baseline) {
          React.instance.setLoadTestMonitoringOnly(false);
        }
      } finally {
        testWorld.close();
      }
    }
  }

  private void fail(Throwable failure) {
    React.reportError("React load test stopped", failure);
    report.fail("loadtest", "run", failure.toString());
    complete();
  }

  private void complete() {
    try {
      close();
    } catch (RuntimeException failure) {
      React.reportError("Could not clean up the React load test", failure);
      report.fail("loadtest", "cleanup", failure.toString());
    }
    onComplete.accept(report);
  }

  private void finish() {
    SloResult slo = SloGate.evaluate(onSummary);
    String breaches = slo.breaches().isEmpty()
        ? ReactLanguage.raw(TestMessages.LOAD_ALL_SLOS_MET)
        : String.join("; ", slo.breaches());
    report.record("loadtest", "slo-gate", slo.passed() ? TestStatus.PASS : TestStatus.FAIL, breaches, new LinkedHashMap<String, Object>(slo.metrics()));
    report.record("loadtest", "react-on", TestStatus.INFO, passDetail(onSummary), summaryData(onSummary));
    report.record("loadtest", "react-off-baseline", TestStatus.INFO, passDetail(offSummary), summaryData(offSummary));
    report.record("loadtest", "react-overhead-delta", TestStatus.INFO, deltaDetail(), deltaData());
    complete();
  }

  private String passDetail(LoadSummary summary) {
    return ReactLanguage.raw(
        TestMessages.LOAD_PASS_DETAIL,
        MessageArgument.untrusted("avg_mspt", format("%.2f", summary.avgMspt())),
        MessageArgument.untrusted("p95", format("%.2f", summary.p95Mspt())),
        MessageArgument.untrusted("max_tick", format("%.0f", summary.maxTickMs())),
        MessageArgument.untrusted("avg_tps", format("%.2f", summary.avgTps())),
        MessageArgument.untrusted("heap_start", format("%.0f", summary.heapStartMb())),
        MessageArgument.untrusted("heap_end", format("%.0f", summary.heapEndMb())),
        MessageArgument.untrusted("exceptions", summary.reactPathExceptions())
    );
  }

  private String deltaDetail() {
    double dMspt = onSummary.avgMspt() - offSummary.avgMspt();
    double dTps = onSummary.avgTps() - offSummary.avgTps();
    double dHeap = onSummary.heapEndMb() - offSummary.heapEndMb();
    return ReactLanguage.raw(
        TestMessages.LOAD_DELTA_DETAIL,
        MessageArgument.untrusted("delta_mspt", format("%+.2f", dMspt)),
        MessageArgument.untrusted("delta_tps", format("%+.2f", dTps)),
        MessageArgument.untrusted("delta_heap", format("%+.0f", dHeap))
    );
  }

  private String format(String format, double value) {
    return String.format(Locale.ROOT, format, value);
  }

  private Map<String, Object> summaryData(LoadSummary summary) {
    Map<String, Object> data = new LinkedHashMap<String, Object>();
    data.put("samples", summary.samples());
    data.put("avgMspt", summary.avgMspt());
    data.put("p95Mspt", summary.p95Mspt());
    data.put("maxTickMs", summary.maxTickMs());
    data.put("avgTps", summary.avgTps());
    data.put("minTps", summary.minTps());
    data.put("heapStartMb", summary.heapStartMb());
    data.put("heapEndMb", summary.heapEndMb());
    data.put("heapMaxMb", summary.heapMaxMb());
    data.put("heapMonotonicGrowth", summary.heapMonotonicGrowth());
    data.put("oom", summary.oom());
    data.put("reactPathExceptions", summary.reactPathExceptions());
    return data;
  }

  private Map<String, Object> deltaData() {
    Map<String, Object> data = new LinkedHashMap<String, Object>();
    data.put("deltaAvgMspt", onSummary.avgMspt() - offSummary.avgMspt());
    data.put("deltaAvgTps", onSummary.avgTps() - offSummary.avgTps());
    data.put("deltaHeapEndMb", onSummary.heapEndMb() - offSummary.heapEndMb());
    return data;
  }
}
