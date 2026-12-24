package art.arcane.react.content.tweak;

import art.arcane.react.platform.ReactPlatforms;
import art.arcane.react.platform.bukkit.BukkitDropHost;

import art.arcane.react.util.common.scheduling.J;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class TweakFastDropsTest {
  @Test
  public void blockDropsIgnoreAlreadyClaimedEvents() throws Exception {
    Method handler = BukkitDropHost.class.getDeclaredMethod("on", BlockDropItemEvent.class);
    EventHandler annotation = handler.getAnnotation(EventHandler.class);

    Assertions.assertNotNull(annotation);
    Assertions.assertTrue(annotation.ignoreCancelled());
  }

  @Test
  public void blockExperienceIgnoresCancelledBreaks() throws Exception {
    Method handler = BukkitDropHost.class.getDeclaredMethod("on", BlockBreakEvent.class);
    EventHandler annotation = handler.getAnnotation(EventHandler.class);

    Assertions.assertNotNull(annotation);
    Assertions.assertTrue(annotation.ignoreCancelled());
  }

  @Test
  public void containerDropsAreDetectedFromTheBrokenBlockState() {
    TweakFastDrops tweak = new TweakFastDrops();
    BlockDropItemEvent event = Mockito.mock(BlockDropItemEvent.class);
    Block block = Mockito.mock(Block.class);
    BlockState airState = Mockito.mock(BlockState.class);
    Chest brokenChest = Mockito.mock(Chest.class);
    Player player = Mockito.mock(Player.class);
    PlayerInventory inventory = Mockito.mock(PlayerInventory.class);
    Item entity = Mockito.mock(Item.class);
    ItemStack contents = Mockito.mock(ItemStack.class);
    List<Item> drops = new ArrayList<>(List.of(entity));

    Mockito.when(entity.getItemStack()).thenReturn(contents);
    Mockito.when(contents.clone()).thenReturn(contents);
    Mockito.when(inventory.addItem(contents)).thenReturn(new HashMap<>());
    Mockito.when(event.getBlock()).thenReturn(block);
    Mockito.when(block.getState()).thenReturn(airState);
    Mockito.when(event.getBlockState()).thenReturn(brokenChest);
    Mockito.when(event.getPlayer()).thenReturn(player);
    Mockito.when(event.getItems()).thenReturn(drops);
    Mockito.when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
    Mockito.when(player.getInventory()).thenReturn(inventory);

    fire(tweak, event);

    Assertions.assertEquals(List.of(entity), drops);
    Mockito.verify(inventory, Mockito.never()).addItem(Mockito.any(ItemStack[].class));
  }

  @Test
  public void blockDropsClaimOnlyItemsTransferredByFastDrops() {
    TweakFastDrops tweak = new TweakFastDrops();
    BlockDropItemEvent event = Mockito.mock(BlockDropItemEvent.class);
    Block block = Mockito.mock(Block.class);
    BlockState blockState = Mockito.mock(BlockState.class);
    Player player = Mockito.mock(Player.class);
    PlayerInventory inventory = Mockito.mock(PlayerInventory.class);
    World world = Mockito.mock(World.class);
    Item entity = Mockito.mock(Item.class);
    Location location = Mockito.mock(Location.class);
    ItemStack original = Mockito.mock(ItemStack.class);
    ItemStack transfer = Mockito.mock(ItemStack.class);
    ItemStack overflow = Mockito.mock(ItemStack.class);
    List<Item> drops = new ArrayList<>(List.of(entity));
    HashMap<Integer, ItemStack> leftovers = new HashMap<>();
    leftovers.put(0, overflow);

    Mockito.when(event.getBlock()).thenReturn(block);
    Mockito.when(block.getState()).thenReturn(blockState);
    Mockito.when(event.getBlockState()).thenReturn(blockState);
    Mockito.when(event.getPlayer()).thenReturn(player);
    Mockito.when(event.getItems()).thenReturn(drops);
    Mockito.when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
    Mockito.when(player.getInventory()).thenReturn(inventory);
    Mockito.when(player.getWorld()).thenReturn(world);
    Mockito.when(entity.getItemStack()).thenReturn(original);
    Mockito.when(entity.getLocation()).thenReturn(location);
    Mockito.when(original.clone()).thenReturn(transfer);
    Mockito.when(inventory.addItem(transfer)).thenAnswer(invocation -> {
      Assertions.assertTrue(drops.isEmpty());
      return leftovers;
    });

    fire(tweak, event);

    Assertions.assertTrue(drops.isEmpty());
    Mockito.verify(inventory).addItem(transfer);
    Mockito.verify(inventory, Mockito.never()).addItem(original);
    Mockito.verify(world).dropItemNaturally(location, overflow);
    Mockito.verify(event, Mockito.never()).setCancelled(true);
  }

  @Test
  public void entityDropAndExperienceTogglesAreIndependent() throws Exception {
    TweakFastDrops tweak = new TweakFastDrops();
    setBoolean(tweak, "teleportBlockDrops", false);
    setBoolean(tweak, "teleportEntityDrops", true);
    setBoolean(tweak, "teleportEntityXP", false);

    EntityDeathEvent event = Mockito.mock(EntityDeathEvent.class);
    LivingEntity victim = Mockito.mock(LivingEntity.class);
    Player killer = Mockito.mock(Player.class);
    PlayerInventory inventory = Mockito.mock(PlayerInventory.class);
    World world = Mockito.mock(World.class);
    Location location = Mockito.mock(Location.class);
    ItemStack original = Mockito.mock(ItemStack.class);
    ItemStack transfer = Mockito.mock(ItemStack.class);
    ItemStack overflow = Mockito.mock(ItemStack.class);
    List<ItemStack> drops = new ArrayList<>(List.of(original));
    HashMap<Integer, ItemStack> leftovers = new HashMap<>();
    leftovers.put(0, overflow);

    Mockito.when(event.getEntity()).thenReturn(victim);
    Mockito.when(event.getDrops()).thenReturn(drops);
    Mockito.when(event.getDroppedExp()).thenReturn(7);
    Mockito.when(victim.getKiller()).thenReturn(killer);
    Mockito.when(victim.getLocation()).thenReturn(location);
    Mockito.when(killer.getLocation()).thenReturn(location);
    Mockito.when(killer.getGameMode()).thenReturn(GameMode.SURVIVAL);
    Mockito.when(killer.getInventory()).thenReturn(inventory);
    Mockito.when(killer.getWorld()).thenReturn(world);
    Mockito.when(original.clone()).thenReturn(transfer);
    Mockito.when(inventory.addItem(transfer)).thenReturn(leftovers);

    fire(tweak, event);

    Assertions.assertTrue(drops.isEmpty());
    Mockito.verify(inventory).addItem(transfer);
    Mockito.verify(world).dropItemNaturally(location, overflow);
    Mockito.verify(event, Mockito.never()).setDroppedExp(Mockito.anyInt());
    Mockito.verify(killer, Mockito.never()).giveExp(Mockito.anyInt());
  }

  @Test
  public void blockExperienceDoesNotDependOnEntityExperienceToggle() throws Exception {
    TweakFastDrops tweak = new TweakFastDrops();
    setBoolean(tweak, "teleportBlockXP", true);
    setBoolean(tweak, "teleportEntityXP", false);

    BlockBreakEvent event = Mockito.mock(BlockBreakEvent.class);
    Player player = Mockito.mock(Player.class);
    Mockito.when(event.getPlayer()).thenReturn(player);
    Mockito.when(event.getExpToDrop()).thenReturn(7);
    Mockito.when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);

    PluginManager events = experienceEvents(player);
    fire(tweak, event);

    Mockito.verify(event).setExpToDrop(0);
    Mockito.verify(events).callEvent(Mockito.any(PlayerExpChangeEvent.class));
    Mockito.verify(player).giveExp(7);
  }

  @Test
  public void blockExperienceHonorsListenerChangesWithoutRestoringOrbs() {
    TweakFastDrops tweak = new TweakFastDrops();
    BlockBreakEvent event = Mockito.mock(BlockBreakEvent.class);
    Player player = Mockito.mock(Player.class);
    Mockito.when(event.getPlayer()).thenReturn(player);
    Mockito.when(event.getExpToDrop()).thenReturn(7);
    Mockito.when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
    PluginManager events = experienceEvents(player);
    Mockito.doAnswer(invocation -> {
      PlayerExpChangeEvent experience = invocation.getArgument(0);
      Assertions.assertEquals(7, experience.getAmount());
      experience.setAmount(3);
      return null;
    }).when(events).callEvent(Mockito.any(PlayerExpChangeEvent.class));

    fire(tweak, event);

    Mockito.verify(events).callEvent(Mockito.any(PlayerExpChangeEvent.class));
    Mockito.verify(player).giveExp(3);
    Mockito.verify(event).setExpToDrop(0);
    Mockito.verify(event, Mockito.never()).setExpToDrop(7);
  }

  @Test
  public void entityExperienceHonorsZeroedRewards() throws Exception {
    TweakFastDrops tweak = new TweakFastDrops();
    setBoolean(tweak, "teleportEntityDrops", false);
    EntityDeathEvent event = Mockito.mock(EntityDeathEvent.class);
    LivingEntity victim = Mockito.mock(LivingEntity.class);
    Player player = Mockito.mock(Player.class);
    Location at = Mockito.mock(Location.class);
    Mockito.when(event.getEntity()).thenReturn(victim);
    Mockito.when(event.getDroppedExp()).thenReturn(7);
    Mockito.when(victim.getKiller()).thenReturn(player);
    Mockito.when(victim.getLocation()).thenReturn(at);
    Mockito.when(player.getLocation()).thenReturn(at);
    Mockito.when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
    PluginManager events = experienceEvents(player);
    Mockito.doAnswer(invocation -> {
      invocation.<PlayerExpChangeEvent>getArgument(0).setAmount(0);
      return null;
    }).when(events).callEvent(Mockito.any(PlayerExpChangeEvent.class));

    fire(tweak, event);

    Mockito.verify(events).callEvent(Mockito.any(PlayerExpChangeEvent.class));
    Mockito.verify(player, Mockito.never()).giveExp(Mockito.anyInt());
    Mockito.verify(event).setDroppedExp(0);
  }

  @Test
  public void selfInflictedDeathKeepsNaturalDropsAndExperience() {
    TweakFastDrops tweak = new TweakFastDrops();
    EntityDeathEvent event = Mockito.mock(EntityDeathEvent.class);
    Player player = Mockito.mock(Player.class);
    PlayerInventory inventory = Mockito.mock(PlayerInventory.class);
    Location at = Mockito.mock(Location.class);
    ItemStack stack = Mockito.mock(ItemStack.class);
    List<ItemStack> drops = new ArrayList<>(List.of(stack));
    Mockito.when(event.getEntity()).thenReturn(player);
    Mockito.when(event.getDrops()).thenReturn(drops);
    Mockito.when(event.getDroppedExp()).thenReturn(7);
    Mockito.when(player.getKiller()).thenReturn(player);
    Mockito.when(player.getLocation()).thenReturn(at);
    Mockito.when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
    Mockito.when(player.getInventory()).thenReturn(inventory);
    Mockito.when(stack.clone()).thenReturn(stack);
    Mockito.when(inventory.addItem(stack)).thenReturn(new HashMap<>());
    experienceEvents(player);

    fire(tweak, event);

    Assertions.assertEquals(List.of(stack), drops);
    Mockito.verify(inventory, Mockito.never()).addItem(Mockito.any(ItemStack[].class));
    Mockito.verify(event, Mockito.never()).setDroppedExp(Mockito.anyInt());
    Mockito.verify(player, Mockito.never()).giveExp(Mockito.anyInt());
  }

  @Test
  public void foreignRegionKillerKeepsNaturalDropsAndExperience() {
    TweakFastDrops tweak = new TweakFastDrops();
    EntityDeathEvent event = Mockito.mock(EntityDeathEvent.class);
    LivingEntity victim = Mockito.mock(LivingEntity.class);
    Player player = Mockito.mock(Player.class);
    Mockito.when(event.getEntity()).thenReturn(victim);
    Mockito.when(victim.getKiller()).thenReturn(player);

    try (MockedStatic<J> scheduling = Mockito.mockStatic(J.class)) {
      scheduling.when(J::isFoliaThreading).thenReturn(true);
      scheduling.when(() -> J.isOwnedByCurrentRegion(player)).thenReturn(false);

      fire(tweak, event);

      Mockito.verify(player, Mockito.never()).getLocation();
      Mockito.verify(player, Mockito.never()).getInventory();
      Mockito.verify(player, Mockito.never()).giveExp(Mockito.anyInt());
      Mockito.verify(event, Mockito.never()).getDrops();
      Mockito.verify(event, Mockito.never()).setDroppedExp(Mockito.anyInt());
    }
  }

  private static void fire(TweakFastDrops tweak, Object event) {
    BukkitDropHost host = (BukkitDropHost) ReactPlatforms.get().dropHost().orElseThrow();
    tweak.onActivate();
    try {
      if (event instanceof EntityDeathEvent death) {
        host.on(death);
      } else if (event instanceof BlockDropItemEvent drops) {
        host.on(drops);
      } else if (event instanceof BlockBreakEvent broken) {
        host.on(broken);
      }
    } finally {
      tweak.onDeactivate();
    }
  }

  private static PluginManager experienceEvents(Player player) {
    Server server = Mockito.mock(Server.class);
    PluginManager events = Mockito.mock(PluginManager.class);
    Mockito.when(player.getServer()).thenReturn(server);
    Mockito.when(server.getPluginManager()).thenReturn(events);
    return events;
  }

  private static void setBoolean(TweakFastDrops tweak, String name, boolean value) throws Exception {
    Field field = TweakFastDrops.class.getDeclaredField(name);
    field.setAccessible(true);
    field.setBoolean(tweak, value);
  }
}
