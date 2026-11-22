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
        return minecraft.options.hideGui || minecraft.options.renderDebug;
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

    /** The build shifts this version's fonts so each baseline already sits where its size expects it. */
    static int textDrop(UiFont font) {
        return 0;
    }
}
