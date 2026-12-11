package art.arcane.react.mc.client;

import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The native screen that shows a {@link UiScreen}. Over a world it draws no vanilla backdrop; the UI paints its own. */
final class MinecraftUiScreen extends Screen {
    private final MinecraftUiHost host;
    private final UiScreen content;
    private final MinecraftUiDraw draw;
    private int heldButton = -1;
    private boolean restoreHud;

    MinecraftUiScreen(MinecraftUiHost host, UiScreen content, MinecraftUiDraw draw) {
        super(Component.empty());
        this.host = host;
        this.content = content;
        this.draw = draw;
    }

    UiScreen content() {
        return content;
    }

    static int modifiers(int bits) {
        int modifiers = 0;
        if ((bits & InputConstants.MOD_SHIFT) != 0) {
            modifiers |= UiKeys.MOD_SHIFT;
        }
        if ((bits & InputConstants.MOD_CONTROL) != 0) {
            modifiers |= UiKeys.MOD_CONTROL;
        }
        if ((bits & InputConstants.MOD_ALT) != 0) {
            modifiers |= UiKeys.MOD_ALT;
        }
        if ((bits & InputConstants.MOD_SUPER) != 0) {
            modifiers |= UiKeys.MOD_SUPER;
        }
        return modifiers;
    }

    static int button(int nativeButton) {
        if (nativeButton == InputConstants.MOUSE_BUTTON_LEFT) {
            return UiKeys.MOUSE_LEFT;
        }
        if (nativeButton == InputConstants.MOUSE_BUTTON_RIGHT) {
            return UiKeys.MOUSE_RIGHT;
        }
        if (nativeButton == InputConstants.MOUSE_BUTTON_MIDDLE) {
            return UiKeys.MOUSE_MIDDLE;
        }
        return nativeButton - InputConstants.MOUSE_BUTTON_4 + 3;
    }

    private static UiMouseEvent mouse(UiMouseEvent.Action action, MouseButtonEvent event) {
        return new UiMouseEvent(action, event.x(), event.y(), button(event.button()), modifiers(event.modifiers()));
    }

    private static UiKeyEvent key(UiKeyEvent.Action action, KeyEvent event) {
        return new UiKeyEvent(action, McInput.toUi(event.key()), McInput.scanCode(event), modifiers(event.modifiers()));
    }

    @Override
    protected void init() {
        content.init(width, height);
    }

    @Override
    public void added() {
        super.added();
        host.shown(this);
        if (content.hidesGameHud() && !McCompat.gameHudHidden()) {
            McCompat.gameHudHidden(true);
            restoreHud = true;
        }
    }

    @Override
    public void removed() {
        if (restoreHud) {
            restoreHud = false;
            McCompat.gameHudHidden(false);
        }
        host.hidden(this);
        content.closed();
        super.removed();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (Minecraft.getInstance().level == null) {
            super.extractBackground(graphics, mouseX, mouseY, delta);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        content.render(draw.bind(graphics), mouseX, mouseY, Motion.now());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        heldButton = event.button();
        return content.mouse(mouse(UiMouseEvent.Action.PRESS, event)) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        heldButton = -1;
        return content.mouse(mouse(UiMouseEvent.Action.RELEASE, event)) || super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return content.mouse(mouse(UiMouseEvent.Action.DRAG, event)) || super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (heldButton < 0) {
            content.mouse(new UiMouseEvent(UiMouseEvent.Action.MOVE, mouseX, mouseY, -1, 0));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return content.scroll(mouseX, mouseY, vertical) || super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return content.key(key(UiKeyEvent.Action.PRESS, event)) || super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        return content.key(key(UiKeyEvent.Action.RELEASE, event)) || super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return content.character(event.codepoint(), 0) || super.charTyped(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
