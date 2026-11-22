package art.arcane.react.client.screen.menu;

import art.arcane.react.client.protocol.ScreenKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.controls.ScreenClient;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen PNGs of every menu view in every style, in MONO and one coloured theme. */
class MenuShotsTest {
  private static final List<Theme> THEMES = List.of(Theme.MONO, Theme.AMBER);

  @AfterAll
  static void restore() {
    Tokens.look(ClientLook.DEFAULT);
    Motion.clock(null);
  }

  @Test
  void rendersEveryViewInEveryStyle() throws IOException {
    Motion.clock(() -> 10_000L);
    for (Style style : Style.values()) {
      for (Theme theme : THEMES) {
        Motion.clock(() -> 0L);
        Tokens.look(new ClientLook(theme, style));
        for (String view : MenuTestSupport.VIEWS) {
          MenuTestSupport.Host host = new MenuTestSupport.Host();
          ScreenClient client = new ScreenClient((frame) -> true, () -> host);
          Motion.clock(() -> 10_000L);
          client.accept(new ServerFrame.Screen(1, ScreenKind.MENU, MenuTestSupport.menu(view)));
          client.menu().init(640, 360);
          Motion.clock(() -> 20_000L);
          Path out = Shots.directory().resolve("menu").resolve(view + "-" + style.id() + "-" + theme.id() + ".png");
          Shots.png(client.menu(), 640, 360, 2.0, out);
          assertTrue(Files.size(out) > 0);
        }
      }
    }
  }
}
