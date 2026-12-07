package org.example;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.Player;
import org.bukkit.event.Event.Result;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

final class BreachingToolsListener implements Listener {
   private static final long BREACH_DURATION_MILLIS = 6000L;
   private static final long RECLOSE_DELAY_TICKS = 6000L;
   private final Plugin plugin;
   private final AdditionalItemFactory items;
   private final Map<UUID, BreachSession> activeSessions = new HashMap<>();
   private final Map<Location, BukkitTask> pendingRecloseTasks = new HashMap<>();

   BreachingToolsListener(Plugin plugin, AdditionalItemFactory items) {
      this.plugin = plugin;
      this.items = items;
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onFireAxeStartDig(BlockDamageEvent event) {
      Player player = event.getPlayer();
      if (this.items.isType(event.getItemInHand(), "ascia_vdf")) {
         Block target = this.normalizeBlock(event.getBlock());
         if (this.isWoodenBreachable(target)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 60, 1, false, false, false));
         }
      }
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onFireAxeAbortDig(BlockDamageAbortEvent event) {
      if (this.items.isType(event.getPlayer().getInventory().getItemInMainHand(), "ascia_vdf")) {
         event.getPlayer().removePotionEffect(PotionEffectType.MINING_FATIGUE);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onFireAxeBreak(BlockBreakEvent event) {
      Player player = event.getPlayer();
      if (this.items.isType(player.getInventory().getItemInMainHand(), "ascia_vdf")) {
         Block target = this.normalizeBlock(event.getBlock());
         if (this.isWoodenBreachable(target)) {
            event.setCancelled(true);
            player.removePotionEffect(PotionEffectType.MINING_FATIGUE);
            String kind = this.classifyTarget(target);
            this.sendAction(player, this.completedMessage(kind));
            target.getWorld().playSound(target.getLocation(), Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, SoundCategory.BLOCKS, 1.0F, 1.0F);
            this.openAndScheduleClose(target);
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRightClickBreach(PlayerInteractEvent event) {
      if (event.getHand() == EquipmentSlot.HAND && event.getAction() == Action.RIGHT_CLICK_BLOCK) {
         Block clicked = event.getClickedBlock();
         if (clicked != null) {
            Player player = event.getPlayer();
            ItemStack item = event.getItem();
            boolean isCrowbar = this.items.isType(item, "piede_porco");
            boolean isRam = this.items.isType(item, "ariete");
            if (isCrowbar || isRam) {
               event.setCancelled(true);
               event.setUseItemInHand(Result.DENY);
               event.setUseInteractedBlock(Result.DENY);
               Block target = this.normalizeBlock(clicked);
               boolean validTarget = isCrowbar ? this.isCrowbarTarget(target) : this.isRamTarget(target);
               if (validTarget && !this.isAlreadyOpen(target)) {
                  BreachSession existing = this.activeSessions.get(player.getUniqueId());
                  if (existing == null || !existing.blockLocation.equals(target.getLocation())) {
                     this.cancelSession(player.getUniqueId());
                     String kind = this.classifyTarget(target);
                     this.sendAction(player, this.startingMessage(kind));
                     target.getWorld().playSound(target.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, SoundCategory.BLOCKS, 1.0F, 0.8F);
                     long startedAt = System.currentTimeMillis();
                     BukkitTask task = (new BukkitRunnable() {
                        public void run() {
                           if (!player.isOnline()) {
                              BreachingToolsListener.this.cancelSession(player.getUniqueId());
                           } else {
                              ItemStack held = player.getInventory().getItemInMainHand();
                              boolean stillHolding = isCrowbar ? BreachingToolsListener.this.items.isType(held, "piede_porco") : BreachingToolsListener.this.items.isType(held, "ariete");
                              if (stillHolding && player.getWorld().equals(target.getWorld()) && !(player.getLocation().distanceSquared(target.getLocation().add(0.5D, 0.5D, 0.5D)) > 20.25D)) {
                                 long elapsed = System.currentTimeMillis() - startedAt;
                                 double progress = Math.min(1.0D, (double)elapsed / 6000.0D);
                                 player.sendActionBar(AtlantisActionBar.progressBar(progress));
                                 if (elapsed >= 6000L) {
                                    BreachingToolsListener.this.activeSessions.remove(player.getUniqueId());
                                    this.cancel();
                                    BreachingToolsListener.this.sendAction(player, BreachingToolsListener.this.completedMessage(kind));
                                    target.getWorld().playSound(target.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, SoundCategory.BLOCKS, 1.0F, 0.9F);
                                    BreachingToolsListener.this.openAndScheduleClose(target);
                                 }
                              } else {
                                 BreachingToolsListener.this.cancelSession(player.getUniqueId());
                              }
                           }
                        }
                     }).runTaskTimer(this.plugin, 0L, 1L);
                     this.activeSessions.put(player.getUniqueId(), new BreachSession(target.getLocation(), task));
                  }
               }
            }
         }
      }
   }

   @EventHandler
   public void onItemSwitch(PlayerItemHeldEvent event) {
      this.cancelSession(event.getPlayer().getUniqueId());
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      this.cancelSession(event.getPlayer().getUniqueId());
   }

   private void cancelSession(UUID playerId) {
      BreachSession session = this.activeSessions.remove(playerId);
      if (session != null) {
         session.task.cancel();
      }
   }

   private void openAndScheduleClose(Block block) {
      Location loc = block.getLocation();
      BukkitTask oldTask = this.pendingRecloseTasks.remove(loc);
      if (oldTask != null) {
         oldTask.cancel();
      }

      BlockData data = block.getBlockData();
      if (data instanceof Openable openable) {
         openable.setOpen(true);
         block.setBlockData(openable, true);
         BukkitTask closeTask = Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
            this.pendingRecloseTasks.remove(loc);
            Block current = loc.getBlock();
            if (current.getBlockData() instanceof Openable currentOpenable && currentOpenable.isOpen()) {
               currentOpenable.setOpen(false);
               current.setBlockData(currentOpenable, true);
               current.getWorld().playSound(loc, Sound.BLOCK_WOODEN_DOOR_CLOSE, SoundCategory.BLOCKS, 0.8F, 1.0F);
            }
         }, 6000L);
         this.pendingRecloseTasks.put(loc, closeTask);
      } else if (block.getType() == Material.IRON_BARS) {
         BlockData savedData = block.getBlockData().clone();
         block.setType(Material.AIR, true);
         BukkitTask restoreTask = Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
            this.pendingRecloseTasks.remove(loc);
            Block current = loc.getBlock();
            if (current.getType().isAir()) {
               current.setBlockData(savedData, true);
               current.getWorld().playSound(loc, Sound.BLOCK_IRON_DOOR_CLOSE, SoundCategory.BLOCKS, 0.8F, 1.0F);
            }
         }, 6000L);
         this.pendingRecloseTasks.put(loc, restoreTask);
      }
   }

   private boolean isAlreadyOpen(Block block) {
      return block.getBlockData() instanceof Openable openable && openable.isOpen();
   }

   private Block normalizeBlock(Block block) {
      if (block.getBlockData() instanceof Door door && door.getHalf() == Bisected.Half.TOP) {
         Block below = block.getRelative(BlockFace.DOWN);
         if (below.getBlockData() instanceof Door) {
            return below;
         }
      }
      return block;
   }

   private boolean isWoodenBreachable(Block block) {
      Material type = block.getType();
      return Tag.WOODEN_DOORS.isTagged(type) || Tag.WOODEN_TRAPDOORS.isTagged(type) || Tag.FENCE_GATES.isTagged(type);
   }

   private boolean isCrowbarTarget(Block block) {
      Material type = block.getType();
      return type == Material.IRON_DOOR || type == Material.IRON_BARS;
   }

   private boolean isRamTarget(Block block) {
      Material type = block.getType();
      if (type == Material.IRON_BARS) {
         return false;
      } else {
         return Tag.DOORS.isTagged(type) || Tag.TRAPDOORS.isTagged(type) || Tag.FENCE_GATES.isTagged(type);
      }
   }

   private String classifyTarget(Block block) {
      Material type = block.getType();
      if (Tag.FENCE_GATES.isTagged(type)) {
         return "CANCELLETTO";
      } else {
         return Tag.TRAPDOORS.isTagged(type) ? "BOTOLA" : "PORTA";
      }
   }

   private String startingMessage(String kind) {
      return switch (kind) {
         case "CANCELLETTO" -> "Un cancelletto sta venendo sfondato";
         case "BOTOLA" -> "Una botola sta venendo sfondata";
         default -> "Una porta sta venendo sfondata";
      };
   }

   private String completedMessage(String kind) {
      return switch (kind) {
         case "CANCELLETTO" -> "Un cancelletto e stato sfondato";
         case "BOTOLA" -> "Una botola e stata sfondata";
         default -> "Una porta e stata sfondata";
      };
   }

   private void sendAction(Player player, String text) {
      player.performCommand("azione " + text);
   }

   private static record BreachSession(Location blockLocation, BukkitTask task) {
   }
}
