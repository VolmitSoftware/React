package art.arcane.react.localization;

import art.arcane.react.localization.catalog.RuntimeMessages;
import art.arcane.react.platform.LanguageHost;
import art.arcane.react.platform.ReactCommandSender;
import art.arcane.react.platform.ReactPlatform;
import art.arcane.react.platform.ReactPlatforms;
import art.arcane.react.platform.cost.OwnerNoun;
import art.arcane.react.util.format.C;
import art.arcane.react.util.plugin.VolmitSender;
import art.arcane.volmlib.util.director.DirectorTextResolver;
import art.arcane.volmlib.util.io.AtomicFileIO;
import art.arcane.volmlib.util.localization.PluginLanguageService;
import art.arcane.volmlib.util.localization.PluginLanguageEditor;
import art.arcane.volmlib.util.localization.LanguageFileEditor;
import art.arcane.volmlib.util.localization.TomlLanguageEditor;
import art.arcane.volmlib.util.localization.BukkitLanguageSwitcher;
import art.arcane.volmlib.util.localization.GitHubLanguageSource;
import art.arcane.volmlib.util.localization.LanguageCatalogMerge;
import art.arcane.volmlib.util.localization.LanguageDirectory;
import art.arcane.volmlib.util.localization.LanguageMeta;
import art.arcane.volmlib.util.localization.LanguageSourceManifest;
import art.arcane.volmlib.util.localization.LanguageUpstreamStore;
import art.arcane.volmlib.util.localization.LanguageUpstreamSync;
import art.arcane.volmlib.util.localization.LanguageAudience;
import art.arcane.volmlib.util.localization.VolmitLocales;
import art.arcane.volmlib.util.localization.LinesKey;
import art.arcane.volmlib.util.localization.LinesValue;
import art.arcane.volmlib.util.localization.LocaleOverlay;
import art.arcane.volmlib.util.localization.LocalizationCandidate;
import art.arcane.volmlib.util.localization.LocalizationIssue;
import art.arcane.volmlib.util.localization.LocalizationIssueCode;
import art.arcane.volmlib.util.localization.LocalizationManager;
import art.arcane.volmlib.util.localization.LocalizationReloadResult;
import art.arcane.volmlib.util.localization.LocalizationSnapshot;
import art.arcane.volmlib.util.localization.LocalizationValidationResult;
import art.arcane.volmlib.util.localization.LocalizationValidator;
import art.arcane.volmlib.util.localization.MessageArgument;
import art.arcane.volmlib.util.localization.MessageArgumentKind;
import art.arcane.volmlib.util.localization.MessageArgs;
import art.arcane.volmlib.util.localization.MessageCatalog;
import art.arcane.volmlib.util.localization.MessageKey;
import art.arcane.volmlib.util.localization.MessageValue;
import art.arcane.volmlib.util.localization.PluralKey;
import art.arcane.volmlib.util.localization.PluralSelector;
import art.arcane.volmlib.util.localization.ResolvedLines;
import art.arcane.volmlib.util.localization.ResolvedText;
import art.arcane.volmlib.util.localization.TextKey;
import art.arcane.volmlib.util.localization.TextValue;
import art.arcane.volmlib.util.plugin.ComponentText;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import static art.arcane.volmlib.util.config.TomlCodec.toJsonElement;

public final class ReactLanguage {
  public static final String MANIFEST_RESOURCE = "react-language-source.properties";
  private static final Object SNAPSHOT_LOCK = new Object();
  private static final long MAX_LOCALE_BYTES = LanguageDirectory.MAXIMUM_BYTES;
  private static final int MAX_BASE_DEPTH = 4;
  private static final int MAX_REPORTED_ISSUES = 12;
  private static final int MAX_NORMALIZED_TEMPLATES = 4096;
  private static final Map<String, String> NORMALIZED_TEMPLATES = new ConcurrentHashMap<>();
  private static final Map<Path, CachedMeta> META_CACHE = new ConcurrentHashMap<>();
  private static final Map<Path, CachedCompletion> COMPLETION_CACHE = new ConcurrentHashMap<>();
  private static final String LEGACY_CODES = "0123456789abcdefklmnorx";
  private static final String ENGLISH_FALLBACK_SOURCE = "code-owned-English:";
  private static final MessageCatalog CATALOG = ReactMessages.catalog();
  private static final MiniMessage MINI_MESSAGE = MiniMessage.builder().strict(true).build();
  private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
  private static final LocalizationManager MANAGER = new LocalizationManager(
      LocalizationCandidate.english(CATALOG, PluralSelector.oneOther())
  );
  private static volatile String activeLocale = CATALOG.englishLocale();
  private static volatile LanguageSourceManifest manifest;
  private static volatile LanguageUpstreamSync sync;
  private static volatile Throwable sourceFailure;
  private static volatile List<String> availableLocales = List.of(CATALOG.englishLocale());
  private static volatile Map<String, LanguageMeta> metas = Map.of();
  private static PluginLanguageService languageService;

  static {
    validateCatalogTemplates();
  }

  private ReactLanguage() {
  }

  public static boolean initialize() {
    close();
    openUpstream(GitHubLanguageSource.API_ROOT, GitHubLanguageSource.RAW_ROOT,
        LanguageUpstreamSync.MINIMUM_CHECK_INTERVAL);
    boolean loaded = reload();
    languageService = new PluginLanguageService(new PluginLanguageService.Options(
        languageFolder().toPath().resolve("language-preferences.properties"), ReactLanguage::availableLocales,
        ReactLanguage::configuredLanguage, MANAGER::snapshot,
        ReactLanguage::loadSelectionSnapshot, ReactLanguage::selectDefault,
        logger()));
    return loaded;
  }

  public static void close() {
    NORMALIZED_TEMPLATES.clear();
    if (languageService != null) {
      languageService.close();
      languageService = null;
    }
    closeUpstream();
  }

  public static PluginLanguageService selections() {
    return languageService;
  }

  public static PluginLanguageEditor.Options editorOptions() {
    return new PluginLanguageEditor.Options(ReactLanguage::loadSelectionSnapshot, ReactLanguage::writeMessage);
  }

  public static BukkitLanguageSwitcher.LanguageUpdateAction updateAction() {
    return ReactLanguage::startUpstreamCheck;
  }

  public static BukkitLanguageSwitcher.LocaleDisplayNames displayNames() {
    return locale -> metas.getOrDefault(locale, LanguageMeta.empty()).name().orElse(null);
  }

  public static String localeDisplayName(String locale) {
    String normalized = locale == null ? "" : locale.trim();
    return metas.getOrDefault(normalized, LanguageMeta.empty()).name()
        .or(() -> VolmitLocales.displayName(normalized))
        .orElse(normalized);
  }

  public static CompletableFuture<LanguageUpstreamSync.SyncReport> startUpstreamCheck() {
    LanguageUpstreamSync activeSync = sync;
    if (activeSync == null) {
      return CompletableFuture.completedFuture(LanguageUpstreamSync.SyncReport.failed(
          sourceDescription(), System.currentTimeMillis()));
    }
    return activeSync.checkAsync().thenApply(ReactLanguage::logUpstreamReport);
  }

  /**
   * The share of React's messages that {@code locale}'s own file translates, 0 to 100; English is 100 and a language
   * that is not installed is -1.
   */
  public static int completion(String locale) {
    if (CATALOG.englishLocale().equalsIgnoreCase(locale)) {
      return 100;
    }
    try {
      File file = languageFile(locale);
      if (!file.isFile()) {
        return -1;
      }
      Path path = file.toPath().toAbsolutePath().normalize();
      long modified = Files.getLastModifiedTime(path).toMillis();
      long size = Files.size(path);
      CachedCompletion cached = COMPLETION_CACHE.get(path);
      if (cached != null && cached.modified() == modified && cached.size() == size) {
        return cached.percent();
      }
      LocaleOverlay overlay = parseRuntimeOverlay(file.getPath(), locale, readLanguageFile(file));
      int total = 0;
      int translated = 0;
      for (MessageKey key : CATALOG.keys()) {
        total++;
        if (overlay.value(key.id()) != null) {
          translated++;
        }
      }
      int percent = total == 0 ? 100 : translated * 100 / total;
      COMPLETION_CACHE.put(path, new CachedCompletion(modified, size, percent));
      return percent;
    } catch (IOException | RuntimeException unreadable) {
      return -1;
    }
  }

  public static boolean needsInstall(String locale) {
    String requiredLocale;
    try {
      requiredLocale = canonicalLocale(locale);
    } catch (IllegalArgumentException invalid) {
      return false;
    }
    return isRepositoryLocale(requiredLocale) && !languageFile(requiredLocale).isFile();
  }

  public static CompletableFuture<String> requestInstall(String locale) {
    String requiredLocale = canonicalLocale(locale);
    File file = languageFile(requiredLocale);
    if (file.isFile()) {
      try {
        return CompletableFuture.completedFuture(LanguageDirectory.readContent(file.toPath()));
      } catch (IOException failure) {
        return CompletableFuture.failedFuture(failure);
      }
    }
    LanguageUpstreamSync activeSync = sync;
    if (activeSync == null || !isRepositoryLocale(requiredLocale)) {
      return CompletableFuture.failedFuture(new IOException("Language " + requiredLocale
          + " is not available from " + sourceDescription()));
    }
    info("Installing React language " + requiredLocale + " from " + sourceDescription() + "...");
    return activeSync.installAsync(requiredLocale);
  }

  public static boolean isRepositoryLocale(String locale) {
    LanguageSourceManifest activeManifest = manifest;
    return activeManifest != null && activeManifest.contains(locale);
  }

  public static List<String> availableLocales() {
    return availableLocales;
  }

  public static String sourceDescription() {
    LanguageSourceManifest activeManifest = manifest;
    return activeManifest == null ? "unavailable" : activeManifest.repository() + "@" + activeManifest.branch();
  }

  public static Optional<LanguageUpstreamSync.Status> upstreamStatus() {
    LanguageUpstreamSync activeSync = sync;
    return activeSync == null ? Optional.empty() : Optional.of(activeSync.status());
  }

  public static String sourceState() {
    Throwable failure = sourceFailure;
    if (failure != null) {
      return "unavailable (" + failure.getClass().getSimpleName() + ")";
    }
    Optional<LanguageUpstreamSync.Status> status = upstreamStatus();
    if (status.isEmpty()) {
      return "unavailable";
    }
    LanguageUpstreamSync.Status current = status.get();
    StringBuilder state = new StringBuilder(sourceDescription());
    state.append(", ").append(current.revision().map(sha -> "revision " + sha.substring(0, 7)).orElse("not checked"));
    if (current.checkedMillis() > 0L) {
      state.append(", checked ").append(Instant.ofEpochMilli(current.checkedMillis()));
    }
    current.lastError().ifPresent(error -> state.append(", last error: ").append(error));
    return state.toString();
  }

  private static void openUpstream(URI apiRoot, URI rawRoot, Duration minimumCheckInterval) {
    closeUpstream();
    LanguageDirectory directory = directory();
    LanguageSourceManifest loadedManifest = null;
    LanguageUpstreamSync loadedSync = null;
    Throwable failure = null;
    try {
      loadedManifest = LanguageSourceManifest.load(ReactLanguage.class.getClassLoader(), MANIFEST_RESOURCE);
      GitHubLanguageSource source = new GitHubLanguageSource(loadedManifest, "React", apiRoot, rawRoot);
      LanguageUpstreamStore store = new LanguageUpstreamStore(directory, loadedManifest);
      loadedSync = new LanguageUpstreamSync(new LanguageUpstreamSync.Options(
          "React", CATALOG, directory, loadedManifest, source, store,
          ReactLanguageReference::englishCatalog, ReactLanguage::validateContent, ReactLanguage::commitUpstream,
          (file, content) -> noteSelfWrite(file.toFile(), content), ReactLanguage::applyUpstream,
          logger()), minimumCheckInterval);
    } catch (RuntimeException exception) {
      failure = exception;
      warn("Language source is unavailable; code-owned English and installed language files remain active",
          exception);
    }
    manifest = loadedManifest;
    sync = loadedSync;
    sourceFailure = failure;
    try {
      refreshAvailableLocales();
    } catch (IOException exception) {
      warn("Could not scan React language files in " + languageFolder(), exception);
    }
  }

  private static void closeUpstream() {
    LanguageUpstreamSync activeSync = sync;
    sync = null;
    manifest = null;
    sourceFailure = null;
    if (activeSync != null) {
      activeSync.close();
    }
  }

  private static <T> T commitUpstream(LanguageUpstreamSync.CommitAction<T> action) throws IOException {
    PluginLanguageService service = languageService;
    if (service == null) {
      return action.apply();
    }
    return service.commitUpdate(action::apply);
  }

  private static void applyUpstream(String locale, String content, LanguageCatalogMerge.MergeResult result)
      throws Exception {
    File file = languageFile(locale);
    LocalizationSnapshot snapshot = LocalizationSnapshot.create(
        loadCandidate(locale, new LanguageHotloadSnapshot(normalizedPath(file), content)));
    PluginLanguageService service = languageService;
    if (service != null) {
      service.cache(locale, snapshot);
    }
    synchronized (SNAPSHOT_LOCK) {
      if (locale.equals(activeLocale)) {
        MANAGER.install(snapshot);
      }
      NORMALIZED_TEMPLATES.clear();
    }
  }

  private static void validateContent(String locale, String content) throws IOException {
    if (content.getBytes(StandardCharsets.UTF_8).length > MAX_LOCALE_BYTES) {
      throw new IOException("Language file exceeds the 2 MiB safety limit: " + locale);
    }
    try {
      LocaleOverlay overlay = LocalizationValidator.validValues(CATALOG,
          parseOverlay("upstream:" + locale, locale, content, true));
      LocalizationSnapshot.create(new LocalizationCandidate(CATALOG, List.of(overlay), PluralSelector.oneOther()));
    } catch (RuntimeException invalid) {
      throw new IOException("Language content is invalid: " + locale, invalid);
    }
  }

  private static LanguageUpstreamSync.SyncReport logUpstreamReport(LanguageUpstreamSync.SyncReport report) {
    String revision = report.revision().map(sha -> sha.substring(0, 7)).orElse("unknown");
    for (String locale : report.changedLocales()) {
      LanguageCatalogMerge.MergeResult result = report.merged().get(locale);
      String source = locale.equals(CATALOG.englishLocale())
          ? "the built-in catalog"
          : sourceDescription() + " (" + revision + ")";
      info("Updated React language " + locale + " from " + source + ": " + result.summary() + ".");
    }
    if (report.coolingDown()) {
      info("React language source " + sourceDescription()
          + " was checked recently; the next check is allowed in " + report.cooldownRemaining() + ".");
    } else if (report.failure().isEmpty() && report.changedLocales().isEmpty() && report.failures().isEmpty()
        && report.revision().isPresent()) {
      info("React languages match " + sourceDescription() + " (" + revision + ").");
    }
    return report;
  }

  private static LocalizationSnapshot loadSelectionSnapshot(String locale) throws Exception {
    String requiredLocale = canonicalLocale(locale);
    File target = languageFile(requiredLocale);
    if (!target.exists() && isRepositoryLocale(requiredLocale)) {
      LanguageUpstreamSync activeSync = sync;
      if (activeSync == null) {
        throw new IOException("Language " + requiredLocale + " is not installed and the language source is "
            + sourceDescription());
      }
      info("Installing React language " + requiredLocale + " from " + sourceDescription() + "...");
      activeSync.install(requiredLocale);
      info("Installed React language " + requiredLocale + " to " + normalizedPath(target) + ".");
    }
    return LocalizationSnapshot.create(loadCandidate(requiredLocale, null));
  }

  private static LocalizationSnapshot writeMessage(PluginLanguageEditor.Edit edit) throws IOException {
    LocaleOverlay proposed = LocaleOverlay.builder("language editor", edit.locale()).put(edit.key(), edit.value()).build();
    LocalizationSnapshot.create(new LocalizationCandidate(CATALOG, List.of(proposed), PluralSelector.oneOther()));
    if (edit.value() instanceof TextValue text) {
      validateTemplate(edit.key(), edit.key(), text.template());
    } else if (edit.value() instanceof LinesValue lines) {
      validateLines(edit.key(), edit.key(), lines.lines());
    }
    File file = languageFile(edit.locale());
    SavedLanguage saved = LanguageFileEditor.update(file.toPath(), raw -> {
      LocalizationSnapshot current = editorSnapshot(edit.locale(), file, raw);
      if (!current.value(CATALOG.require(edit.key())).equals(edit.expected())) {
        throw new IOException("Language message changed; reopen it before saving");
      }
      String updated = TomlLanguageEditor.upsert(raw, edit.key(), edit.value()).content();
      SavedLanguage prepared = new SavedLanguage(updated, editorSnapshot(edit.locale(), file, updated));
      return new LanguageFileEditor.Prepared<>(updated, prepared);
    });
    noteSelfWrite(file, saved.rawContent());
    NORMALIZED_TEMPLATES.clear();
    synchronized (SNAPSHOT_LOCK) {
      if (edit.locale().equals(activeLocale)) {
        MANAGER.install(saved.snapshot());
      }
    }
    return saved.snapshot();
  }

  private static LocalizationSnapshot editorSnapshot(String locale, File file, String raw) throws IOException {
    try {
      return LocalizationSnapshot.create(new LocalizationCandidate(CATALOG,
          List.of(parseRuntimeOverlay(file.toString(), locale, raw)), PluralSelector.oneOther()));
    } catch (Exception failure) {
      throw new IOException("Could not validate React language " + locale, failure);
    }
  }

  private static void selectDefault(String locale, LocalizationSnapshot prepared) throws Exception {
    Optional<LanguageHost> host = host();
    if (host.isEmpty()) {
      throw new IOException("This platform cannot change the server language");
    }
    host.get().persistServerLanguage(locale);
    synchronized (SNAPSHOT_LOCK) {
      MANAGER.install(prepared);
      NORMALIZED_TEMPLATES.clear();
      activeLocale = locale;
    }
  }

  public static boolean reload() {
    return reload(null, null);
  }

  public static boolean reload(File languageFile, String rawContent) {
    String configuredLocale = configuredLanguage();
    try {
      return applyPreparedHotload(prepareHotload(languageFile, rawContent, configuredLocale));
    } catch (Exception failure) {
      LocalizationSnapshot retained = MANAGER.snapshot();
      reportRejectedReload(configuredLocale, new LocalizationReloadResult(
          false, retained, retained, LocalizationValidationResult.empty(), failure));
      return false;
    }
  }

  public static PreparedReload prepareHotload(
      File languageFile,
      String rawContent,
      String configuredLocale
  ) throws Exception {
    String normalizedLocale = canonicalLocale(configuredLocale);
    boolean serverDefault = languageFile == null;
    if (!serverDefault && rawContent == null) {
      if (!isLanguageFile(languageFile)) {
        throw new IllegalArgumentException("Not a React language file: " + languageFile);
      }
      String deletedLocale = canonicalLocale(languageFile.getName().substring(0, languageFile.getName().length() - 5));
      LocalizationSnapshot english = LocalizationSnapshot.create(
          LocalizationCandidate.english(CATALOG, PluralSelector.oneOther()));
      refreshAvailableLocales();
      return new PreparedReload(english, deletedLocale, deletedLocale, false, false);
    }
    LanguageHotloadSnapshot hotloadSnapshot = serverDefault
        ? null
        : new LanguageHotloadSnapshot(normalizedPath(languageFile), rawContent);
    if (hotloadSnapshot != null) {
      if (!isLanguageFile(languageFile)) {
        throw new IllegalArgumentException("Not a React language file: " + languageFile);
      }
      normalizedLocale = canonicalLocale(languageFile.getName().substring(0, languageFile.getName().length() - 5));
    } else {
      ensureEnglish();
      if (needsInstall(normalizedLocale)) {
        String installLocale = normalizedLocale;
        host().ifPresent(languageHost -> languageHost.requestLanguageInstall(installLocale));
        synchronized (SNAPSHOT_LOCK) {
          return new PreparedReload(MANAGER.snapshot(), normalizedLocale, activeLocale, true, true);
        }
      }
      if (languageService != null) {
        synchronized (SNAPSHOT_LOCK) {
          if (normalizedLocale.equals(activeLocale)) {
            return new PreparedReload(MANAGER.snapshot(), normalizedLocale, normalizedLocale, true, true);
          }
        }
        File selectedFile = languageFile(normalizedLocale);
        if (selectedFile.isFile()) {
          if (selectedFile.length() > MAX_LOCALE_BYTES) {
            throw new IllegalArgumentException("Locale file is too large: " + selectedFile.getPath());
          }
          hotloadSnapshot = new LanguageHotloadSnapshot(normalizedPath(selectedFile), Files.readString(selectedFile.toPath()));
        }
      }
    }
    LocalizationCandidate candidate = loadCandidate(normalizedLocale, hotloadSnapshot);
    LocalizationSnapshot snapshot = LocalizationSnapshot.create(candidate);
    return new PreparedReload(snapshot, normalizedLocale, normalizedLocale,
        serverDefault, false);
  }

  public static boolean applyPreparedHotload(PreparedReload prepared) {
    if (prepared.unchanged()) {
      return true;
    }
    PluginLanguageService service = languageService;
    try {
      if (service == null) {
        installPreparedSnapshot(prepared, null);
      } else {
        service.commitUpdate(() -> {
          installPreparedSnapshot(prepared, service);
          return null;
        });
      }
    } catch (IOException | IllegalStateException failure) {
      platform().reportError("Locale reload failed for " + prepared.requestedLocale(), failure);
      return false;
    }
    int warningCount = fallbackEntryCount(prepared.snapshot().validation());
    verbose("Loaded locale " + prepared.requestedLocale() + " with " + warningCount + " fallback "
        + (warningCount == 1 ? "entry" : "entries") + ".");
    return true;
  }

  private static void installPreparedSnapshot(PreparedReload prepared, PluginLanguageService service) {
    synchronized (SNAPSHOT_LOCK) {
      if (prepared.serverDefault() || prepared.normalizedLocale().equals(activeLocale)) {
        MANAGER.install(prepared.snapshot());
        activeLocale = prepared.normalizedLocale();
      }
      NORMALIZED_TEMPLATES.clear();
    }
    if (service != null) {
      service.cache(prepared.normalizedLocale(), prepared.snapshot());
    }
  }

  public static String activeLocale() {
    return activeLocale;
  }

  public static File languageFolder() {
    return new File(platform().dataFolder(), "languages");
  }

  public static File languageFile(String locale) {
    return directory().languageFile(locale).toFile();
  }

  public static boolean isLanguageFile(File file) {
    return directory().isLanguageFile(file);
  }

  public static Component component(MessageKey key) {
    return component(key, MessageArgs.empty());
  }

  public static Component component(MessageKey key, MessageArgument... arguments) {
    return component(key, arguments(arguments));
  }

  public static Component component(MessageKey key, MessageArgs arguments) {
    LocalizationSnapshot snapshot = selectedSnapshot();
    return render(snapshot, key, arguments);
  }

  public static Component prefixedComponent(MessageKey key) {
    return prefixedComponent(key, MessageArgs.empty());
  }

  public static Component prefixedComponent(MessageKey key, MessageArgument... arguments) {
    return prefixedComponent(key, arguments(arguments));
  }

  public static Component prefixedComponent(MessageKey key, MessageArgs arguments) {
    LocalizationSnapshot snapshot = selectedSnapshot();
    Component prefix = render(snapshot, RuntimeMessages.PREFIX, MessageArgs.empty());
    return prefix.append(render(snapshot, key, arguments));
  }

  public static String text(MessageKey key) {
    return text(key, MessageArgs.empty());
  }

  public static String text(MessageKey key, MessageArgument... arguments) {
    return text(key, arguments(arguments));
  }

  public static String text(MessageKey key, MessageArgs arguments) {
    return C.LEGACY.serialize(component(key, arguments));
  }

  public static String prefixedText(MessageKey key, MessageArgument... arguments) {
    return C.LEGACY.serialize(prefixedComponent(key, arguments));
  }

  public static String plain(MessageKey key, MessageArgument... arguments) {
    return PLAIN.serialize(component(key, arguments));
  }

  public static String plain(MessageKey key, MessageArgs arguments) {
    return PLAIN.serialize(component(key, arguments));
  }

  public static String raw(MessageKey key, MessageArgument... arguments) {
    return raw(key, arguments(arguments));
  }

  public static String raw(MessageKey key, MessageArgs arguments) {
    LocalizationSnapshot snapshot = selectedSnapshot();
    if (!(key instanceof TextKey textKey)) {
      throw new IllegalArgumentException("Raw messages must use text keys: " + key.id());
    }
    ResolvedText resolved = snapshot.resolve(textKey, arguments);
    return interpolate(owned(resolved.template()), resolved.arguments(), false);
  }

  /**
   * The template with mod wording on mod loaders, so owner-facing text never says "plugin" there.
   */
  public static String owned(String template) {
    return OwnerNoun.modded() ? OwnerWording.forMods(template) : template;
  }

  public static String raw(String id, String fallback) {
    MessageKey key = CATALOG.key(id);
    if (!(key instanceof TextKey textKey)) {
      return fallback;
    }
    return raw(textKey);
  }

  /**
   * Sends a message to a platform sender object, such as a console or player, a {@link ReactCommandSender} or a
   * {@link VolmitSender}. Unknown senders are ignored.
   */
  public static void send(Object sender, MessageKey key, MessageArgument... arguments) {
    commandSender(sender).ifPresent(target -> send(target, key, arguments));
  }

  public static void send(ReactCommandSender sender, MessageKey key, MessageArgument... arguments) {
    if (sender != null) {
      LanguageAudience.run(sender.playerId().orElse(null),
          () -> sender.send(ComponentText.component(component(key, arguments))));
    }
  }

  public static void send(VolmitSender sender, MessageKey key, MessageArgument... arguments) {
    if (sender != null) {
      send(sender.getS(), key, arguments);
    }
  }

  public static void sendPrefixed(Object sender, MessageKey key, MessageArgument... arguments) {
    commandSender(sender).ifPresent(target -> sendPrefixed(target, key, arguments));
  }

  public static void sendPrefixed(ReactCommandSender sender, MessageKey key, MessageArgument... arguments) {
    if (sender != null) {
      LanguageAudience.run(sender.playerId().orElse(null),
          () -> sender.send(ComponentText.component(prefixedComponent(key, arguments))));
    }
  }

  public static void sendPrefixed(VolmitSender sender, MessageKey key, MessageArgument... arguments) {
    if (sender != null) {
      sendPrefixed(sender.getS(), key, arguments);
    }
  }

  public static DirectorTextResolver directorResolver() {
    return (key, arguments) -> {
      MessageKey definition = CATALOG.key(key.id());
      if (!(definition instanceof TextKey textKey)) {
        return owned(DirectorTextResolver.ENGLISH.resolve(key, arguments));
      }
      return plain(textKey, arguments).replace(String.valueOf('\u00A7'), "");
    };
  }

  static LocalizationReloadResult reloadCandidate(LocalizationCandidate candidate) {
    NORMALIZED_TEMPLATES.clear();
    return MANAGER.reload(candidate);
  }

  static LocalizationSnapshot snapshot() {
    return MANAGER.snapshot();
  }

  static int fallbackEntryCount(LocalizationValidationResult validation) {
    int count = 0;
    for (LocalizationIssue issue : validation.warnings()) {
      if (issue.code() == LocalizationIssueCode.MISSING_KEY && !issue.source().startsWith(ENGLISH_FALLBACK_SOURCE)) {
        count++;
      }
    }
    return count;
  }

  private static LocalizationSnapshot selectedSnapshot() {
    return languageService == null ? MANAGER.snapshot() : languageService.snapshot();
  }

  private static LocalizationCandidate loadCandidate(
      String locale,
      LanguageHotloadSnapshot hotloadSnapshot
  ) throws Exception {
    File languageFile = languageFile(locale);
    if (hotloadSnapshot == null) {
      ensureEnglish();
      if (!languageFile.exists() && !CATALOG.englishLocale().equalsIgnoreCase(locale) && !isRepositoryLocale(locale)) {
        createCustomLanguageIfMissing(locale);
      }
    }
    List<LocaleOverlay> overlays = new ArrayList<>(MAX_BASE_DEPTH + 2);
    String raw = null;
    if (hotloadSnapshot != null && hotloadSnapshot.path().equals(normalizedPath(languageFile))) {
      raw = hotloadSnapshot.rawContent();
      overlays.add(loadSnapshotOverlay(languageFile, locale, raw));
    } else if (languageFile.exists()) {
      raw = readLanguageFile(languageFile);
      overlays.add(parseRuntimeOverlay(languageFile.getPath(), locale, raw));
    }
    if (raw != null) {
      overlays.addAll(baseOverlays(locale, raw));
    }
    refreshAvailableLocales();
    if (!CATALOG.englishLocale().equalsIgnoreCase(locale) && !overlays.isEmpty()) {
      LocaleOverlay.Builder englishFallback = LocaleOverlay.builder(ENGLISH_FALLBACK_SOURCE + locale, locale);
      boolean missingMessages = false;
      for (MessageKey key : CATALOG.keys()) {
        if (!hasValue(overlays, key.id())) {
          englishFallback.put(key.id(), key.englishValue());
          missingMessages = true;
        }
      }
      if (missingMessages) {
        overlays.add(englishFallback.build());
      }
    }
    return new LocalizationCandidate(CATALOG, overlays, PluralSelector.oneOther());
  }

  private static boolean hasValue(List<LocaleOverlay> overlays, String key) {
    for (LocaleOverlay overlay : overlays) {
      if (overlay.value(key) != null) {
        return true;
      }
    }
    return false;
  }

  private static void ensureEnglish() throws IOException {
    LanguageUpstreamSync activeSync = sync;
    if (activeSync != null) {
      try {
        activeSync.mergeEnglish().ifPresent(result -> info("Updated React language "
            + CATALOG.englishLocale() + " from the built-in catalog: " + result.summary() + "."));
        return;
      } catch (IOException failure) {
        throw failure;
      } catch (Exception failure) {
        throw new IOException("Could not refresh the English language file", failure);
      }
    }
    Path english = languageFolder().toPath().resolve(CATALOG.englishLocale() + ".toml");
    if (Files.exists(english)) {
      return;
    }
    String raw = ReactLanguageReference.englishCatalog();
    AtomicFileIO.writeString(english, raw);
    noteSelfWrite(english.toFile(), raw);
  }

  private static void createCustomLanguageIfMissing(String locale) throws IOException {
    File target = languageFile(locale);
    if (target.exists()) {
      return;
    }
    String raw = ReactLanguageReference.customCatalog(locale);
    AtomicFileIO.writeString(target.toPath(), raw);
    noteSelfWrite(target, raw);
  }

  private static String readLanguageFile(File file) throws IOException {
    if (!file.isFile() || Files.isSymbolicLink(file.toPath())) {
      throw new IllegalArgumentException("Locale file is not a regular file: " + file.getPath());
    }
    if (file.length() > MAX_LOCALE_BYTES) {
      throw new IllegalArgumentException("Locale file is too large: " + file.getPath());
    }
    return Files.readString(file.toPath());
  }

  private static List<LocaleOverlay> baseOverlays(String locale, String raw) throws IOException {
    List<LocaleOverlay> overlays = new ArrayList<>(MAX_BASE_DEPTH);
    Set<String> visited = new HashSet<>();
    visited.add(foldedLocale(locale));
    LanguageMeta meta = metaFromContent(locale, raw);
    while (meta.base().isPresent() && overlays.size() < MAX_BASE_DEPTH) {
      String base;
      try {
        base = canonicalLocale(meta.base().get());
      } catch (IllegalArgumentException invalid) {
        break;
      }
      if (!visited.add(foldedLocale(base)) || LanguageDirectory.sameLocale(base, CATALOG.englishLocale())) {
        break;
      }
      File baseFile = languageFile(base);
      if (!baseFile.isFile()) {
        break;
      }
      String baseRaw = readLanguageFile(baseFile);
      overlays.add(parseRuntimeOverlay(baseFile.getPath(), base, baseRaw));
      meta = metaFromContent(base, baseRaw);
    }
    return overlays;
  }

  private static LanguageMeta metaFromContent(String locale, String raw) {
    try {
      return LanguageMeta.parse(raw).withoutSelfBase(locale);
    } catch (IOException | RuntimeException unreadable) {
      return LanguageMeta.empty();
    }
  }

  private static void refreshAvailableLocales() throws IOException {
    LanguageDirectory directory = directory();
    Set<String> choices = new LinkedHashSet<>();
    choices.add(CATALOG.englishLocale());
    LanguageSourceManifest activeManifest = manifest;
    if (activeManifest != null) {
      choices.addAll(activeManifest.locales());
    }
    List<String> installed = directory.scan();
    choices.addAll(installed);
    Map<String, LanguageMeta> discovered = new LinkedHashMap<>();
    Set<Path> scanned = new HashSet<>(installed.size());
    for (String locale : installed) {
      Path file = directory.languageFile(locale).toAbsolutePath().normalize();
      scanned.add(file);
      try {
        LanguageMeta meta = cachedMeta(directory, locale, file);
        if (!meta.isEmpty()) {
          discovered.put(locale, meta);
        }
      } catch (IOException | RuntimeException unreadable) {
        verbose("Could not read language metadata for " + locale, unreadable);
      }
    }
    META_CACHE.keySet().removeIf(path -> path.startsWith(directory.root().toAbsolutePath().normalize())
        && !scanned.contains(path));
    List<String> sorted = new ArrayList<>(choices);
    sorted.sort(String.CASE_INSENSITIVE_ORDER);
    metas = Map.copyOf(discovered);
    availableLocales = List.copyOf(sorted);
  }

  private static LanguageMeta cachedMeta(LanguageDirectory directory, String locale, Path file) throws IOException {
    long modified = Files.getLastModifiedTime(file).toMillis();
    long size = Files.size(file);
    CachedMeta cached = META_CACHE.get(file);
    if (cached != null && cached.modified() == modified && cached.size() == size) {
      return cached.meta();
    }
    LanguageMeta meta = directory.meta(locale);
    META_CACHE.put(file, new CachedMeta(modified, size, meta));
    return meta;
  }

  private static LanguageDirectory directory() {
    return new LanguageDirectory(languageFolder());
  }

  private static String foldedLocale(String locale) {
    return locale.replace('-', '_').toLowerCase(Locale.ROOT);
  }

  private static LocaleOverlay loadSnapshotOverlay(File file, String locale, String rawContent) {
    if (rawContent.getBytes(StandardCharsets.UTF_8).length > MAX_LOCALE_BYTES) {
      throw new IllegalArgumentException("Locale file is too large: " + file.getPath());
    }
    return LocalizationValidator.validValues(CATALOG, parseOverlay(file.getPath(), locale, rawContent, true));
  }

  private static String normalizedPath(File file) {
    return file.toPath().toAbsolutePath().normalize().toString();
  }

  static LocaleOverlay parseOverlay(String source, String locale, String raw) {
    return parseOverlay(source, locale, raw, false);
  }

  static LocaleOverlay parseRuntimeOverlay(String source, String locale, String raw) {
    try {
      return LocalizationValidator.validValues(CATALOG, parseOverlay(source, locale, raw, true));
    } catch (IllegalArgumentException invalid) {
      platform().reportError("Using English for unreadable language file " + source, invalid);
      return LocaleOverlay.builder(source, locale).build();
    }
  }

  private static LocaleOverlay parseOverlay(String source, String locale, String raw, boolean tolerant) {
    LocaleOverlay.Builder builder = LocaleOverlay.builder(source, locale);
    if (raw == null || raw.isBlank()) {
      return builder.build();
    }
    JsonElement parsed;
    try {
      parsed = toJsonElement(raw);
    } catch (IOException exception) {
      throw new IllegalArgumentException("Locale source is not valid TOML: " + source, exception);
    }
    if (parsed == null || !parsed.isJsonObject()) {
      throw new IllegalArgumentException("Locale source is not valid TOML: " + source);
    }
    appendOverlay(builder, parsed.getAsJsonObject(), "", source, tolerant);
    return builder.build();
  }

  private static void appendOverlay(LocaleOverlay.Builder builder, JsonObject object, String prefix, String source, boolean tolerant) {
    for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
      String entryKey = entry.getKey();
      String key = prefix.isEmpty() ? entryKey : prefix + "." + entryKey;
      JsonElement value = entry.getValue();
      try {
        if (value == null || value.isJsonNull()) {
          throw new IllegalArgumentException("Locale value cannot be null: " + key);
        }
        if (value.isJsonObject()) {
          appendOverlay(builder, value.getAsJsonObject(), key, source, tolerant);
        } else if (value.isJsonArray()) {
          List<String> lines = readLines(key, value.getAsJsonArray());
          validateLines(source + ":" + key, key, lines);
          builder.lines(key, lines);
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
          String template = value.getAsString();
          validateTemplate(source + ":" + key, key, template);
          builder.text(key, template);
        } else {
          throw new IllegalArgumentException("Unsupported locale value: " + key);
        }
      } catch (IllegalArgumentException invalid) {
        if (!tolerant) {
          throw invalid;
        }
      }
    }
  }

  private record LanguageHotloadSnapshot(String path, String rawContent) {
  }

  private record CachedMeta(long modified, long size, LanguageMeta meta) {
  }

  private record CachedCompletion(long modified, long size, int percent) {
  }

  private record SavedLanguage(String rawContent, LocalizationSnapshot snapshot) {
  }

  private static List<String> readLines(String key, JsonArray array) {
    List<String> lines = new ArrayList<>(array.size());
    for (JsonElement value : array) {
      if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
        throw new IllegalArgumentException("Locale line must be text: " + key);
      }
      lines.add(value.getAsString());
    }
    return lines;
  }

  private static Component render(LocalizationSnapshot snapshot, MessageKey key, MessageArgs arguments) {
    if (key instanceof TextKey textKey) {
      ResolvedText resolved = snapshot.resolve(textKey, arguments);
      return renderTemplate(key, resolved.template(), resolved.arguments());
    }
    if (key instanceof LinesKey linesKey) {
      ResolvedLines resolved = snapshot.resolve(linesKey, arguments);
      return renderTemplate(key, String.join("\n", resolved.lines()), resolved.arguments());
    }
    if (key instanceof PluralKey pluralKey) {
      ResolvedText resolved = snapshot.resolve(pluralKey, arguments);
      return renderTemplate(key, resolved.template(), resolved.arguments());
    }
    throw new IllegalArgumentException("Unsupported message key: " + key.id());
  }

  private static Component renderTemplate(MessageKey key, String ownerTemplate, MessageArgs arguments) {
    String template = owned(ownerTemplate);
    if (isRawTextKey(key.id())) {
      return Component.text(interpolate(template, arguments, false));
    }
    return MINI_MESSAGE.deserialize(interpolate(normalizeTemplate(template), arguments, true));
  }

  private static String normalizeTemplate(String template) {
    String cached = NORMALIZED_TEMPLATES.get(template);
    if (cached != null) {
      return cached;
    }
    String normalized = MINI_MESSAGE.stripTags(template).equals(template)
        ? MINI_MESSAGE.serialize(MiniMessage.miniMessage().deserialize(ComponentText.normalizeMarkup(template)))
        : template;
    synchronized (NORMALIZED_TEMPLATES) {
      if (NORMALIZED_TEMPLATES.size() >= MAX_NORMALIZED_TEMPLATES) {
        NORMALIZED_TEMPLATES.clear();
      }
      NORMALIZED_TEMPLATES.put(template, normalized);
    }
    return normalized;
  }

  private static String interpolate(String template, MessageArgs arguments, boolean escapeMiniMessage) {
    StringBuilder output = new StringBuilder(template.length());
    int index = 0;
    while (index < template.length()) {
      char current = template.charAt(index);
      if (current == '{' && index + 1 < template.length() && template.charAt(index + 1) == '{') {
        output.append('{');
        index += 2;
        continue;
      }
      if (current == '}' && index + 1 < template.length() && template.charAt(index + 1) == '}') {
        output.append('}');
        index += 2;
        continue;
      }
      if (current != '{') {
        output.append(current);
        index++;
        continue;
      }
      int end = template.indexOf('}', index + 1);
      String name = template.substring(index + 1, end);
      MessageArgument argument = arguments.require(name);
      String replacement = String.valueOf(argument.value());
      if (escapeMiniMessage && argument.kind() == MessageArgumentKind.UNTRUSTED) {
        replacement = stripLegacyCodes(replacement).replace("\\", "\\\\").replace("<", "\\<");
      }
      output.append(replacement);
      index = end + 1;
    }
    return output.toString();
  }

  private static String stripLegacyCodes(String value) {
    int marker = value.indexOf('§');
    if (marker < 0) {
      return value;
    }
    StringBuilder output = new StringBuilder(value.length());
    output.append(value, 0, marker);
    for (int index = marker; index < value.length(); index++) {
      char current = value.charAt(index);
      if (current != '§') {
        output.append(current);
        continue;
      }
      if (index + 1 < value.length() && LEGACY_CODES.indexOf(Character.toLowerCase(value.charAt(index + 1))) >= 0) {
        index++;
      }
    }
    return output.toString();
  }

  private static MessageArgs arguments(MessageArgument... arguments) {
    MessageArgs.Builder builder = MessageArgs.builder();
    if (arguments != null) {
      for (MessageArgument argument : arguments) {
        builder.add(argument);
      }
    }
    return builder.build();
  }

  private static String canonicalLocale(String locale) {
    String value = LanguageDirectory.requireLocale(locale == null || locale.isBlank() ? CATALOG.englishLocale() : locale);
    if (CATALOG.englishLocale().equalsIgnoreCase(value)) {
      return CATALOG.englishLocale();
    }
    LanguageSourceManifest activeManifest = manifest;
    if (activeManifest != null && activeManifest.contains(value)) {
      return activeManifest.canonical(value);
    }
    return value;
  }

  private static void validateCatalogTemplates() {
    for (MessageKey key : CATALOG.keys()) {
      MessageValue value = key.englishValue();
      if (value instanceof TextValue text) {
        validateTemplate("catalog:" + key.id(), key.id(), text.template());
      } else if (value instanceof LinesValue lines) {
        validateLines("catalog:" + key.id(), key.id(), lines.lines());
      }
    }
  }

  private static void validateLines(String path, String key, List<String> lines) {
    for (int index = 0; index < lines.size(); index++) {
      validateTemplate(path + "[" + index + "]", key, lines.get(index));
    }
  }

  private static void validateTemplate(String path, String key, String template) {
    TextValue value = new TextValue(template);
    if (isRawTextKey(key)) {
      return;
    }
    validatePlaceholderPlacement(path, template);
    MessageArgs.Builder arguments = MessageArgs.builder();
    for (String placeholder : value.placeholders()) {
      arguments.untrusted(placeholder, "value");
    }
    try {
      MINI_MESSAGE.deserialize(interpolate(normalizeTemplate(template), arguments.build(), true));
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException(path + ": invalid MiniMessage", exception);
    }
  }

  private static void validatePlaceholderPlacement(String path, String template) {
    boolean insideTag = false;
    for (int index = 0; index < template.length(); index++) {
      char current = template.charAt(index);
      if (current == '\\') {
        index++;
        continue;
      }
      if (current == '<') {
        insideTag = true;
        continue;
      }
      if (current == '>') {
        insideTag = false;
        continue;
      }
      if (insideTag && current == '{' && (index + 1 >= template.length() || template.charAt(index + 1) != '{')) {
        throw new IllegalArgumentException(path + ": message placeholders cannot be used inside MiniMessage tags");
      }
    }
  }

  private static boolean isRawTextKey(String key) {
    return key.startsWith("config.documentation.annotation.")
        || key.startsWith("renderer.")
        || (key.startsWith("test.") && !key.startsWith("test.result."));
  }

  private static void reportRejectedReload(String locale, LocalizationReloadResult result) {
    error("Rejected locale reload for " + locale + "; continuing with " + activeLocale + ".");
    List<LocalizationIssue> issues = result.validation().errors();
    for (int index = 0; index < Math.min(issues.size(), MAX_REPORTED_ISSUES); index++) {
      LocalizationIssue issue = issues.get(index);
      error(issue.source() + " [" + issue.key() + "]: " + issue.detail());
    }
    if (issues.size() > MAX_REPORTED_ISSUES) {
      error((issues.size() - MAX_REPORTED_ISSUES) + " additional locale errors were omitted.");
    }
    if (result.failure() != null) {
      platform().reportError("Locale reload failed for " + locale, result.failure());
    }
  }

  private static Optional<ReactCommandSender> commandSender(Object sender) {
    if (sender == null) {
      return Optional.empty();
    }
    if (sender instanceof ReactCommandSender commandSender) {
      return Optional.of(commandSender);
    }
    if (sender instanceof VolmitSender volmitSender) {
      return Optional.of(volmitSender.getS());
    }
    ReactPlatform platform = ReactPlatforms.getOrNull();
    return platform == null ? Optional.empty() : platform.commandSender(sender);
  }

  private static ReactPlatform platform() {
    return ReactPlatforms.get();
  }

  private static Optional<LanguageHost> host() {
    ReactPlatform platform = ReactPlatforms.getOrNull();
    return platform == null ? Optional.empty() : platform.languageHost();
  }

  private static String configuredLanguage() {
    return host().map(LanguageHost::configuredLanguage).orElse(CATALOG.englishLocale());
  }

  private static Logger logger() {
    return host().map(LanguageHost::logger).orElseGet(() -> Logger.getLogger("React"));
  }

  private static void noteSelfWrite(File file, String content) {
    host().ifPresent(languageHost -> languageHost.noteSelfWrite(file, content));
  }

  private static void info(String message) {
    platform().info(message);
  }

  private static void verbose(String message) {
    platform().verbose(message);
  }

  private static void verbose(String message, Throwable failure) {
    Optional<LanguageHost> languageHost = host();
    if (languageHost.isPresent()) {
      languageHost.get().verbose(message, failure);
      return;
    }
    platform().verbose(message + ": " + failure);
  }

  private static void warn(String message, Throwable failure) {
    Optional<LanguageHost> languageHost = host();
    if (languageHost.isPresent()) {
      languageHost.get().warn(message, failure);
      return;
    }
    platform().warn(message + ": " + failure);
  }

  private static void error(String message) {
    Optional<LanguageHost> languageHost = host();
    if (languageHost.isPresent()) {
      languageHost.get().error(message);
      return;
    }
    platform().warn(message);
  }

  public record PreparedReload(
      LocalizationSnapshot snapshot,
      String requestedLocale,
      String normalizedLocale,
      boolean serverDefault,
      boolean unchanged
  ) {
  }
}
