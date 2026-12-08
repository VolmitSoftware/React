package art.arcane.react.client.server.screens;

import art.arcane.react.localization.ReactLanguage;
import art.arcane.react.util.director.ReactDirector;
import art.arcane.react.platform.ReactCommandSender;
import art.arcane.react.platform.ReactPlatform;
import art.arcane.react.platform.ReactPlatforms;
import art.arcane.react.platform.ReactPlayer;
import art.arcane.react.platform.SettingsAction;
import art.arcane.react.platform.SettingsClick;
import art.arcane.react.platform.SettingsScreen;
import art.arcane.react.platform.SettingsScreenHost;
import art.arcane.react.platform.SettingsTile;
import art.arcane.react.util.common.scheduling.J;
import art.arcane.volmlib.util.localization.PluginLanguageService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The native language picker behind {@code /react language} for players whose client shows native screens. A pick runs
 * {@code /react language <scope> <locale>} through the platform's own language command, so the change, its checks and
 * its messages match the chat switcher exactly.
 */
public final class NativeLanguage {
  public static final String VIEW = "language";
  public static final String SELF = "self";
  public static final String SERVER = "server";
  static final String PICK = "pick-locale";
  static final String SCOPE = "scope";
  static final String RESET = "reset";
  private static final int POLL_TICKS = 5;
  private static final int POLL_LIMIT = 40;

  private NativeLanguage() {
  }

  /**
   * Opens the picker for {@code sender} on {@code scope} (null picks the player's own language when allowed).
   * {@code command} runs the platform's language command with the given arguments as {@code sender}. False when the
   * sender keeps the chat switcher: not a player, no native screen client, or no language they may change.
   */
  public static boolean open(ReactCommandSender sender, String scope, Consumer<String[]> command) {
    Optional<UUID> playerId = sender == null ? Optional.empty() : sender.playerId();
    PluginLanguageService languages = ReactLanguage.selections();
    if (playerId.isEmpty() || languages == null || !NativeScreens.shared().ready(playerId.get(), 0)) {
      return false;
    }
    Access access = new Access(canSelf(sender), canServer(sender));
    String chosen = scope != null ? scope : access.self() ? SELF : SERVER;
    if (chosen.equals(SELF) ? !access.self() : !access.server()) {
      return false;
    }
    return show(playerId.get(), chosen, access, command);
  }

  private static boolean show(UUID playerId, String scope, Access access, Consumer<String[]> command) {
    PluginLanguageService languages = ReactLanguage.selections();
    if (languages == null) {
      return false;
    }
    Snapshot state = Snapshot.of(languages, playerId);
    SettingsScreen screen = screen(scope, access, state, languages.availableLocales());
    return NativeScreens.shared().open(playerId, screen, new SettingsScreenHost.ClickHandler() {
      @Override
      public void onClick(UUID viewerId, SettingsTile tile, SettingsClick click, SettingsAction action) {
        if (!(action instanceof SettingsAction.Custom custom)) {
          return;
        }
        switch (custom.kind()) {
          case SCOPE:
            show(viewerId, custom.value(), access, command);
            break;
          case PICK:
            command.accept(new String[]{scope, custom.value()});
            refreshWhenChanged(viewerId, scope, access, command, state, 0);
            break;
          case RESET:
            command.accept(new String[]{SELF, RESET});
            refreshWhenChanged(viewerId, scope, access, command, state, 0);
            break;
          default:
            break;
        }
      }
    });
  }

  /** Reopens the picker once the selection lands, so the marks follow what was applied. */
  private static void refreshWhenChanged(UUID playerId, String scope, Access access, Consumer<String[]> command,
                                         Snapshot before, int attempt) {
    ReactPlatform platform = ReactPlatforms.getOrNull();
    Object handle = platform == null ? null : platform.player(playerId).map(ReactPlayer::handle).orElse(null);
    if (handle == null) {
      return;
    }
    J.runEntity(handle, () -> {
      PluginLanguageService languages = ReactLanguage.selections();
      if (languages == null || !NativeScreens.shared().hasMenu(playerId)) {
        return;
      }
      if (!Snapshot.of(languages, playerId).equals(before) || attempt + 1 >= POLL_LIMIT) {
        show(playerId, scope, access, command);
      } else {
        refreshWhenChanged(playerId, scope, access, command, before, attempt + 1);
      }
    }, POLL_TICKS);
  }

  static SettingsScreen screen(String scope, Access access, Snapshot state, List<String> locales) {
    String current = scope.equals(SELF) ? state.effective() : state.server();
    List<SettingsTile> tiles = new ArrayList<>();
    int slot = 0;
    if (access.self() && access.server()) {
      tiles.add(tile(slot++, "scope-self", "player_head", "", Map.of("role", "scope", "scope", SELF,
          "selected", scope.equals(SELF)), new SettingsAction.Custom(SCOPE, SELF)));
      tiles.add(tile(slot++, "scope-server", "command_block", "", Map.of("role", "scope", "scope", SERVER,
          "selected", scope.equals(SERVER)), new SettingsAction.Custom(SCOPE, SERVER)));
    }
    if (scope.equals(SELF) && !state.personal().isEmpty()) {
      tiles.add(tile(slot++, "locale-reset", "barrier", "", Map.of("role", "reset"),
          new SettingsAction.Custom(RESET, RESET)));
    }
    for (String locale : locales) {
      Map<String, Object> data = new LinkedHashMap<>();
      data.put("role", "locale");
      data.put("locale", locale);
      data.put("name", ReactLanguage.localeDisplayName(locale));
      data.put("native", nativeName(locale));
      data.put("completion", ReactLanguage.completion(locale));
      data.put("current", same(locale, current));
      data.put("server", same(locale, state.server()));
      tiles.add(tile(slot++, "locale-" + locale, "paper", locale, data, new SettingsAction.Custom(PICK, locale)));
    }
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("view", VIEW);
    data.put("rich", true);
    data.put("scope", scope);
    data.put("current", current);
    data.put("server", state.server());
    data.put("personal", state.personal());
    int rows = Math.max(1, (slot + SettingsScreen.CHEST_COLUMNS - 1) / SettingsScreen.CHEST_COLUMNS);
    return new SettingsScreen("Language", rows, "black_stained_glass_pane", tiles, SettingsScreen.CHEST_COLUMNS, data);
  }

  private static SettingsTile tile(int slot, String key, String icon, String name, Map<String, Object> data,
                                   SettingsAction action) {
    int row = slot / SettingsScreen.CHEST_COLUMNS;
    int position = slot % SettingsScreen.CHEST_COLUMNS - (SettingsScreen.CHEST_COLUMNS - 1) / 2;
    return new SettingsTile(key, position, row, icon, "paper", name, List.of(), false,
        Map.of(SettingsClick.LEFT, action), null, data);
  }

  /**
   * {@code locale}'s name in its own language, such as {@code Deutsch (Deutschland)}. The country is left out when the
   * code's region is not the one React names, as {@code vi_VI} is not the Virgin Islands.
   */
  static String nativeName(String locale) {
    String tag = locale == null ? "" : locale.trim().replace('_', '-');
    Locale parsed = Locale.forLanguageTag(tag);
    String language = parsed.getDisplayLanguage(parsed);
    if (language.isEmpty() || language.equalsIgnoreCase(parsed.getLanguage())) {
      return ReactLanguage.localeDisplayName(locale);
    }
    String name = language.substring(0, 1).toUpperCase(parsed) + language.substring(1);
    String country = parsed.getDisplayCountry(parsed);
    String englishCountry = parsed.getDisplayCountry(Locale.ENGLISH);
    boolean named = !country.isEmpty() && !country.equalsIgnoreCase(parsed.getCountry())
        && ReactLanguage.localeDisplayName(locale).contains(englishCountry);
    return named ? name + " (" + country + ")" : name;
  }

  static boolean canSelf(ReactCommandSender sender) {
    return sender.playerId().isPresent() && sender.hasPermission("volmit.language.self")
        && sender.hasPermission("react.language.self");
  }

  static boolean canServer(ReactCommandSender sender) {
    return sender.hasPermission("volmit.language.admin") || ReactDirector.canAdminister(sender);
  }

  private static boolean same(String first, String second) {
    return first != null && second != null && first.replace('-', '_').equalsIgnoreCase(second.replace('-', '_'));
  }

  record Access(boolean self, boolean server) {
  }

  record Snapshot(String effective, String server, String personal) {
    static Snapshot of(PluginLanguageService languages, UUID playerId) {
      return new Snapshot(languages.effectiveLocale(playerId), languages.defaultLocale(),
          languages.playerLocale(playerId).orElse(""));
    }
  }
}
