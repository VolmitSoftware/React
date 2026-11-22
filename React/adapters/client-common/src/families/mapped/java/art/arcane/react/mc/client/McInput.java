package art.arcane.react.mc.client;

import art.arcane.react.client.ui.UiKeys;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** This version's input and window glue. Minecraft here reports GLFW key codes, the codes the UI speaks. */
final class McInput {
    private McInput() {
    }

    /** The keyboard binding for a GLFW key, or {@code InputConstants.UNKNOWN}. */
    static InputConstants.Key binding(int uiKey) {
        return uiKey == UiKeys.UNBOUND ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(uiKey);
    }

    /** The GLFW code a mapping is bound to, or {@link UiKeys#UNBOUND} for none, a scan code or a mouse button. */
    static int bound(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.KEYSYM && key.getValue() >= 0 ? key.getValue() : UiKeys.UNBOUND;
    }

    static boolean down(int uiKey) {
        return uiKey != UiKeys.UNBOUND && InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), uiKey);
    }

    /** UI modifier bits from GLFW modifier bits. */
    static int modifiers(int bits) {
        int modifiers = 0;
        if ((bits & GLFW.GLFW_MOD_SHIFT) != 0) {
            modifiers |= UiKeys.MOD_SHIFT;
        }
        if ((bits & GLFW.GLFW_MOD_CONTROL) != 0) {
            modifiers |= UiKeys.MOD_CONTROL;
        }
        if ((bits & GLFW.GLFW_MOD_ALT) != 0) {
            modifiers |= UiKeys.MOD_ALT;
        }
        if ((bits & GLFW.GLFW_MOD_SUPER) != 0) {
            modifiers |= UiKeys.MOD_SUPER;
        }
        return modifiers;
    }

    /** The modifiers held now, for pointer events that do not carry them. */
    static int heldModifiers() {
        long window = Minecraft.getInstance().getWindow().getWindow();
        int modifiers = 0;
        if (InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT)) {
            modifiers |= UiKeys.MOD_SHIFT;
        }
        if (InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_CONTROL)) {
            modifiers |= UiKeys.MOD_CONTROL;
        }
        if (InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_ALT) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_ALT)) {
            modifiers |= UiKeys.MOD_ALT;
        }
        return modifiers;
    }

    /** Hides the game window without giving it focus; used only by the QA driver. */
    static void hideWindow() {
        GLFW.glfwHideWindow(Minecraft.getInstance().getWindow().getWindow());
    }
}
