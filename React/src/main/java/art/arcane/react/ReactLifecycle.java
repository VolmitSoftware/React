/*
 *  Copyright (c) 2016-2025 Arcane Arts (Volmit Software)
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package art.arcane.react;

import art.arcane.react.api.action.Action;
import art.arcane.react.api.event.layer.ServerTickEvent;
import art.arcane.react.api.feature.Feature;
import art.arcane.react.api.monitor.MonitoringSettings;
import art.arcane.react.api.sampler.Sampler;
import art.arcane.react.api.test.DisposableTestWorld;
import art.arcane.react.api.test.load.LoadTest;
import art.arcane.react.api.tweak.Tweak;
import art.arcane.react.content.PAPI.ReactPlaceholders;
import art.arcane.react.content.sampler.SamplerAdaptAbilityOps;
import art.arcane.react.core.NMS;
import art.arcane.react.core.bridge.BytecodeAgent;
import art.arcane.react.core.bridge.NmsBridgeRegistry;
import art.arcane.react.core.controller.ActionController;
import art.arcane.react.core.controller.EntityController;
import art.arcane.react.core.controller.FeatureController;
import art.arcane.react.core.controller.JobController;
import art.arcane.react.core.controller.NearbyPlayerIndexController;
import art.arcane.react.core.controller.PdcWriteBatcher;
import art.arcane.react.core.controller.PlayerController;
import art.arcane.react.core.controller.SampleController;
import art.arcane.react.core.controller.TweakController;
import art.arcane.react.localization.ReactLanguage;
import art.arcane.react.model.PlayerSettings;
import art.arcane.react.model.ReactConfiguration;
import art.arcane.react.platform.ReactPlatforms;
import art.arcane.react.platform.bukkit.BukkitLanguage;
import art.arcane.react.platform.bukkit.BukkitReactPlatform;
import art.arcane.react.platform.bukkit.BukkitSamplerEventBridge;
import art.arcane.react.util.common.plugin.SplashScreen;
import art.arcane.react.util.common.scheduling.J;
import art.arcane.react.util.common.scheduling.ReactExecutors;
import art.arcane.react.util.common.scheduling.Ticker;
import art.arcane.react.util.plugin.IController;
import art.arcane.react.util.project.config.ConfigFileSupport;
import art.arcane.react.util.project.registry.Registry;
import art.arcane.react.util.project.world.EntityKiller;
import art.arcane.volmlib.nativelib.monitor.NativeMonitor;
import art.arcane.volmlib.nativelib.monitor.NativeWorldAccess;
import art.arcane.volmlib.util.diagnostics.BukkitDebugDump;
import art.arcane.volmlib.util.diagnostics.DebugDumpContributor;
import art.arcane.volmlib.util.director.help.DirectorMiniMenu;
import art.arcane.volmlib.util.format.Form;
import art.arcane.volmlib.util.hud.HudActionBar;
import art.arcane.volmlib.util.hud.HudTitleService;
import art.arcane.volmlib.util.plugin.ComponentText;
import art.arcane.volmlib.util.scheduling.PrecisionStopwatch;
import art.arcane.volmlib.util.update.BukkitUpdateService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Startup, shutdown and runtime state of {@link React}. The packed jar keeps every class the plugin class names
 * outside its compressed payload, so the work lives here.
 */
final class ReactLifecycle {
  // bstats.org plugin id
  private static final int BSTATS_PLUGIN_ID = 24219;
  private static final Set<String> PENDING_LANGUAGE_INSTALLS = ConcurrentHashMap.newKeySet();
  private final React plugin;
  private final AtomicBoolean alreadyDrained = new AtomicBoolean(false);
  private final Object runtimeSettingsLock = new Object();
  private final Object runtimeSettingsSubmissionLock = new Object();
  private final List<Runnable> startupTasks = new CopyOnWriteArrayList<>();
  private final List<Runnable> prejobs = new CopyOnWriteArrayList<>();
  private volatile RuntimeSettings runtimeSettings;
  private volatile boolean updateNotificationsEnabled;
  private BukkitUpdateService updates;
  private Registry<IController> controllerRegistry;
  private NmsBridgeRegistry bridgeRegistry;
  private volatile boolean shutdownDrained = true;
  private volatile ReactPlaceholders papiExpansion;
  // ReactMetrics owns all bstats types; never reference them from this class (slimjar link trap)
  private ReactMetrics metrics;
  private BukkitDebugDump debugDump;
  private volatile boolean monitoringOnly;
  private volatile boolean loadTestMonitoringOnly;
  private volatile boolean ready;

  ReactLifecycle(React plugin) {
    this.plugin = plugin;
  }

  static boolean hasNearbyPlayer(Location l, double blocks) {
    if (l == null || l.getWorld() == null || blocks <= 0) {
      return false;
    }

    NearbyPlayerIndexController controller = React.controller(NearbyPlayerIndexController.class);
    if (controller != null) {
      return controller.hasNearbyPlayer(l, blocks);
    }

    if (J.isFoliaThreading() && !J.isOwnedByCurrentRegion(l)) {
      return false;
    }

    double radiusSquared = blocks * blocks;
    double lx = l.getX();
    double ly = l.getY();
    double lz = l.getZ();

    for (Player player : l.getWorld().getPlayers()) {
      Location playerLocation = player.getLocation();
      double dx = playerLocation.getX() - lx;
      if (dx > blocks || dx < -blocks) {
        continue;
      }

      double dy = playerLocation.getY() - ly;
      if (dy > blocks || dy < -blocks) {
        continue;
      }

      double dz = playerLocation.getZ() - lz;
      if (dz > blocks || dz < -blocks) {
        continue;
      }

      if ((dx * dx) + (dy * dy) + (dz * dz) <= radiusSquared) {
        return true;
      }
    }

    return false;
  }

  static void kill(Entity e, int delay) {
    new EntityKiller(e, delay);
  }

  static <T extends Action<?>> T action(Class<T> c) {
    return React.controller(ActionController.class).getActions().get(c);
  }

  static <T extends Sampler> T sampler(Class<T> c) {
    return React.controller(SampleController.class).getSamplers().get(c);
  }

  static <T extends Tweak> T tweak(Class<T> c) {
    return React.controller(TweakController.class).getTweaks().get(c);
  }

  static <T extends Feature> T feature(Class<T> c) {
    return React.controller(FeatureController.class).getFeatures().get(c);
  }

  @SuppressWarnings("unchecked")
  static <T extends Action<?>> T action(String c) {
    return (T) React.controller(ActionController.class).getActions().get(c);
  }

  @SuppressWarnings("unchecked")
  static <T extends Sampler> T sampler(String c) {
    SampleController sampleController = React.controller(SampleController.class);
    if (sampleController == null || sampleController.getSamplers() == null) {
      return null;
    }
    return (T) sampleController.getSamplers().get(c);
  }

  @SuppressWarnings("unchecked")
  static <T extends Tweak> T tweak(String c) {
    return (T) React.controller(TweakController.class).getTweaks().get(c);
  }

  @SuppressWarnings("unchecked")
  static <T extends Feature> T feature(String c) {
    return (T) React.controller(FeatureController.class).getFeatures().get(c);
  }

  Registry<IController> controllerRegistry() {
    return controllerRegistry;
  }

  NmsBridgeRegistry bridgeRegistry() {
    return bridgeRegistry;
  }

  List<Runnable> startupTasks() {
    return startupTasks;
  }

  List<Runnable> prejobs() {
    return prejobs;
  }

  boolean ready() {
    return ready;
  }

  boolean monitoringOnly() {
    return monitoringOnly || loadTestMonitoringOnly;
  }

  boolean shutdownDrained() {
    return shutdownDrained;
  }

  void requestDebugDump(CommandSender sender, boolean upload) {
    debugDump.request(sender, upload);
  }

  private DebugDumpContributor.Report captureDebugState() {
    String state = "Ready: " + ready + "\nMonitoring only: " + monitoringOnly + "\nReported errors: " + React.reportedErrorCount()
        + "\nLanguage: " + ReactLanguage.activeLocale() + "\nLanguage source: " + ReactLanguage.sourceState();
    return () -> state;
  }

  void start() {
    ReactPlatforms.bind(BukkitReactPlatform.instance());
    MonitoringSettings.bind(() -> ReactConfiguration.get().getMonitoring());
    SamplerAdaptAbilityOps.bindMetricKey(ReactConfiguration::adaptAbilityOpsMetricKey);
    PlayerSettings.bind((UUID player) -> plugin.getDataFile("player-settings", player + ".json"));
    BukkitSamplerEventBridge.install();
    React.closeAudienceProvider();
    alreadyDrained.set(false);
    shutdownDrained = true;
    PrecisionStopwatch psw = PrecisionStopwatch.start();
    ReactConfiguration.get();
    BukkitLanguage.initialize();
    updateNotificationsEnabled = ReactConfiguration.get().isUpdateNotifications();
    updates = BukkitUpdateService.register(plugin, new BukkitUpdateService.Options(
        "VolmitSoftware", "React", "react.update", () -> updateNotificationsEnabled));
    debugDump = BukkitDebugDump.create(plugin, new BukkitDebugDump.Options(
        () -> true,
        this::captureDebugState,
        new BukkitDebugDump.Presentation(
            "/react debug dump", "/react", DirectorMiniMenu.Theme.reactBlue(),
            (key, arguments) -> ComponentText.literal(ReactLanguage.directorResolver().resolve(key, arguments)))
    ));
    startupTasks.clear();
    prejobs.clear();
    React.executors = ReactExecutors.create();
    React.ticker = new Ticker(React.executors.tickPool());
    React.ticker.start();
    React.hudBar = new HudActionBar(plugin);
    React.hudTitles = new HudTitleService(plugin);
    bridgeRegistry = new NmsBridgeRegistry();
    bridgeRegistry.register(NativeMonitor.class);
    bridgeRegistry.register(NativeWorldAccess.class);
    NMS.reset();
    attachConfiguredBytecodeAgent(ReactConfiguration.get().isUnsafeBytecode());
    controllerRegistry = new Registry<>(IController.class, "art.arcane.react.core.controller");

    for (Runnable i : startupTasks) {
      i.run();
    }

    startupTasks.clear();
    ServerTickEvent serverTick = new ServerTickEvent();
    React.controller(JobController.class).setTickListener(() -> Bukkit.getPluginManager().callEvent(serverTick));

    for (IController i : controllerRegistry.all()) {
      i.start();
    }

    for (Runnable i : startupTasks) {
      i.run();
    }

    startupTasks.clear();

    React.info(SplashScreen.splash);

    for (IController i : controllerRegistry.all()) {
      i.postStart();

      if (i instanceof Listener l) {
        plugin.registerListener(l);
      }
    }

    ready = true;
    bridgeRegistry.warnUnavailable(React::warn);

    for (Runnable i : prejobs) {
      React.controller(JobController.class).queue(i);
    }

    ConfigFileSupport.flushCreatedConfigSummary();
    React.info("React Started in " + Form.duration(psw.getMilliseconds(), 0));
    registerPapiExpansion();
    refreshRuntimeSettings(ReactConfiguration.get());
    ReactLanguage.startUpstreamCheck();
    requestConfiguredLanguage();
  }

  void requestLanguageInstall(String locale) {
    if (!PENDING_LANGUAGE_INSTALLS.add(locale)) {
      return;
    }
    ReactLanguage.requestInstall(locale).whenComplete((content, failure) -> {
      PENDING_LANGUAGE_INSTALLS.remove(locale);
      if (failure != null) {
        React.warn("Unable to install React language " + locale + "; " + ReactLanguage.activeLocale()
            + " remains active", failure);
        return;
      }
      if (!plugin.isEnabled() || !locale.equalsIgnoreCase(ReactConfiguration.get().getLanguage())) {
        return;
      }
      J.s(ReactLanguage::reload);
    });
  }

  private void requestConfiguredLanguage() {
    String locale = ReactConfiguration.get().getLanguage();
    if (ReactLanguage.needsInstall(locale)) {
      requestLanguageInstall(locale);
    }
  }

  void refreshRuntimeSettings(ReactConfiguration configuration) {
    synchronized (runtimeSettingsSubmissionLock) {
      ReactExecutors runtime = React.executors;
      if (!ready || runtime == null || runtime.isClosed()) {
        return;
      }
      runtimeSettings = new RuntimeSettings(configuration.isMetrics(), configuration.isUnsafeBytecode(),
          configuration.isUpdateNotifications());
      runtime.asyncPool().execute(() -> applyRuntimeSettings(runtime));
    }
  }

  private void applyRuntimeSettings(ReactExecutors runtime) {
    synchronized (runtimeSettingsLock) {
      if (!ready || runtime != React.executors) {
        return;
      }
      RuntimeSettings settings = runtimeSettings;
      updateNotificationsEnabled = settings.updateNotifications();
      if (updates != null) {
        updates.reconfigure();
      }
      try {
        setupMetrics(settings.metrics());
      } catch (Throwable failure) {
        React.reportError("Could not apply React's usage metrics setting", failure);
      }
      attachConfiguredBytecodeAgent(settings.unsafeBytecode());
    }
  }

  private void setupMetrics(boolean enabled) {
    if (!enabled) {
      stopMetrics();
      return;
    }
    if (metrics == null) {
      metrics = ReactMetrics.start(plugin, BSTATS_PLUGIN_ID);
      React.verbose("React usage metrics started.");
    }
  }

  private void stopMetrics() {
    if (metrics != null) {
      metrics.shutdown();
      metrics = null;
      React.verbose("React usage metrics stopped.");
    }
  }

  private void attachConfiguredBytecodeAgent(boolean enabled) {
    if (enabled && !BytecodeAgent.isInstalled()) {
      BytecodeAgent.install();
    }
  }

  private void registerPapiExpansion() {
    if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
      return;
    }

    ReactPlaceholders placeholders = new ReactPlaceholders(plugin.getLogger());

    if (placeholders.start()) {
      papiExpansion = placeholders;
    }
  }

  private void unregisterPapiExpansion() {
    ReactPlaceholders placeholders = papiExpansion;

    if (placeholders == null) {
      return;
    }

    papiExpansion = null;
    placeholders.stop();
  }

  void stop() {
    if (!alreadyDrained.compareAndSet(false, true)) {
      return;
    }
    boolean drained = true;
    synchronized (runtimeSettingsSubmissionLock) {
      ready = false;
    }
    try {
      LoadTest.stop();
    } catch (RuntimeException failure) {
      React.reportError("Could not stop the React load test", failure);
    }
    try {
      DisposableTestWorld.stop();
    } catch (RuntimeException failure) {
      React.reportError("Could not unload the disposable React test world", failure);
    }
    unregisterPapiExpansion();
    if (debugDump != null) {
      debugDump.close();
      debugDump = null;
    }
    BukkitLanguage.close();
    PENDING_LANGUAGE_INSTALLS.clear();
    React.closeAudienceProvider();
    synchronized (runtimeSettingsLock) {
      if (updates != null) {
        updates.close();
        updates = null;
      }
      stopMetrics();
    }
    if (React.ticker != null) {
      drained = React.ticker.close();
    }
    if (controllerRegistry != null) {
      Set<IController> stopped = Collections.newSetFromMap(new IdentityHashMap<>());
      drained &= stopController(FeatureController.class, stopped);
      drained &= stopController(TweakController.class, stopped);
      drained &= stopController(ActionController.class, stopped);
      drained &= stopController(EntityController.class, stopped);
      drained &= stopController(PdcWriteBatcher.class, stopped);
      drained &= stopController(PlayerController.class, stopped);
      for (IController controller : controllerRegistry.all()) {
        if (controller == null || !stopped.add(controller)) {
          continue;
        }

        try {
          controller.stop();
        } catch (Throwable throwable) {
          drained = false;
          React.reportError(throwable);
        }
      }
    }
    shutdownDrained = drained;
    if (bridgeRegistry != null) {
      bridgeRegistry.clear();
      bridgeRegistry = null;
    }
    if (React.hudBar != null) {
      React.hudBar.shutdown();
      React.hudBar = null;
    }
    if (React.hudTitles != null) {
      React.hudTitles.shutdown();
      React.hudTitles = null;
    }
    if (React.executors != null) {
      React.executors.close();
      React.executors = null;
    }
    React.closeAudienceProvider();
    BukkitSamplerEventBridge.uninstall();
    MonitoringSettings.bind(null);
    SamplerAdaptAbilityOps.bindMetricKey(null);
    ReactPlatforms.unbind();
  }

  private boolean stopController(Class<? extends IController> type, Set<IController> stopped) {
    IController controller = controllerRegistry.get(type);
    if (controller == null || !stopped.add(controller)) {
      return true;
    }

    try {
      controller.stop();
      return true;
    } catch (Throwable throwable) {
      React.reportError(throwable);
      return false;
    }
  }

  void setMonitoringOnly(boolean monitoringOnly) {
    this.monitoringOnly = monitoringOnly;
    reconcileMonitoringMode();
  }

  void setLoadTestMonitoringOnly(boolean enabled) {
    loadTestMonitoringOnly = enabled;
    if (ready) {
      reconcileMonitoringMode();
    }
  }

  private void reconcileMonitoringMode() {

    FeatureController featureController = React.controller(FeatureController.class);
    if (featureController != null) {
      featureController.reconcileRuntimeMode();
    }

    TweakController tweakController = React.controller(TweakController.class);
    if (tweakController != null) {
      tweakController.reconcileRuntimeMode();
    }
  }

  private record RuntimeSettings(boolean metrics, boolean unsafeBytecode, boolean updateNotifications) {
  }
}
