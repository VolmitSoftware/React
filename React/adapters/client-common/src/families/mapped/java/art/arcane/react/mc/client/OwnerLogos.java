package art.arcane.react.mc.client;

/** Reads an installed mod's logo from the loader's mod metadata. */
@FunctionalInterface
public interface OwnerLogos {
    OwnerLogos NONE = (String modId) -> null;
    /** Logos shrink to this many pixels on their long edge. */
    int MAX_PIXELS = 64;

    /** The logo image file's bytes, or null when the mod is not installed or declares none. */
    byte[] logo(String modId);
}
