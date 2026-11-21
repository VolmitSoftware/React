package art.arcane.react.mc.client;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.UiSurface;

import java.util.Locale;

/**
 * The QA driver's check of every {@link UiDraw} primitive against the real game: the active style's three weights at
 * each size, hairlines, a surface blit, item, entity, block and owner icons, and glyphs.
 */
final class DrawProbeScreen implements UiScreen {
    private static final String[] ITEMS = {"minecraft:diamond_pickaxe", "minecraft:redstone", "minecraft:not_an_item"};
    private static final String[] ENTITIES = {"minecraft:zombie", "minecraft:villager", "minecraft:player"};
    private static final String[] BLOCKS = {"minecraft:chest", "minecraft:hopper", "minecraft:water"};
    private static final String[] OWNERS = {"mod-fabric-api-base", "mod-fabricloader", "mod-react", "minecraft"};
    private static final Glyph[] GLYPHS = {Glyph.TPS, Glyph.MSPT, Glyph.MEMORY, Glyph.ENTITY, Glyph.OWNER, Glyph.MAP};

    private UiSurface ramp;

    @Override
    public void init(int width, int height) {
        if (ramp == null) {
            ramp = ReactClient.surfaces().create(96, 24);
            int[] pixels = ramp.pixels();
            for (int y = 0; y < 24; y++) {
                for (int x = 0; x < 96; x++) {
                    int alpha = 255 * x / 95;
                    pixels[y * 96 + x] = (y % 6 == 0 ? 0xFF : alpha) << 24 | Tokens.current().theme().lineRgb();
                }
            }
            ramp.markDirty();
        }
    }

    @Override
    public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
        Theme theme = Tokens.current().theme();
        int left = 8;
        int top = 8;
        int right = draw.width() - 8;
        int bottom = draw.height() - 8;
        draw.fill(left, top, right, bottom, theme.panel());
        draw.hairlineH(left, right, top, theme.line());
        draw.hairlineH(left, right, bottom, theme.line());
        draw.hairlineV(left, top, bottom, theme.line());
        draw.hairlineV(right, top, bottom, theme.line());
        int x = left + 8;
        int y = top + 6;
        draw.text(Tokens.current().style().id().toUpperCase(Locale.ROOT) + "  " + theme.id().toUpperCase(Locale.ROOT)
                + "  x" + (int) draw.guiScale(), x, y, theme.sub(), UiFont.CAPTION, true);
        y += 12;
        for (UiFont font : UiFont.values()) {
            String regular = font.name() + " Aa 0123456789 %";
            draw.text(regular, x, y, theme.text(), font);
            int width = draw.textWidth(regular, font);
            draw.hairlineH(x, x + width, y + draw.lineHeight(font), theme.dim());
            draw.text("strong", x + width + 8, y, theme.text(), font, true);
            y += draw.lineHeight(font) + 4;
        }
        draw.text("GOOD", x, y, Tokens.GOOD, UiFont.BODY, true);
        draw.text("WARN", x + 36, y, Tokens.WARN, UiFont.BODY, true);
        draw.text("BAD", x + 72, y, Tokens.BAD, UiFont.BODY, true);
        y += 14;
        draw.blit(ramp, x, y, 96, 24, 1.0F);
        y += 30;
        int iconX = x;
        for (String item : ITEMS) {
            draw.item(item, iconX, y, 16);
            iconX += 20;
        }
        iconX += 8;
        for (String entity : ENTITIES) {
            draw.entity(entity, iconX, y, 16);
            iconX += 20;
        }
        iconX += 8;
        for (String block : BLOCKS) {
            draw.block(block, iconX, y, 16);
            iconX += 20;
        }
        y += 22;
        iconX = x;
        for (String owner : OWNERS) {
            draw.ownerIcon(owner, iconX, y, 16);
            draw.ownerIcon(owner, iconX + 20, y + 4, 12);
            iconX += 40;
        }
        iconX += 8;
        for (Glyph glyph : GLYPHS) {
            draw.glyph(glyph, iconX, y, 12, theme.line());
            iconX += 16;
        }
        draw.pushScissor(right - 60, top + 4, right - 4, top + 20);
        draw.text("scissored text runs past its box", right - 60, top + 8, theme.text(), UiFont.CAPTION);
        draw.popScissor();
    }

    @Override
    public void closed() {
        if (ramp != null) {
            ramp.close();
            ramp = null;
        }
    }
}
