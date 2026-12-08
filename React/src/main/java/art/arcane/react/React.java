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
 *
 *
 */

package art.arcane.react;

import art.arcane.react.api.action.Action;
import art.arcane.react.api.feature.Feature;
import art.arcane.react.api.sampler.Sampler;
import art.arcane.react.api.tweak.Tweak;
import art.arcane.react.core.bridge.NmsBridgeRegistry;
import art.arcane.react.model.ReactConfiguration;
import art.arcane.react.util.common.scheduling.J;
import art.arcane.react.util.common.scheduling.ReactExecutors;
import art.arcane.react.util.common.scheduling.Ticker;
import art.arcane.react.util.format.C;
import art.arcane.react.util.plugin.IController;
import art.arcane.react.util.plugin.VolmitPlugin;
import art.arcane.react.util.project.registry.Registry;
import art.arcane.volmlib.integration.ReloadAware;
import art.arcane.volmlib.util.collection.KList;
import art.arcane.volmlib.util.hud.HudActionBar;
import art.arcane.volmlib.util.hud.HudTitleService;
import art.arcane.volmlib.util.io.JarScanner;
import art.arcane.volmlib.util.plugin.ComponentLog;
import io.github.slimjar.app.builder.SpigotApplicationBuilder;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.server.PluginDisableEvent;

import java.io.File;
import java.lang.annotation.Annotation;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The plugin class. Startup and shutdown live in {@link ReactLifecycle}: the packed jar keeps every class this one
 * names outside its compressed payload.
 */
public class React extends VolmitPlugin implements ReloadAware {
  private static final Logger FALLBACK_LOGGER = Logger.getLogger("React");
  private static final String LOG_DISCRIMINATOR = ComponentLog.discriminator("React", "&b");
  private static final boolean SLIMJAR_DEBUG = Boolean.getBoolean("react.debug-slimjar");
  public static React instance;
  public static Thread serverThread;
  public static Ticker ticker;
  public static volatile ReactExecutors executors;
  // Lazy: Audiences links against slimjar-provided adventure types, so it must not be
  // loaded from <clinit> — the main class initializes before ApplicationBuilder.build().
  private static volatile Audiences audiencesFacade;
  private static volatile BukkitAudiences audienceProvider;
  static HudActionBar hudBar;
  static HudTitleService hudTitles;
  private static final int REPORTED_ERROR_HISTORY = 1024;
  private static final AtomicInteger reportedErrorCounter = new AtomicInteger();
  private static final java.util.ArrayDeque<Long> reportedErrorTimestamps = new java.util.ArrayDeque<Long>();
  private final ReactLifecycle lifecycle;

  public React() {
    instance = this;
    new SpigotApplicationBuilder(this)
        .debug(SLIMJAR_DEBUG)
        .build();
    lifecycle = new ReactLifecycle(this);
  }

  public static boolean hasNearbyPlayer(Location l, double blocks) {
    return ReactLifecycle.hasNearbyPlayer(l, blocks);
  }

  public static void warn(String string) {
    log(Level.WARNING, C.YELLOW + string, null);
  }

  public static void warn(String string, Throwable failure) {
    log(Level.WARNING, C.YELLOW + string, failure);
  }

  public static void error(String string) {
    log(Level.SEVERE, C.RED + string, null);
  }

  public static void error(String string, Throwable failure) {
    log(Level.SEVERE, C.RED + string, failure);
  }

  public static void verbose(String string) {
    if (isVerboseEnabled()) {
      log(Level.INFO, C.LIGHT_PURPLE + string, null);
    }
  }

  public static void verbose(String string, Throwable failure) {
    if (isVerboseEnabled()) {
      log(Level.INFO, C.LIGHT_PURPLE + string, failure);
    }
  }

  public static void verbose(Supplier<String> messageSupplier) {
    if (isVerboseEnabled()) {
      log(Level.INFO, C.LIGHT_PURPLE + messageSupplier.get(), null);
    }
  }

  public static void verbose(Supplier<String> messageSupplier, Throwable failure) {
    if (isVerboseEnabled()) {
      log(Level.INFO, C.LIGHT_PURPLE + messageSupplier.get(), failure);
    }
  }

  public static void kill(Entity e) {
    ReactLifecycle.kill(e, 8);
  }

  public static void kill(Entity e, int delay) {
    ReactLifecycle.kill(e, delay);
  }

  public static void msg(String string) {
    log(Level.INFO, string, null);
  }

  public static void success(String string) {
    log(Level.INFO, C.GREEN + string, null);
  }

  public static void info(String string) {
    log(Level.INFO, C.WHITE + string, null);
  }

  public static void debug(String string) {
    if (isDebugEnabled()) {
      log(Level.INFO, C.DARK_PURPLE + string, null);
    }
  }

  public static void debug(Supplier<String> messageSupplier) {
    if (isDebugEnabled()) {
      log(Level.INFO, C.DARK_PURPLE + messageSupplier.get(), null);
    }
  }

  public static void reportError(Throwable e) {
    reportError("Unexpected React failure", e);
  }

  public static void reportError(String context, Throwable failure) {
    reportedErrorCounter.incrementAndGet();
    long now = System.currentTimeMillis();
    synchronized (reportedErrorTimestamps) {
      reportedErrorTimestamps.addLast(now);
      while (reportedErrorTimestamps.size() > REPORTED_ERROR_HISTORY) {
        reportedErrorTimestamps.removeFirst();
      }
    }
    error(context, failure);
  }

  private static void log(Level level, String message, Throwable failure) {
    ComponentLog.logLegacy(instance, FALLBACK_LOGGER, LOG_DISCRIMINATOR, level, message, failure);
  }

  private static boolean isVerboseEnabled() {
    try {
      return instance != null && ReactConfiguration.get().isVerbose();
    } catch (Throwable ignored) {
      return false;
    }
  }

  private static boolean isDebugEnabled() {
    try {
      return instance != null && ReactConfiguration.get().isDebug();
    } catch (Throwable ignored) {
      return false;
    }
  }

  public static int reportedErrorCount() {
    return reportedErrorCounter.get();
  }

  public static int reportedErrorsSince(long sinceMillis) {
    int total = 0;
    synchronized (reportedErrorTimestamps) {
      for (Long timestamp : reportedErrorTimestamps) {
        if (timestamp != null && timestamp >= sinceMillis) {
          total++;
        }
      }
    }
    return total;
  }

  public static KList<Object> initialize(String s) {
    return initialize(s, null);
  }

  public static KList<Object> initialize(String s, Class<? extends Annotation> slicedClass) {
    JarScanner js = new JarScanner(instance.jar(), s);
    KList<Object> v = new KList<>();
    J.attempt(js::scan);
    for (Class<?> i : js.getClasses()) {
      if (slicedClass == null || i.isAnnotationPresent(slicedClass)) {
        try {
          v.add(i.getDeclaredConstructor().newInstance());
        } catch (Throwable ex) {
          verbose("Skipping initialization for " + i.getName() + ": " + ex.getClass().getSimpleName()
              + (ex.getMessage() == null ? "" : " - " + ex.getMessage()));
        }
      }
    }

    return v;
  }

  public static NmsBridgeRegistry bridgeRegistry() {
    ReactLifecycle current = instance.lifecycle;
    return current == null ? null : current.bridgeRegistry();
  }

  public static HudActionBar hud() {
    return hudBar;
  }

  public static Audiences audiences() {
    Audiences facade = audiencesFacade;
    if (facade == null) {
      synchronized (React.class) {
        facade = audiencesFacade;
        if (facade == null) {
          facade = new Audiences();
          audiencesFacade = facade;
        }
      }
    }
    return facade;
  }

  static void closeAudienceProvider() {
    BukkitAudiences provider;
    synchronized (Audiences.class) {
      provider = audienceProvider;
      audienceProvider = null;
    }

    if (provider == null) {
      return;
    }

    try {
      provider.close();
    } catch (Throwable ex) {
      reportError(ex);
    }
  }

  public static final class Audiences {
    private Audiences() {
    }

    public Audience player(Player player) {
      return player instanceof Audience audience ? audience : provider().player(player);
    }

    public Audience sender(CommandSender sender) {
      if (sender instanceof Audience audience) {
        return audience;
      }
      return provider().sender(sender);
    }

    private static BukkitAudiences provider() {
      BukkitAudiences provider = audienceProvider;
      if (provider == null) {
        synchronized (Audiences.class) {
          provider = audienceProvider;
          if (provider == null) {
            provider = BukkitAudiences.create(instance);
            audienceProvider = provider;
          }
        }
      }
      return provider;
    }
  }

  public static HudTitleService titles() {
    return hudTitles;
  }

  public static <T extends IController> T controller(Class<T> c) {
    Registry<IController> reg = instance.getControllerRegistry();
    return reg == null ? null : reg.get(c);
  }

  public static <T extends Action<?>> T action(Class<T> c) {
    return ReactLifecycle.action(c);
  }

  public static <T extends Sampler> T sampler(Class<T> c) {
    return ReactLifecycle.sampler(c);
  }

  public static <T extends Tweak> T tweak(Class<T> c) {
    return ReactLifecycle.tweak(c);
  }

  public static <T extends Feature> T feature(Class<T> c) {
    return ReactLifecycle.feature(c);
  }

  @SuppressWarnings("unchecked")
  public static <T extends IController> T controller(String c) {
    Registry<IController> reg = instance.getControllerRegistry();
    return reg == null ? null : (T) reg.get(c);
  }

  public static <T extends Action<?>> T action(String c) {
    return ReactLifecycle.action(c);
  }

  public static <T extends Sampler> T sampler(String c) {
    return ReactLifecycle.sampler(c);
  }

  public static <T extends Tweak> T tweak(String c) {
    return ReactLifecycle.tweak(c);
  }

  public static <T extends Feature> T feature(String c) {
    return ReactLifecycle.feature(c);
  }

  @Override
  public void onLoad() {
    instance = this;
    if (Bukkit.isPrimaryThread()) {
      serverThread = Thread.currentThread();
    }
    super.onLoad();
    getDataFolder().mkdirs();
  }

  public void requestDebugDump(CommandSender sender, boolean upload) {
    lifecycle.requestDebugDump(sender, upload);
  }

  public File jar() {
    return getFile();
  }

  public Registry<IController> getControllerRegistry() {
    return lifecycle == null ? null : lifecycle.controllerRegistry();
  }

  public List<Runnable> getStartupTasks() {
    return lifecycle.startupTasks();
  }

  public List<Runnable> getPrejobs() {
    return lifecycle.prejobs();
  }

  public boolean isReady() {
    return lifecycle != null && lifecycle.ready();
  }

  public boolean isMonitoringOnly() {
    return lifecycle != null && lifecycle.monitoringOnly();
  }

  public void setMonitoringOnly(boolean monitoringOnly) {
    lifecycle.setMonitoringOnly(monitoringOnly);
  }

  public void setLoadTestMonitoringOnly(boolean enabled) {
    lifecycle.setLoadTestMonitoringOnly(enabled);
  }

  @Override
  public void start() {
    instance = this;
    lifecycle.start();
  }

  public void requestLanguageInstall(String locale) {
    lifecycle.requestLanguageInstall(locale);
  }

  public void refreshRuntimeSettings(ReactConfiguration configuration) {
    lifecycle.refreshRuntimeSettings(configuration);
  }

  @Override
  public void stop() {
    lifecycle.stop();
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onPluginDisable(PluginDisableEvent event) {
    if (event.getPlugin() == this) {
      stop();
    }
  }

  @Override
  public CompletionStage<Void> commitReload(ReloadAware.PreUnloadReason reason) {
    React.verbose("BileTools pre-unload hook fired (" + reason + "). Shutting down React controllers.");
    stop();
    return lifecycle.shutdownDrained()
        ? CompletableFuture.completedFuture(null)
        : CompletableFuture.failedFuture(new IllegalStateException("React controllers did not finish shutting down"));
  }

  @Override
  public String getTag(String subTag) {
    return C.BOLD + "" + C.DARK_GRAY + "[" + C.BOLD + "" + C.AQUA + "React" + C.BOLD + C.DARK_GRAY + "]" + C.RESET + "" + C.GRAY + ": ";
  }

  public Ticker getTicker() {
    return ticker;
  }
}
