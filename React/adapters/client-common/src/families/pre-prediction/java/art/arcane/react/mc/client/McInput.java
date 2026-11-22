package art.arcane.react.mc.client;

import art.arcane.react.client.ui.UiKeys;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

/** This version's input and window glue. Minecraft here reports GLFW key codes, the same codes the UI uses. */
final class McInput {
    private McInput() {
    }

    static int toUi(int nativeKey) {
        return nativeKey < 0 ? UiKeys.UNBOUND : nativeKey;
    }

    static int toNative(int uiKey) {
        return uiKey;
    }

    static InputConstants.Key binding(int uiKey) {
        return uiKey == UiKeys.UNBOUND ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(uiKey);
    }

    /** The GLFW code a mapping is bound to, or {@link UiKeys#UNBOUND} for none, a scan code or a mouse button. */
    static int bound(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.KEYSYM ? toUi(key.getValue()) : UiKeys.UNBOUND;
    }

    static int scanCode(KeyEvent event) {
        return event.scancode();
    }

    static boolean down(int uiKey) {
        return uiKey != UiKeys.UNBOUND && InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), uiKey);
    }

    static void hideWindow() {
        GLFW.glfwHideWindow(Minecraft.getInstance().getWindow().handle());
    }
}
