package art.arcane.react.platform.bukkit.command;

import art.arcane.react.React;
import art.arcane.react.api.test.DisposableTestWorld;
import art.arcane.react.api.test.ReactTestRunner;
import art.arcane.react.api.test.TestReport;
import art.arcane.react.api.test.TestReportWriter;
import art.arcane.react.api.test.TestStatus;
import art.arcane.react.api.test.checks.ActionSuiteCheck;
import art.arcane.react.api.test.checks.BridgeCheck;
import art.arcane.react.api.test.checks.ErrorScanCheck;
import art.arcane.react.api.test.checks.FeatureLifecycleCheck;
import art.arcane.react.api.test.checks.MapsFrameWallCheck;
import art.arcane.react.api.test.checks.MapsRenderingCheck;
import art.arcane.react.api.test.checks.MonitoringCheck;
import art.arcane.react.api.test.load.LoadTest;
import art.arcane.react.localization.ReactLanguage;
import art.arcane.react.localization.catalog.CommandMessages;
import art.arcane.react.util.common.scheduling.J;
import art.arcane.react.platform.bukkit.BukkitCommandSender;
import art.arcane.react.util.plugin.VolmitSender;
import art.arcane.volmlib.util.localization.MessageArgument;
import org.bukkit.Bukkit;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;

import java.io.IOException;
import java.nio.file.Path;

public final class BukkitCommandTest {

  private static final int MAX_PLAYERS = 1000;
  private static final int MAX_SECONDS = 600;

  public void run(VolmitSender sender, boolean full, boolean json) {
    DisposableTestWorld testWorld = full ? openTestWorld(sender) : null;
    if (full && testWorld == null) {
      return;
    }
    VolmitSender out = sender;
    String platform = Bukkit.getName();
    String mcVersion = Bukkit.getBukkitVersion();
    boolean folia = J.isFoliaThreading();
    TestReport report = new TestReport(platform, mcVersion, folia, full, System.currentTimeMillis());

    ReactLanguage.sendPrefixed(
        out,
        CommandMessages.TEST_RUN_START,
        MessageArgument.untrusted("platform", platform),
        MessageArgument.untrusted("minecraft", mcVersion),
        MessageArgument.untrusted(
            "threading",
            ReactLanguage.plain(folia ? CommandMessages.TEST_THREADING_FOLIA : CommandMessages.TEST_THREADING_STANDARD)
        )
    );

    ReactTestRunner runner = new ReactTestRunner()
        .add(new MonitoringCheck())
        .add(new MapsRenderingCheck());

    if (testWorld != null) {
      runner.addAsync(new FeatureLifecycleCheck())
          .addAsync(new ActionSuiteCheck(testWorld.world()))
          .addAsync(new MapsFrameWallCheck(testWorld.world()));
    } else {
      report.skip("test", "full", ReactLanguage.raw(CommandMessages.TEST_FULL_SKIPPED));
    }

    runner.addAsync(new BridgeCheck(testWorld == null ? null : testWorld.world()))
        .addAsync(new ErrorScanCheck());

    runner.run(out, report, done -> {
      if (testWorld != null) {
        J.s(() -> {
          try {
            testWorld.close();
          } catch (RuntimeException failure) {
            React.reportError("Could not clean up the full React self-test", failure);
            done.fail("test", "cleanup", failure.toString());
          }
          reportSelfTest(out, done, json);
        });
      } else {
        reportSelfTest(out, done, json);
      }
    });
  }

  private void reportSelfTest(VolmitSender out, TestReport done, boolean json) {
    int pass = done.count(TestStatus.PASS);
    int fail = done.count(TestStatus.FAIL);
    int warn = done.count(TestStatus.WARN);
    int skip = done.count(TestStatus.SKIP);
    String reportPath = ReactLanguage.plain(CommandMessages.TEST_REPORT_NOT_WRITTEN);
    if (json) {
      try {
        Path path = TestReportWriter.write(done, "selftest");
        reportPath = path.toString();
      } catch (Throwable e) {
        ReactLanguage.sendPrefixed(out, CommandMessages.TEST_REPORT_FAILED, MessageArgument.untrusted("reason", String.valueOf(e.getMessage())));
        React.reportError(e);
      }
    }
    ReactLanguage.sendPrefixed(
        out,
        done.passed() ? CommandMessages.TEST_SUMMARY_PASS : CommandMessages.TEST_SUMMARY_FAIL,
        MessageArgument.untrusted("pass", pass),
        MessageArgument.untrusted("fail", fail),
        MessageArgument.untrusted("warn", warn),
        MessageArgument.untrusted("skip", skip)
    );
    ReactLanguage.sendPrefixed(out, CommandMessages.TEST_REPORT_PATH, MessageArgument.untrusted("path", reportPath));
  }

  public void loadtest(VolmitSender sender, boolean confirm, int players, int duration) {
    VolmitSender out = sender;
    if (!confirm) {
      ReactLanguage.sendPrefixed(out, CommandMessages.LOAD_CONFIRM_REQUIRED);
      return;
    }
    if (!validLoadParameters(players, duration)) {
      ReactLanguage.sendPrefixed(out, CommandMessages.LOAD_INVALID_LIMITS,
          MessageArgument.untrusted("players", MAX_PLAYERS),
          MessageArgument.untrusted("seconds", MAX_SECONDS));
      return;
    }
    if (React.instance.isMonitoringOnly()) {
      ReactLanguage.sendPrefixed(out, CommandMessages.LOAD_MONITORING_ONLY);
      return;
    }
    DisposableTestWorld testWorld = openTestWorld(out);
    if (testWorld == null) {
      return;
    }

    String platform = Bukkit.getName();
    String mcVersion = Bukkit.getBukkitVersion();
    boolean folia = J.isFoliaThreading();
    TestReport report = new TestReport(platform, mcVersion, folia, true, System.currentTimeMillis());
    ReactLanguage.sendPrefixed(
        out,
        CommandMessages.LOAD_START,
        MessageArgument.untrusted("platform", platform),
        MessageArgument.untrusted("players", players),
        MessageArgument.untrusted("duration", duration)
    );

    LoadTest.start(out, players, duration, testWorld, report, (TestReport done) -> {
      String reportPath = ReactLanguage.plain(CommandMessages.TEST_REPORT_NOT_WRITTEN);
      try {
        Path path = TestReportWriter.write(done, "loadtest");
        reportPath = path.toString();
      } catch (Throwable e) {
        ReactLanguage.sendPrefixed(out, CommandMessages.LOAD_REPORT_FAILED, MessageArgument.untrusted("reason", String.valueOf(e.getMessage())));
        React.reportError(e);
      }
      ReactLanguage.sendPrefixed(out, done.passed() ? CommandMessages.LOAD_SUMMARY_PASS : CommandMessages.LOAD_SUMMARY_FAIL);
      ReactLanguage.sendPrefixed(out, CommandMessages.TEST_REPORT_PATH, MessageArgument.untrusted("path", reportPath));
    });
  }

  static boolean validLoadParameters(int players, int duration) {
    return players >= 1 && players <= MAX_PLAYERS && duration >= 1 && duration <= MAX_SECONDS;
  }

  private DisposableTestWorld openTestWorld(VolmitSender sender) {
    Object source = BukkitCommandSender.bukkit(sender);
    if (!(source instanceof ConsoleCommandSender || source instanceof RemoteConsoleCommandSender)
        || !React.instance.isReady() || J.isFoliaThreading() || !Bukkit.isPrimaryThread() || !Bukkit.getOnlinePlayers().isEmpty()
        || DisposableTestWorld.busy()) {
      ReactLanguage.sendPrefixed(sender, CommandMessages.TEST_DISPOSABLE_WORLD_REQUIRED);
      return null;
    }
    try {
      return DisposableTestWorld.create();
    } catch (IOException | RuntimeException failure) {
      React.reportError("Could not create the disposable React test world", failure);
      ReactLanguage.sendPrefixed(sender, CommandMessages.TEST_WORLD_SETUP_FAILED,
          MessageArgument.untrusted("reason", String.valueOf(failure.getMessage())));
      return null;
    }
  }
}
