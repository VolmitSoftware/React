package art.arcane.react.client.screen;

/** Where a place adds its palette entries when the index rebuilds. */
@FunctionalInterface
public interface PaletteSink {
  void add(PaletteEntry entry);
}
