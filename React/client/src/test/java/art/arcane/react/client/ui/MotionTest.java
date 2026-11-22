package art.arcane.react.client.ui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MotionTest {
  @AfterEach
  void restore() {
    Motion.clock(null);
    Motion.reduced(false);
  }

  @Test
  void progressFollowsTheClock() {
    long[] now = {1000L};
    Motion.clock(() -> now[0]);
    assertEquals(0.0F, Motion.progress(1000L, 100L));
    now[0] = 1050L;
    assertEquals(0.5F, Motion.progress(1000L, 100L));
    now[0] = 2000L;
    assertEquals(1.0F, Motion.progress(1000L, 100L));
    now[0] = 1000L;
    Motion.reduced(true);
    assertEquals(1.0F, Motion.progress(1000L, 100L));
  }

  @Test
  void systemClockIsTheWallClockScreensRenderWith() {
    long before = System.currentTimeMillis();
    long now = Motion.now();
    assertTrue(now >= before && now <= System.currentTimeMillis());
  }

  @Test
  void easingAndMixHitTheirEnds() {
    assertEquals(0.0F, Motion.Ease.outCubic(0.0F));
    assertEquals(1.0F, Motion.Ease.outCubic(1.0F));
    assertEquals(0xFF000000, Motion.mix(0xFF000000, 0x00FFFFFF, 0.0F));
    assertEquals(0x00FFFFFF, Motion.mix(0xFF000000, 0x00FFFFFF, 1.0F));
    assertEquals(0x80808080, Motion.mix(0x00000000, 0xFFFFFFFF, 0.5F));
  }

  @Test
  void lookChangesReachListeners() {
    ClientLook[] seen = new ClientLook[1];
    java.util.function.Consumer<ClientLook> listener = (ClientLook look) -> seen[0] = look;
    Tokens.look(ClientLook.DEFAULT);
    Tokens.listen(listener);
    try {
      Tokens.cycleTheme();
      assertEquals(Theme.CYAN, seen[0].theme());
      assertEquals(Theme.MONO, Tokens.previous().theme());
      Tokens.style(Style.SLAB);
      assertEquals("react:slab_hero", Tokens.current().style().font(UiFont.HERO, false));
      assertEquals("react:slab_strong", Tokens.current().style().font(UiFont.BODY, true));
    } finally {
      Tokens.unlisten(listener);
      Tokens.look(ClientLook.DEFAULT);
    }
  }
}
