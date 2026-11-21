package art.arcane.react.mc.client;

import art.arcane.react.client.ClientKeyBind;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeys;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ClientGlueTest {
    private static final int[] UI_KEYS = {UiKeys.SPACE, UiKeys.A, UiKeys.C, UiKeys.H, UiKeys.R, UiKeys.V, UiKeys.X, UiKeys.Z,
        UiKeys.ESCAPE, UiKeys.ENTER, UiKeys.TAB, UiKeys.BACKSPACE, UiKeys.DELETE, UiKeys.RIGHT, UiKeys.LEFT, UiKeys.DOWN,
        UiKeys.UP, UiKeys.PAGE_UP, UiKeys.PAGE_DOWN, UiKeys.HOME, UiKeys.END, UiKeys.KP_ENTER, UiKeys.RIGHT_ALT, '0', '9'};

    @Test
    void everyUiKeyRoundTripsThroughTheNativeCode() {
        for (int key : UI_KEYS) {
            Assertions.assertEquals(key, McInput.toUi(McInput.toNative(key)), "key " + key);
        }
        for (ClientKeyBind bind : ClientKeyBind.values()) {
            if (bind.defaultKey() != UiKeys.UNBOUND) {
                Assertions.assertEquals(bind.defaultKey(), McInput.toUi(McInput.toNative(bind.defaultKey())), bind.name());
            }
        }
    }

    @Test
    void unknownNativeKeysAreUnbound() {
        Assertions.assertEquals(UiKeys.UNBOUND, McInput.toUi(-1));
    }

    @Test
    void everySizeWeightAndScaleHasItsOwnFontProvider() {
        Assertions.assertEquals("react:wire_7_x2", MinecraftUiDraw.fontId(Style.WIRE, UiFont.CAPTION, false, 2));
        Assertions.assertEquals("react:strip_strong_12_x3", MinecraftUiDraw.fontId(Style.STRIP, UiFont.TITLE, true, 3));
        Assertions.assertEquals("react:slab_x1", MinecraftUiDraw.fontId(Style.SLAB, UiFont.BODY, false, 1));
        Assertions.assertEquals("react:wire_hero_x4", MinecraftUiDraw.fontId(Style.WIRE, UiFont.HERO, true, 4));
        for (Style style : Style.values()) {
            for (UiFont font : UiFont.values()) {
                for (boolean strong : new boolean[] {false, true}) {
                    for (int oversample = 1; oversample <= 4; oversample++) {
                        String id = MinecraftUiDraw.fontId(style, font, strong, oversample);
                        String resource = "assets/react/font/" + id.substring(id.indexOf(':') + 1) + ".json";
                        Assertions.assertNotNull(ClientGlueTest.class.getClassLoader().getResource(resource), resource);
                    }
                }
            }
        }
    }

    @Test
    void textDropsSoEveryBaselineMatchesItsSize() {
        Assertions.assertEquals(-2, MinecraftUiDraw.drop(UiFont.CAPTION));
        Assertions.assertEquals(0, MinecraftUiDraw.drop(UiFont.BODY));
        Assertions.assertEquals(2, MinecraftUiDraw.drop(UiFont.TITLE));
        Assertions.assertEquals(7, MinecraftUiDraw.drop(UiFont.HERO));
    }

    @Test
    void ownerIdsNameTheModAndItsMonogram() {
        Assertions.assertEquals("create", GameIcons.modId("mod-create"));
        Assertions.assertEquals("worldedit", GameIcons.modId("plugin-WorldEdit"));
        Assertions.assertEquals("minecraft", GameIcons.modId("minecraft"));
        Assertions.assertEquals("FA", GameIcons.monogram("fabric-api"));
        Assertions.assertEquals("C", GameIcons.monogram("c"));
        Assertions.assertEquals("?", GameIcons.monogram("--"));
    }
}
