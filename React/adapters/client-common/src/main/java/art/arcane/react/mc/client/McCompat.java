package art.arcane.react.mc.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Screen, HUD and render-target access that moved between Minecraft versions. */
final class McCompat {
    private McCompat() {
    }

    static void show(Screen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }

    static Screen screen() {
        return Minecraft.getInstance().gui.screen();
    }

    /** Whether vanilla hides the HUD this frame: F1, or the debug screen. */
    static boolean hudHidden() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.gui.hud.isHidden() || minecraft.getDebugOverlay().showDebugScreen();
    }

    static RenderTarget mainTarget() {
        return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }

    static void clearToasts() {
        Minecraft.getInstance().gui.toastManager().clear();
    }
}
