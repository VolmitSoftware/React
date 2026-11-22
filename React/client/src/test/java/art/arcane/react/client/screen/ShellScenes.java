package art.arcane.react.client.screen;

import art.arcane.react.client.testing.Scene;
import art.arcane.react.client.testing.SceneSet;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.kit.Component;

import java.util.List;

/** The shell's own parts for the layout parity check: the top bar, wide and compact, and the palette. */
public final class ShellScenes implements SceneSet {
  private static final List<String> TITLES = List.of("Health", "Load", "Maps", "Controls");
  private static final List<Glyph> GLYPHS = List.of(Glyph.TPS, Glyph.OWNER, Glyph.MAP, Glyph.CONFIG);

  @Override
  public List<Scene> scenes() {
    return List.of(new Scene("shell-wide", 640, 360, () -> parts(616, false)),
        new Scene("shell-compact", 320, 180, () -> parts(296, true)));
  }

  private static List<Component> parts(int frameW, boolean compact) {
    TopBar bar = new TopBar(TITLES, GLYPHS, (int at) -> {
    }, () -> {
    });
    bar.compact(compact);
    bar.selected(1);
    bar.locked(3, true);
    bar.role("Admin");
    bar.bounds(12, 12, frameW, Tokens.TOPBAR);
    PaletteIndex index = new PaletteIndex();
    Router router = new Router();
    Palette palette = new Palette(index, router, () -> {
      index.clear();
      PaletteSink sink = index.sink("health");
      for (String title : TITLES) {
        sink.add(new PaletteEntry(PaletteEntry.Kind.PLACE, title, title, () -> "--", () -> {
        }, null));
      }
    }, () -> "health");
    palette.bounds(12 + frameW / 4, 72, frameW / 2, Tokens.ROW_CONTROL + 4 * Tokens.ROW);
    palette.open("", null, null);
    return List.of(bar, palette);
  }
}
