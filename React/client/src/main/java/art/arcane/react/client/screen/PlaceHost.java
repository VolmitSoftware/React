package art.arcane.react.client.screen;

import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.ui.kit.FocusChain;
import art.arcane.react.client.ui.kit.Slip;

import java.util.function.Consumer;

/** What the console shell offers the place it hosts. */
public interface PlaceHost {
  /** Goes to {@code route}, in this place or another. */
  void go(Route route);

  /** Opens the palette narrowed to {@code kindFilter} (a {@link PaletteEntry.Kind} name, or null for all). */
  void palette(String kindFilter, Consumer<PaletteEntry> onPick);

  /** The status line's request feedback. */
  Slip slip();

  FocusChain focus();

  /** The place's session memory. */
  Memory memory();

  ClientSession session();

  void closeConsole();
}
