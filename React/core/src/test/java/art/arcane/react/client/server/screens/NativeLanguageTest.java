package art.arcane.react.client.server.screens;

import art.arcane.react.platform.SettingsAction;
import art.arcane.react.platform.SettingsClick;
import art.arcane.react.platform.SettingsScreen;
import art.arcane.react.platform.SettingsTile;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeLanguageTest {
  private static final List<String> LOCALES = List.of("de_DE", "en_US", "ja-JP");

  @Test
  void marksTheEffectiveLanguageForSelfAndTheDefaultForServer() {
    NativeLanguage.Snapshot state = new NativeLanguage.Snapshot("de_DE", "en_US", "de_DE");
    SettingsScreen self = NativeLanguage.screen(NativeLanguage.SELF, new NativeLanguage.Access(true, true), state, LOCALES);
    SettingsScreen server = NativeLanguage.screen(NativeLanguage.SERVER, new NativeLanguage.Access(true, true), state,
        LOCALES);

    assertEquals(Boolean.TRUE, tile(self, "locale-de_DE").data().get("current"));
    assertEquals(Boolean.FALSE, tile(self, "locale-en_US").data().get("current"));
    assertEquals(Boolean.TRUE, tile(server, "locale-en_US").data().get("current"));
    assertEquals(Boolean.TRUE, tile(self, "locale-en_US").data().get("server"));
    assertEquals("language", self.data().get("view"));
    assertEquals(Boolean.TRUE, self.data().get("rich"));
  }

  @Test
  void picksRunTheLanguageCommandArgumentsAndTilesNeverShareASlot() {
    NativeLanguage.Snapshot state = new NativeLanguage.Snapshot("de_DE", "en_US", "de_DE");
    SettingsScreen screen = NativeLanguage.screen(NativeLanguage.SELF, new NativeLanguage.Access(true, true), state,
        LOCALES);

    assertEquals(new SettingsAction.Custom("pick-locale", "ja-JP"),
        tile(screen, "locale-ja-JP").actionFor(SettingsClick.LEFT));
    assertEquals(new SettingsAction.Custom("scope", "server"), tile(screen, "scope-server").actionFor(SettingsClick.LEFT));
    assertEquals(new SettingsAction.Custom("reset", "reset"), tile(screen, "locale-reset").actionFor(SettingsClick.LEFT));
    Set<Integer> slots = new HashSet<>();
    for (SettingsTile tile : screen.tiles()) {
      assertTrue(slots.add(tile.slot(screen.columns())), tile.key());
    }
    String json = new String(MenuJson.encode(screen), StandardCharsets.UTF_8);
    assertTrue(json.contains("\"ops\":{\"pick-locale\":\"LEFT\"}"), json);
  }

  @Test
  void showsOnlyWhatThePlayerMayChange() {
    NativeLanguage.Snapshot state = new NativeLanguage.Snapshot("en_US", "en_US", "");
    SettingsScreen selfOnly = NativeLanguage.screen(NativeLanguage.SELF, new NativeLanguage.Access(true, false), state,
        LOCALES);

    assertNull(tile(selfOnly, "scope-self"));
    assertNull(tile(selfOnly, "locale-reset"));
    assertEquals(LOCALES.size(), selfOnly.tiles().size());
  }

  @Test
  void namesLanguagesInTheirOwnLanguage() {
    assertEquals("Deutsch (Deutschland)", NativeLanguage.nativeName("de_DE"));
    assertEquals("日本語 (日本)", NativeLanguage.nativeName("ja-JP"));
    assertEquals("Tiếng Việt", NativeLanguage.nativeName("vi_VI"));
    assertFalse(NativeLanguage.nativeName("en_US").isEmpty());
  }

  private static SettingsTile tile(SettingsScreen screen, String key) {
    for (SettingsTile tile : screen.tiles()) {
      if (tile.key().equals(key)) {
        return tile;
      }
    }
    return null;
  }
}
