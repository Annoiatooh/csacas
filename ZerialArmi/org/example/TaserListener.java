package org.example;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.Title.Times;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.Event.Result;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

final class TaserListener implements Listener {
   private static final String SMOKE_BLOCK_MESSAGE = "Non puoi sparare dentro un fumogeno";
   private static final int MAX_CHARGES = 4;
   private static final long SHOT_COOLDOWN_MILLIS = 500L;
   private static final long STUN_TICKS = 100L;
   private static final long STUN_MILLIS = 5000L;
   private static final double RANGE = (double)10.0F;
   private static final Set<UUID> STUNNED_PLAYERS = ConcurrentHashMap.newKeySet();
   private static final Map<UUID, Long> STUN_EXPIRES_AT = new ConcurrentHashMap();
   private final Plugin plugin;
   private final AdditionalItemFactory items;
   private final UtilityItemsListener utilityItems;
   private final SmanettaCommand smanettaCommand;
   private final NamespacedKey aimingKey;
   private final Map<UUID, Integer> aimingSlots = new ConcurrentHashMap();
   private final Map<UUID, Long> lastShotAt = new ConcurrentHashMap();
   private final Map<UUID, ActionBarNotice> actionBarNotices = new ConcurrentHashMap();

   TaserListener(Plugin plugin, AdditionalItemFactory items, UtilityItemsListener utilityItems, SmanettaCommand smanettaCommand) {
      this.plugin = plugin;
      this.items = items;
      this.utilityItems = utilityItems;
      this.smanettaCommand = smanettaCommand;
      this.aimingKey = new NamespacedKey(plugin, "mirino");
      Bukkit.getScheduler().runTaskTimer(plugin, this::updateActionBars, 0L, 1L);
   }

   static boolean isTasered(Player player) {
      Long expiresAt = (Long)STUN_EXPIRES_AT.get(player.getUniqueId());
      if (expiresAt == null) {
         return false;
      } else if (System.currentTimeMillis() >= expiresAt) {
         STUN_EXPIRES_AT.remove(player.getUniqueId(), expiresAt);
         STUNNED_PLAYERS.remove(player.getUniqueId());
         return false;
      } else {
         return STUNNED_PLAYERS.contains(player.getUniqueId());
      }
   }

   static boolean isStunned(Player player) {
      return isTasered(player);
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onSneak(PlayerToggleSneakEvent event) {
      Player player = event.getPlayer();
      if (event.isSneaking()) {
         this.startAim(player);
      } else {
         this.endAim(player);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = false
   )
   public void onInteract(PlayerInteractEvent event) {
      if (event.getHand() != EquipmentSlot.HAND) {
         if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK || event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            ItemStack offhand = event.getItem();
            if (this.items.isType(offhand, "taser") || this.isAimItem(offhand)) {
               event.setCancelled(true);
               event.setUseItemInHand(Result.DENY);
               event.setUseInteractedBlock(Result.DENY);
            }
         }

      } else {
         Player player = event.getPlayer();
         if (!isTasered(player) && !UtilityItemsListener.isRestrained(player)) {
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
               ItemStack held = player.getInventory().getItemInMainHand();
               if (this.items.isType(held, "taser")) {
                  event.setCancelled(true);
                  event.setUseItemInHand(Result.DENY);
                  event.setUseInteractedBlock(Result.DENY);
                  this.reloadOne(player, held);
               }
            }

         } else {
            if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK || event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
               event.setCancelled(true);
            }

         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onTaserShoot(EntityShootBowEvent event) {
      if (this.items.isType(event.getBow(), "taser") || this.isAimItem(event.getBow())) {
         event.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onSwing(PlayerAnimationEvent event) {
      Player player = event.getPlayer();
      UUID playerId = player.getUniqueId();
      if (!isTasered(player) && !UtilityItemsListener.isRestrained(player) && this.aimingSlots.containsKey(playerId) && this.isAimItem(player.getInventory().getItemInMainHand()) && this.items.isType(player.getInventory().getItemInOffHand(), "taser")) {
         if (this.utilityItems.blocksShooting(player)) {
            this.showSmokeBlockedNotice(player);
            MainPm12Patch.cancelAutomaticFire(playerId);
         } else {
            long now = System.currentTimeMillis();
            if (now - (Long)this.lastShotAt.getOrDefault(playerId, 0L) >= 500L) {
               this.lastShotAt.put(playerId, now);
               this.smanettaCommand.markOfficerAction(player);
               this.fire(player);
            }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onHotbarChange(PlayerItemHeldEvent event) {
      Integer aimingSlot = (Integer)this.aimingSlots.remove(event.getPlayer().getUniqueId());
      if (aimingSlot != null) {
         PlayerInventory inventory = event.getPlayer().getInventory();
         ItemStack taser = inventory.getItemInOffHand();
         if (this.items.isType(taser, "taser")) {
            inventory.setItem(aimingSlot, this.removeAimProjectile(taser));
            inventory.setItemInOffHand(new ItemStack(Material.AIR));
         }

         event.getPlayer().removePotionEffect(PotionEffectType.SLOWNESS);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onSwap(PlayerSwapHandItemsEvent event) {
      if (this.aimingSlots.containsKey(event.getPlayer().getUniqueId()) || this.items.isType(event.getMainHandItem(), "taser") || this.items.isType(event.getOffHandItem(), "taser") || this.isAimItem(event.getMainHandItem())) {
         event.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onDrop(PlayerDropItemEvent event) {
      if (this.items.isType(event.getItemDrop().getItemStack(), "taser") || this.isAimItem(event.getItemDrop().getItemStack())) {
         event.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onDamage(EntityDamageByEntityEvent event) {
      Player attacker = this.attackerOf(event.getDamager());
      if (attacker != null && (isTasered(attacker) || UtilityItemsListener.isRestrained(attacker))) {
         event.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onDeath(PlayerDeathEvent event) {
      Player player = event.getEntity();
      UUID playerId = player.getUniqueId();
      event.getDrops().removeIf(this::isAimItem);
      this.endAim(player);
      STUNNED_PLAYERS.remove(playerId);
      STUN_EXPIRES_AT.remove(playerId);
      player.removePotionEffect(PotionEffectType.SLOWNESS);
      player.removePotionEffect(PotionEffectType.BLINDNESS);
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onQuit(PlayerQuitEvent event) {
      UUID playerId = event.getPlayer().getUniqueId();
      this.endAim(event.getPlayer());
      this.actionBarNotices.remove(playerId);
      STUNNED_PLAYERS.remove(playerId);
      STUN_EXPIRES_AT.remove(playerId);
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onJoin(PlayerJoinEvent event) {
      Player player = event.getPlayer();
      Bukkit.getScheduler().runTask(this.plugin, () -> {
         if (player.isOnline() && this.isAimItem(player.getInventory().getItemInMainHand()) && this.items.isType(player.getInventory().getItemInOffHand(), "taser")) {
            ItemStack taser = this.removeAimProjectile(player.getInventory().getItemInOffHand());
            player.getInventory().setItemInMainHand(taser);
            player.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
            player.removePotionEffect(PotionEffectType.SLOWNESS);
         }

      });
   }

   private void startAim(Player player) {
      UUID playerId = player.getUniqueId();
      PlayerInventory inventory = player.getInventory();
      ItemStack taser = inventory.getItemInMainHand();
      if (!isTasered(player) && !UtilityItemsListener.isRestrained(player) && this.items.isType(taser, "taser") && !this.aimingSlots.containsKey(playerId)) {
         ItemStack offHand = inventory.getItemInOffHand();
         if (!offHand.getType().isAir()) {
            int emptySlot = inventory.firstEmpty();
            if (emptySlot < 0) {
               return;
            }

            inventory.setItem(emptySlot, offHand);
         }

         int slot = inventory.getHeldItemSlot();
         this.aimingSlots.put(playerId, slot);
         inventory.setItemInOffHand(this.setAimProjectile(taser));
         inventory.setItem(slot, this.createAimItem());
      }
   }

   private void endAim(Player player) {
      UUID playerId = player.getUniqueId();
      Integer slot = (Integer)this.aimingSlots.remove(playerId);
      if (slot != null) {
         PlayerInventory inventory = player.getInventory();
         ItemStack taser = inventory.getItemInOffHand();
         if (this.items.isType(taser, "taser")) {
            inventory.setItem(slot, this.removeAimProjectile(taser));
            inventory.setItemInOffHand(new ItemStack(Material.AIR));
         } else if (this.isAimItem(inventory.getItem(slot))) {
            inventory.setItem(slot, new ItemStack(Material.AIR));
         }

         player.removePotionEffect(PotionEffectType.SLOWNESS);
      }
   }

   private void reloadOne(Player player, ItemStack taser) {
      int charges = this.items.charges(taser);
      if (charges < 4) {
         int dartSlot = this.findDart(player.getInventory());
         if (dartSlot < 0) {
            this.showActionBarNotice(player, "Nessun dardo");
         } else {
            ItemStack darts = player.getInventory().getItem(dartSlot);
            if (darts.getAmount() == 1) {
               player.getInventory().setItem(dartSlot, new ItemStack(Material.AIR));
            } else {
               darts.setAmount(darts.getAmount() - 1);
            }

            ItemStack reloaded = this.items.createTaser(charges + 1);
            if (this.aimingSlots.containsKey(player.getUniqueId())) {
               reloaded = this.setAimProjectile(reloaded);
               player.getInventory().setItemInOffHand(reloaded);
            } else {
               player.getInventory().setItemInMainHand(reloaded);
            }

            player.getWorld().playSound(player.getLocation(), "weapons.reloadmagin", SoundCategory.PLAYERS, 1.0F, 1.0F);
         }
      }
   }

   private int findDart(PlayerInventory inventory) {
      for(int slot = 0; slot < inventory.getStorageContents().length; ++slot) {
         if (this.items.isType(inventory.getItem(slot), "dardo_taser")) {
            return slot;
         }
      }

      return -1;
   }

   private void fire(Player player) {
      ItemStack taser = player.getInventory().getItemInOffHand();
      int charges = this.items.charges(taser);
      if (charges <= 0) {
         this.showActionBarNotice(player, "Pistola elettrica scarica");
         player.getWorld().playSound(player.getLocation(), "weapons.empty", SoundCategory.PLAYERS, 1.0F, 1.0F);
      } else {
         player.getInventory().setItemInOffHand(this.setAimProjectile(this.items.createTaser(charges - 1)));
         if (charges == 1) {
            this.showActionBarNotice(player, "Pistola elettrica scarica");
         }

         player.getWorld().playSound(player.getLocation(), "minecraft:weapons.taser", SoundCategory.PLAYERS, 1.0F, 1.0F);
         this.traceShot(player);
      }
   }

   private void traceShot(Player shooter) {
      Location eye = shooter.getEyeLocation();
      Vector direction = eye.getDirection().normalize();
      double distance = (double)10.0F;
      RayTraceResult blockHit = shooter.getWorld().rayTraceBlocks(eye, direction, (double)10.0F, FluidCollisionMode.NEVER);
      if (blockHit != null) {
         distance = eye.toVector().distance(blockHit.getHitPosition());
      }

      RayTraceResult entityHit = shooter.getWorld().rayTraceEntities(eye, direction, distance, 0.3, (entity) -> {
         boolean var10000;
         if (entity instanceof Player target) {
            if (target != shooter && target.getGameMode() != GameMode.SPECTATOR) {
               var10000 = true;
               return var10000;
            }
         }

         var10000 = false;
         return var10000;
      });
      if (entityHit != null) {
         Entity var9 = entityHit.getHitEntity();
         if (var9 instanceof Player) {
            Player target = (Player)var9;
            this.stun(target);
            distance = eye.toVector().distance(entityHit.getHitPosition());
         }
      }

      for(double step = 0.8; step < distance; step += 0.4) {
         Location particleLocation = eye.clone().add(direction.clone().multiply(step)).subtract((double)0.0F, 0.15, (double)0.0F);
         shooter.getWorld().spawnParticle(Particle.WHITE_SMOKE, particleLocation, 1, (double)0.0F, (double)0.0F, (double)0.0F, (double)0.0F);
      }

   }

   private void stun(Player target) {
      UUID playerId = target.getUniqueId();
      long expiresAt = System.currentTimeMillis() + 5000L;
      STUNNED_PLAYERS.add(playerId);
      STUN_EXPIRES_AT.put(playerId, expiresAt);
      MainPm12Patch.cancelAutomaticFire(playerId);
      target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 6, false, false, false));
      target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 100, 0, false, false, false));
      target.showTitle(Title.title(Component.text("⚡ ZzZzZ ⚡", NamedTextColor.YELLOW), Component.text("Hai ricevuto una scossa elettrica!", NamedTextColor.WHITE), Times.times(Duration.ZERO, Duration.ofSeconds(5L), Duration.ofMillis(300L))));
      Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
         if (target.isOnline() && STUN_EXPIRES_AT.remove(playerId, expiresAt)) {
            STUNNED_PLAYERS.remove(playerId);
         }
      }, 100L);
   }

   private void updateActionBars() {
      long now = System.currentTimeMillis();
      this.lastShotAt.entrySet().removeIf((entry) -> now - (Long)entry.getValue() >= 500L);

      for(Player player : Bukkit.getOnlinePlayers()) {
         ItemStack held = player.getInventory().getItemInMainHand();
         if (this.isAimItem(held)) {
            held = player.getInventory().getItemInOffHand();
         }

         if (this.items.isType(held, "taser")) {
            ActionBarNotice notice = (ActionBarNotice)this.actionBarNotices.get(player.getUniqueId());
            if (notice != null && notice.expiresAt() > System.currentTimeMillis()) {
               Component actionBar = "Non puoi sparare dentro un fumogeno".equals(notice.message()) ? AtlantisActionBar.notice(notice.message(), NamedTextColor.RED) : AtlantisActionBar.taserNotice(notice.message(), NamedTextColor.RED);
               player.sendActionBar(actionBar);
            } else if (notice != null) {
               this.actionBarNotices.remove(player.getUniqueId(), notice);
               player.sendActionBar(AtlantisActionBar.taser(this.items.charges(held), 4));
            } else {
               player.sendActionBar(AtlantisActionBar.taser(this.items.charges(held), 4));
            }
         }
      }

   }

   private void showActionBarNotice(Player player, String message) {
      this.actionBarNotices.put(player.getUniqueId(), new ActionBarNotice(message, System.currentTimeMillis() + 1000L));
   }

   private void showSmokeBlockedNotice(Player player) {
      this.showActionBarNotice(player, "Non puoi sparare dentro un fumogeno");
   }

   private ItemStack createAimItem() {
      ItemStack item = new ItemStack(Material.CROSSBOW);
      ItemMeta meta = item.getItemMeta();
      meta.displayName(Component.text("Mirino", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
      meta.setCustomModelData(100);
      meta.getPersistentDataContainer().set(this.aimingKey, PersistentDataType.INTEGER, 1);
      this.items.tagType(meta, "mirino");
      item.setItemMeta(meta);
      return item;
   }

   private boolean isAimItem(ItemStack item) {
      return item != null && item.getType() == Material.CROSSBOW && item.hasItemMeta() && ((Integer)item.getItemMeta().getPersistentDataContainer().getOrDefault(this.aimingKey, PersistentDataType.INTEGER, 0) == 1 || this.items.isType(item, "mirino"));
   }

   private ItemStack setAimProjectile(ItemStack taser) {
      ItemMeta itemMeta = taser.getItemMeta();
      if (itemMeta instanceof CrossbowMeta crossbowMeta) {
         if (!crossbowMeta.hasChargedProjectiles()) {
            crossbowMeta.addChargedProjectile(new ItemStack(Material.ARROW));
            taser.setItemMeta(crossbowMeta);
         }
      }

      return taser;
   }

   private ItemStack removeAimProjectile(ItemStack taser) {
      ItemMeta itemMeta = taser.getItemMeta();
      if (itemMeta instanceof CrossbowMeta crossbowMeta) {
         if (crossbowMeta.hasChargedProjectiles()) {
            crossbowMeta.setChargedProjectiles(List.of());
            taser.setItemMeta(crossbowMeta);
         }
      }

      return taser;
   }

   private Player attackerOf(Entity damager) {
      if (damager instanceof Player player) {
         return player;
      } else {
         if (damager instanceof Projectile projectile) {
            ProjectileSource var4 = projectile.getShooter();
            if (var4 instanceof Player player) {
               return player;
            }
         }

         return null;
      }
   }

   private static record ActionBarNotice(String message, long expiresAt) {
   }
}
