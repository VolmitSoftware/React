package art.arcane.react.mc.client;

import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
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

    private static UiMouseEvent mouse(UiMouseEvent.Action action, double mouseX, double mouseY, int button) {
        return new UiMouseEvent(action, mouseX, mouseY, button, McInput.heldModifiers());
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
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        if (Minecraft.getInstance().level == null) {
            super.renderBackground(graphics, mouseX, mouseY, delta);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        content.render(draw.bind(graphics), mouseX, mouseY, Motion.now());
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        heldButton = button;
        return content.mouse(mouse(UiMouseEvent.Action.PRESS, mouseX, mouseY, button)) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        heldButton = -1;
        return content.mouse(mouse(UiMouseEvent.Action.RELEASE, mouseX, mouseY, button)) || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return content.mouse(mouse(UiMouseEvent.Action.DRAG, mouseX, mouseY, button))
                || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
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
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        return content.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, key, scanCode, McInput.modifiers(modifiers)))
                || super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scanCode, int modifiers) {
        return content.key(new UiKeyEvent(UiKeyEvent.Action.RELEASE, key, scanCode, McInput.modifiers(modifiers)))
                || super.keyReleased(key, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        return content.character(character, McInput.modifiers(modifiers)) || super.charTyped(character, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
