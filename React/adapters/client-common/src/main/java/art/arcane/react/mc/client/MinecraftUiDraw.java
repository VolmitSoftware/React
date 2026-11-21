package art.arcane.react.mc.client;

import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

import java.util.HashMap;
import java.util.Map;

/**
 * {@link UiDraw} over the frame's {@link GuiGraphicsExtractor}, render thread only. Text uses the active style's
 * font providers, one per weight and size so glyphs are never scaled; styled text and its width are cached per font
 * so steady frames allocate nothing.
 */
final class MinecraftUiDraw implements UiDraw {
    private static final int TEXT_CACHE_LIMIT = 2048;
    /** Minecraft puts every font's baseline 7 units below the draw position. */
    private static final int BASELINE = 7;
    private static final int ITEM_PIXELS = 16;
    /** Minecraft declares no logo; its owner rows show a grass block. */
    private static final String VANILLA_ICON = "minecraft:grass_block";
    private static final int SLOTS_PER_STYLE = 2 * UiFont.values().length;
    /** Glyphs are rasterised at the GUI scale (capped) so each texel lands on one screen pixel and thin strokes survive. */
    private static final int MAX_OVERSAMPLE = 4;
    private static final int SLOTS_PER_SCALE = Style.values().length * SLOTS_PER_STYLE;

    private final FontDescription[] fonts = new FontDescription[MAX_OVERSAMPLE * SLOTS_PER_SCALE];
    @SuppressWarnings("unchecked")
    private final Map<String, Line>[] lines = new Map[MAX_OVERSAMPLE * SLOTS_PER_SCALE];
    private final GameIcons icons;
    private GuiGraphicsExtractor graphics;

    MinecraftUiDraw(GameIcons icons) {
        this.icons = icons;
    }

    MinecraftUiDraw bind(GuiGraphicsExtractor frame) {
        graphics = frame;
        return this;
    }

    @Override
    public int width() {
        return graphics.guiWidth();
    }

    @Override
    public int height() {
        return graphics.guiHeight();
    }

    @Override
    public double guiScale() {
        return Minecraft.getInstance().getWindow().getGuiScale();
    }

    @Override
    public void fill(int left, int top, int right, int bottom, int argb) {
        if ((argb >>> 24) != 0) {
            graphics.fill(left, top, right, bottom, argb);
        }
    }

    @Override
    public void hairlineH(int x0, int x1, int y, int argb) {
        int scale = physical();
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(1.0F / scale, 1.0F / scale);
        graphics.fill(Math.min(x0, x1) * scale, y * scale, Math.max(x0, x1) * scale, y * scale + 1, argb);
        pose.popMatrix();
    }

    @Override
    public void hairlineV(int x, int y0, int y1, int argb) {
        int scale = physical();
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.scale(1.0F / scale, 1.0F / scale);
        graphics.fill(x * scale, Math.min(y0, y1) * scale, x * scale + 1, Math.max(y0, y1) * scale, argb);
        pose.popMatrix();
    }

    @Override
    public void text(String text, int x, int y, int argb, UiFont font, boolean strong) {
        if ((argb >>> 24) != 0 && !text.isEmpty()) {
            graphics.text(mcFont(), line(text, font, strong).text, x, y + drop(font), argb, false);
        }
    }

    @Override
    public int textWidth(String text, UiFont font, boolean strong) {
        return text.isEmpty() ? 0 : line(text, font, strong).width;
    }

    @Override
    public int lineHeight(UiFont font) {
        return font.size();
    }

    @Override
    public void blit(UiSurface surface, int x, int y, int w, int h, float alpha) {
        if (!(surface instanceof MinecraftUiSurfaces.Surface) || alpha <= 0.0F) {
            return;
        }
        Identifier texture = ((MinecraftUiSurfaces.Surface) surface).prepare();
        if (texture == null) {
            return;
        }
        int pixelWidth = surface.pixelWidth();
        int pixelHeight = surface.pixelHeight();
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, w, h, pixelWidth, pixelHeight, pixelWidth, pixelHeight,
                white(alpha));
    }

    @Override
    public void pushScissor(int left, int top, int right, int bottom) {
        graphics.enableScissor(left, top, right, bottom);
    }

    @Override
    public void popScissor() {
        graphics.disableScissor();
    }

    @Override
    public void pushPose() {
        graphics.pose().pushMatrix();
    }

    @Override
    public void popPose() {
        graphics.pose().popMatrix();
    }

    @Override
    public void translate(float x, float y) {
        graphics.pose().translate(x, y);
    }

    @Override
    public void scale(float factor) {
        graphics.pose().scale(factor, factor);
    }

    @Override
    public void item(String itemId, int x, int y, int size) {
        if (!stack(icons.item(itemId), x, y, size)) {
            glyph(Glyph.CHUNK, x, y, size, Tokens.current().theme().sub());
        }
    }

    @Override
    public void entity(String entityTypeId, int x, int y, int size) {
        if (!stack(icons.entity(entityTypeId), x, y, size)) {
            glyph(Glyph.ENTITY, x, y, size, Tokens.current().theme().sub());
        }
    }

    @Override
    public void block(String blockId, int x, int y, int size) {
        if (!stack(icons.block(blockId), x, y, size)) {
            glyph(Glyph.CHUNK, x, y, size, Tokens.current().theme().sub());
        }
    }

    @Override
    public void ownerIcon(String ownerId, int x, int y, int size) {
        GameIcons.Owner owner = icons.owner(ownerId);
        if (owner.vanilla() && stack(icons.block(VANILLA_ICON), x, y, size)) {
            return;
        }
        if (owner.texture() != null) {
            int longEdge = Math.max(owner.width(), owner.height());
            int drawWidth = Math.max(1, size * owner.width() / longEdge);
            int drawHeight = Math.max(1, size * owner.height() / longEdge);
            graphics.blit(RenderPipelines.GUI_TEXTURED, owner.texture(), x + (size - drawWidth) / 2, y + (size - drawHeight) / 2, 0.0F,
                    0.0F, drawWidth, drawHeight, owner.width(), owner.height(), owner.width(), owner.height());
            return;
        }
        Theme theme = Tokens.current().theme();
        fill(x, y, x + size, y + size, theme.dim());
        hairlineH(x, x + size, y, theme.line());
        hairlineH(x, x + size, y + size, theme.line());
        hairlineV(x, y, y + size, theme.line());
        hairlineV(x + size, y, y + size, theme.line());
        String monogram = size >= 14 ? owner.monogram() : owner.monogram().substring(0, 1);
        UiFont font = size >= 14 ? UiFont.BODY : UiFont.CAPTION;
        text(monogram, x + (size - textWidth(monogram, font, true)) / 2, y + (size - font.size()) / 2, theme.text(), font, true);
    }

    private boolean stack(ItemStack stack, int x, int y, int size) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (size == ITEM_PIXELS) {
            graphics.item(stack, x, y);
            return true;
        }
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(size / (float) ITEM_PIXELS, size / (float) ITEM_PIXELS);
        graphics.item(stack, 0, 0);
        pose.popMatrix();
        return true;
    }

    private Line line(String text, UiFont font, boolean strong) {
        Style style = Tokens.current().style();
        int oversample = Math.min(MAX_OVERSAMPLE, physical());
        int slot = (oversample - 1) * SLOTS_PER_SCALE + style.ordinal() * SLOTS_PER_STYLE
                + (strong && font != UiFont.HERO ? UiFont.values().length : 0) + font.ordinal();
        Map<String, Line> cache = lines[slot];
        if (cache == null) {
            cache = new HashMap<>();
            lines[slot] = cache;
            fonts[slot] = new FontDescription.Resource(Identifier.parse(fontId(style, font, strong, oversample)));
        }
        Line line = cache.get(text);
        if (line == null) {
            if (cache.size() >= TEXT_CACHE_LIMIT) {
                cache.clear();
            }
            FormattedCharSequence sequence = Component.literal(text)
                    .withStyle(net.minecraft.network.chat.Style.EMPTY.withFont(fonts[slot])).getVisualOrderText();
            line = new Line(sequence, mcFont().width(sequence));
            cache.put(text, line);
        }
        return line;
    }

    /** The style's font for this size and oversample: body and hero fonts plus caption and title sizes beside them. */
    static String fontId(Style style, UiFont font, boolean strong, int oversample) {
        String base = style.font(font, strong);
        String sized = font == UiFont.CAPTION || font == UiFont.TITLE ? base + "_" + font.size() : base;
        return sized + "_x" + oversample;
    }

    /** Moves text down so its baseline sits where a {@code size}-unit line expects it. */
    static int drop(UiFont font) {
        return Math.round(font.size() * BASELINE / 9.0F) - BASELINE;
    }

    private static int physical() {
        return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
    }

    private static int white(float alpha) {
        return Math.round(Math.min(1.0F, alpha) * 255.0F) << 24 | 0xFFFFFF;
    }

    private static Font mcFont() {
        return Minecraft.getInstance().font;
    }

    private static final class Line {
        private final FormattedCharSequence text;
        private final int width;

        private Line(FormattedCharSequence text, int width) {
            this.text = text;
            this.width = width;
        }
    }
}
