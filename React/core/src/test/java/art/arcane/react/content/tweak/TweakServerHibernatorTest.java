package art.arcane.react.content.tweak;

import art.arcane.react.platform.ReactPlatform;
import art.arcane.react.platform.ReactPlatforms;
import art.arcane.react.platform.WorldHost;
import art.arcane.react.util.common.scheduling.J;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

class TweakServerHibernatorTest {
  private final ReactPlatform platform = Mockito.mock(ReactPlatform.class);
  private final WorldHost worlds = Mockito.mock(WorldHost.class);
  private final List<String> commands = new ArrayList<>();
  private final AtomicInteger players = new AtomicInteger();
  private final List<Runnable> scheduled = new ArrayList<>();
  private MockedStatic<J> scheduling;

  @BeforeEach
  void setUp() {
    scheduling = Mockito.mockStatic(J.class);
    scheduling.when(() -> J.sr(Mockito.any(Runnable.class), Mockito.eq(1))).thenAnswer(invocation -> {
      scheduled.add(invocation.getArgument(0));
      return 7;
    });
    Mockito.when(platform.worldHost()).thenReturn(Optional.of(worlds));
    Mockito.when(platform.minecraftVersion()).thenReturn("26.3");
    Mockito.when(worlds.onlinePlayerCount()).thenAnswer(invocation -> players.get());
    Mockito.when(platform.dispatchConsoleCommand(Mockito.anyString())).thenAnswer(invocation -> commands.add(invocation.getArgument(0)));
    ReactPlatforms.unbind();
    ReactPlatforms.bind(platform);
  }

  @AfterEach
  void tearDown() {
    ReactPlatforms.unbind();
    scheduling.close();
  }

  @Test
  void emptyServerSlowsTheTickClockAndNeverBlocksTheServerThread() throws Exception {
    TweakServerHibernator tweak = enabled(1.0);
    tweak.onActivate();
    Runnable tick = scheduled.get(0);

    long start = System.nanoTime();
    for (int i = 0; i < 200; i++) {
      tick.run();
    }
    long elapsedMillis = (System.nanoTime() - start) / 1_000_000L;

    Assertions.assertTrue(elapsedMillis < 1000, "200 hibernating ticks took " + elapsedMillis + " ms on the server thread");
    Assertions.assertEquals(List.of("save-all", "tick rate 1.00"), commands);
  }

  @Test
  void aJoiningPlayerRestoresTheNormalTickRateOnce() throws Exception {
    TweakServerHibernator tweak = enabled(0.5);
    tweak.onActivate();
    Runnable tick = scheduled.get(0);
    tick.run();
    players.set(1);
    tick.run();
    tick.run();

    Assertions.assertEquals(List.of("save-all", "tick rate 2.00", "tick rate 20.00"), commands);
  }

  @Test
  void deactivatingWhileHibernatingWakesTheServer() throws Exception {
    TweakServerHibernator tweak = enabled(1.0);
    tweak.onActivate();
    scheduled.get(0).run();
    tweak.onDeactivate();

    Assertions.assertEquals("tick rate 20.00", commands.get(commands.size() - 1));
    scheduling.verify(() -> J.csr(7));
  }

  @Test
  void serversWithoutTheTickCommandNeverHibernate() throws Exception {
    Mockito.when(platform.minecraftVersion()).thenReturn("1.20.1");
    enabled(1.0).onActivate();

    Assertions.assertTrue(scheduled.isEmpty());
    Assertions.assertTrue(commands.isEmpty());
  }

  @Test
  void tickRateStaysWithinWhatTheServerAccepts() {
    Assertions.assertEquals(1f, TweakServerHibernator.hibernationTickRate(30.0));
    Assertions.assertEquals(4f, TweakServerHibernator.hibernationTickRate(0.25));
    Assertions.assertEquals(20f, TweakServerHibernator.hibernationTickRate(0.001));
    Assertions.assertEquals(20f, TweakServerHibernator.hibernationTickRate(0));
  }

  @Test
  void tickCommandVersionsAreRecognised() {
    Assertions.assertFalse(TweakServerHibernator.hasTickRateCommand("1.20.1"));
    Assertions.assertFalse(TweakServerHibernator.hasTickRateCommand("1.20.2"));
    Assertions.assertTrue(TweakServerHibernator.hasTickRateCommand("1.20.4"));
    Assertions.assertTrue(TweakServerHibernator.hasTickRateCommand("1.21.1"));
    Assertions.assertTrue(TweakServerHibernator.hasTickRateCommand("26.1.2"));
    Assertions.assertTrue(TweakServerHibernator.hasTickRateCommand("1.21.4-R0.1-SNAPSHOT"));
    Assertions.assertFalse(TweakServerHibernator.hasTickRateCommand(null));
  }

  private TweakServerHibernator enabled(double secondsPerTick) throws Exception {
    TweakServerHibernator tweak = new TweakServerHibernator();
    set(tweak, "imACloudServerEnableMe", true);
    set(tweak, "secondsPerTick", secondsPerTick);
    return tweak;
  }

  private static void set(Object target, String name, Object value) throws Exception {
    Field field = TweakServerHibernator.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}
