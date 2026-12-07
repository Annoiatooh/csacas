package org.example;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

final class AimVisualListener implements Listener {
   private static final Set<Integer> GUN_TYPES = Set.of(2, 5, 6, 8, 9, 17, 18, 24, 25);
   private final Plugin plugin;
   private final NamespacedKey gunTypeKey;
   private final NamespacedKey aimingKey;
   private final Set<UUID> aimingPlayers = ConcurrentHashMap.newKeySet();

   AimVisualListener(Plugin plugin) {
      this.plugin = plugin;
      this.gunTypeKey = new NamespacedKey(plugin, "tipo_arma");
      this.aimingKey = new NamespacedKey(plugin, "mirino");
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onSneak(PlayerToggleSneakEvent event) {
      Player player = event.getPlayer();
      if (event.isSneaking()) {
         ItemStack mainHand = player.getInventory().getItemInMainHand();
         ItemStack gun = this.isAimItem(mainHand) ? player.getInventory().getItemInOffHand() : mainHand;
         if (this.isBarrett(gun)) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 999999, 3, false, false, false));
         } else {
            player.removePotionEffect(PotionEffectType.SLOWNESS);
         }
      } else {
         player.removePotionEffect(PotionEffectType.SLOWNESS);
      }

      this.scheduleAimSync(event.getPlayer());
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onHotbarChange(PlayerItemHeldEvent event) {
      this.scheduleAimSync(event.getPlayer());
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onJoin(PlayerJoinEvent event) {
      Player player = event.getPlayer();
      Bukkit.getScheduler().runTask(this.plugin, () -> {
         if (this.isAimItem(player.getInventory().getItemInMainHand()) && this.isArmiAtlGun(player.getInventory().getItemInOffHand())) {
            this.clearAimVisual(player);
            player.getInventory().setItemInMainHand(player.getInventory().getItemInOffHand());
            player.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
            player.removePotionEffect(PotionEffectType.SLOWNESS);
         }

      });
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onQuit(PlayerQuitEvent event) {
      this.aimingPlayers.remove(event.getPlayer().getUniqueId());
      this.clearAimVisual(event.getPlayer());
   }

   private void scheduleAimSync(Player player) {
      Bukkit.getScheduler().runTask(this.plugin, () -> this.syncAimVisual(player));
   }

   private void syncAimVisual(Player player) {
      if (player.isOnline()) {
         ItemStack mainHand = player.getInventory().getItemInMainHand();
         ItemStack offHand = player.getInventory().getItemInOffHand();
         UUID playerId = player.getUniqueId();
         if (player.isSneaking() && this.isAimItem(mainHand) && this.isArmiAtlGun(offHand)) {
            this.setAimedVisual(offHand);
            this.aimingPlayers.add(playerId);
         } else if (this.aimingPlayers.remove(playerId)) {
            this.clearAimVisual(player);
         }

      }
   }

   private boolean isAimItem(ItemStack item) {
      if (item != null && item.getType() == Material.CROSSBOW && item.hasItemMeta()) {
         ItemMeta meta = item.getItemMeta();
         return (Integer)meta.getPersistentDataContainer().getOrDefault(this.aimingKey, PersistentDataType.INTEGER, 0) == 1;
      } else {
         return false;
      }
   }

   private boolean isArmiAtlGun(ItemStack item) {
      if (item != null && item.getType() == Material.CROSSBOW && item.hasItemMeta()) {
         ItemMeta meta = item.getItemMeta();
         Integer gunType = (Integer)meta.getPersistentDataContainer().get(this.gunTypeKey, PersistentDataType.INTEGER);
         if (gunType != null && GUN_TYPES.contains(gunType)) {
            return true;
         } else {
            return meta.hasCustomModelData() && GUN_TYPES.contains(meta.getCustomModelData());
         }
      } else {
         return false;
      }
   }

   private boolean isBarrett(ItemStack item) {
      if (item != null && item.getType() == Material.CROSSBOW && item.hasItemMeta()) {
         return (Integer)item.getItemMeta().getPersistentDataContainer().getOrDefault(this.gunTypeKey, PersistentDataType.INTEGER, 0) == 2;
      } else {
         return false;
      }
   }

   private void setAimedVisual(ItemStack gun) {
      ItemMeta itemMeta = gun.getItemMeta();
      if (itemMeta instanceof CrossbowMeta crossbowMeta) {
         if (!crossbowMeta.hasChargedProjectiles()) {
            crossbowMeta.addChargedProjectile(new ItemStack(Material.ARROW));
            gun.setItemMeta(crossbowMeta);
            return;
         }
      }

   }

   private void clearAimVisual(Player player) {
      for(ItemStack item : player.getInventory().getContents()) {
         this.clearAimedGun(item);
      }

      this.clearAimedGun(player.getInventory().getItemInOffHand());
   }

   private void clearAimedGun(ItemStack gun) {
      if (this.isArmiAtlGun(gun)) {
         ItemMeta itemMeta = gun.getItemMeta();
         if (itemMeta instanceof CrossbowMeta) {
            CrossbowMeta crossbowMeta = (CrossbowMeta)itemMeta;
            if (crossbowMeta.hasChargedProjectiles()) {
               crossbowMeta.setChargedProjectiles(List.of());
               gun.setItemMeta(crossbowMeta);
               return;
            }
         }

      }
   }
}
