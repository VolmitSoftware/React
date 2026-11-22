package art.arcane.react.mc.client;

import art.arcane.react.client.ui.UiKeys;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLVideo;

/**
 * This version's input and window glue. Minecraft here reports SDL scancodes; the UI speaks GLFW key codes, so keys
 * translate both ways through one table.
 */
final class McInput {
    private static final int[] SDL_TO_GLFW = new int[512];
    private static final int[] GLFW_TO_SDL = new int[512];

    static {
        for (int letter = 0; letter < 26; letter++) {
            pair(4 + letter, UiKeys.A + letter);
        }
        for (int digit = 1; digit <= 9; digit++) {
            pair(29 + digit, 48 + digit);
        }
        pair(39, 48);
        pair(40, UiKeys.ENTER);
        pair(41, UiKeys.ESCAPE);
        pair(42, UiKeys.BACKSPACE);
        pair(43, UiKeys.TAB);
        pair(44, UiKeys.SPACE);
        pair(45, 45);
        pair(46, 61);
        pair(47, 91);
        pair(48, 93);
        pair(49, 92);
        pair(51, 59);
        pair(52, 39);
        pair(53, 96);
        pair(54, 44);
        pair(55, 46);
        pair(56, 47);
        for (int function = 0; function < 12; function++) {
            pair(58 + function, 290 + function);
        }
        pair(73, 260);
        pair(74, UiKeys.HOME);
        pair(75, UiKeys.PAGE_UP);
        pair(76, UiKeys.DELETE);
        pair(77, UiKeys.END);
        pair(78, UiKeys.PAGE_DOWN);
        pair(79, UiKeys.RIGHT);
        pair(80, UiKeys.LEFT);
        pair(81, UiKeys.DOWN);
        pair(82, UiKeys.UP);
        pair(88, UiKeys.KP_ENTER);
        pair(224, 341);
        pair(225, 340);
        pair(226, 342);
        pair(227, 343);
        pair(228, 345);
        pair(229, 344);
        pair(230, UiKeys.RIGHT_ALT);
        pair(231, 347);
    }

    private McInput() {
    }

    private static void pair(int sdl, int glfw) {
        SDL_TO_GLFW[sdl] = glfw;
        GLFW_TO_SDL[glfw] = sdl;
    }

    /** The GLFW code of a native key, or {@link UiKeys#UNBOUND}. */
    static int toUi(int nativeKey) {
        int glfw = nativeKey >= 0 && nativeKey < SDL_TO_GLFW.length ? SDL_TO_GLFW[nativeKey] : 0;
        return glfw == 0 ? UiKeys.UNBOUND : glfw;
    }

    /** The native code of a GLFW key, or {@code InputConstants.UNKNOWN}'s value. */
    static int toNative(int uiKey) {
        int sdl = uiKey >= 0 && uiKey < GLFW_TO_SDL.length ? GLFW_TO_SDL[uiKey] : 0;
        return sdl == 0 ? InputConstants.UNKNOWN.getValue() : sdl;
    }

    /** The keyboard binding for a GLFW key, or {@code InputConstants.UNKNOWN}. */
    static InputConstants.Key binding(int uiKey) {
        int key = uiKey == UiKeys.UNBOUND ? InputConstants.UNKNOWN.getValue() : toNative(uiKey);
        return key == InputConstants.UNKNOWN.getValue() ? InputConstants.UNKNOWN : InputConstants.Type.KEYBOARD.getOrCreate(key);
    }

    /** The GLFW code a mapping is bound to, or {@link UiKeys#UNBOUND} for none or a mouse button. */
    static int bound(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.KEYBOARD ? toUi(key.getValue()) : UiKeys.UNBOUND;
    }

    static int scanCode(KeyEvent event) {
        return event.key();
    }

    static boolean down(int uiKey) {
        int key = toNative(uiKey);
        return key != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(key);
    }

    /** Hides the game window without giving it focus; used only by the QA driver. */
    static void hideWindow() {
        SDLVideo.SDL_HideWindow(Minecraft.getInstance().getWindow().handle());
    }
}
