package art.arcane.react.mc.client;

import art.arcane.react.client.ui.UiFont;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Screen, HUD and render-target access that moved between Minecraft versions. */
final class McCompat {
    private McCompat() {
    }

    static void show(Screen screen) {
        Minecraft.getInstance().setScreen(screen);
    }

    static Screen screen() {
        return Minecraft.getInstance().screen;
    }

    /** Whether vanilla hides the HUD this frame: F1, or the debug screen. */
    static boolean hudHidden() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen();
    }

    /** Whether the game HUD is switched off, as F1 does. */
    static boolean gameHudHidden() {
        return Minecraft.getInstance().options.hideGui;
    }

    static void gameHudHidden(boolean hidden) {
        Minecraft.getInstance().options.hideGui = hidden;
    }

    static RenderTarget mainTarget() {
        return Minecraft.getInstance().getMainRenderTarget();
    }

    /** Moves text down so its baseline sits where a {@code size}-unit line expects it; FreeType puts every baseline 7 units down. */
    static int textDrop(UiFont font) {
        return Math.round(font.size() * 7 / 9.0F) - 7;
    }
}
