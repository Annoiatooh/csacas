package org.example;

import com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class MeleeWeaponListener implements Listener {
   private static final String MENU_TITLE = "Armi bianche";
   private static final double HIT_DAMAGE = (double)2.0F;
   private static final int EFFECT_DURATION_TICKS = 40;
   private static final long NANOS_PER_MILLISECOND = 1000000L;
   private final NamespacedKey weaponKey;
   private final NamespacedKey durabilityKey;
   private final Map<UUID, Map<Weapon, Long>> nextHitAt = new HashMap();

   MeleeWeaponListener(Plugin plugin) {
      this.weaponKey = new NamespacedKey(plugin, "arma_bianca");
      this.durabilityKey = new NamespacedKey(plugin, "durabilita_arma_bianca");
   }

   void openMenu(Player player) {
      Inventory inventory = Bukkit.createInventory((InventoryHolder)null, 27, Component.text("Armi bianche", NamedTextColor.GOLD));
      ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
      ItemMeta fillerMeta = filler.getItemMeta();
      fillerMeta.displayName(Component.text(" "));
      filler.setItemMeta(fillerMeta);

      for(int slot = 0; slot < inventory.getSize(); ++slot) {
         inventory.setItem(slot, filler);
      }

      inventory.setItem(10, this.createWeapon(MeleeWeaponListener.Weapon.MACHETE, 100));
      inventory.setItem(12, this.createWeapon(MeleeWeaponListener.Weapon.KNUCKLES, 100));
      inventory.setItem(14, this.createWeapon(MeleeWeaponListener.Weapon.SPIKED_CLUB, 100));
      inventory.setItem(16, this.createWeapon(MeleeWeaponListener.Weapon.FOLDING_KNIFE, 100));
      player.openInventory(inventory);
   }

   private ItemStack createWeapon(Weapon weapon, int durability) {
      ItemStack item = new ItemStack(Material.STICK);
      ItemMeta meta = item.getItemMeta();
      meta.displayName(Component.text(weapon.displayName, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
      meta.setCustomModelData(weapon.modelId);
      meta.getPersistentDataContainer().set(this.weaponKey, PersistentDataType.STRING, weapon.id);
      meta.getPersistentDataContainer().set(this.durabilityKey, PersistentDataType.INTEGER, durability);
      meta.lore(createLore(durability));
      item.setItemMeta(meta);
      return item;
   }

   private static List<Component> createLore(int durability) {
      return List.of(Component.text("Durabilità: " + durability + "%", NamedTextColor.DARK_RED));
   }

   private Weapon getWeapon(ItemStack item) {
      if (item != null && item.getType() == Material.STICK && item.hasItemMeta()) {
         ItemMeta meta = item.getItemMeta();
         String id = (String)meta.getPersistentDataContainer().get(this.weaponKey, PersistentDataType.STRING);
         if (id != null && meta.hasCustomModelData()) {
            for(Weapon weapon : MeleeWeaponListener.Weapon.values()) {
               if (weapon.id.equals(id) && weapon.modelId == meta.getCustomModelData()) {
                  return weapon;
               }
            }

            return null;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onWeaponHit(EntityDamageByEntityEvent event) {
      Entity var3 = event.getDamager();
      if (var3 instanceof Player player) {
         if (!TaserListener.isTasered(player) && !UtilityItemsListener.isRestrained(player)) {
            ItemStack item = player.getInventory().getItemInMainHand();
            Weapon weapon = this.getWeapon(item);
            if (weapon != null) {
               long now = System.nanoTime();
               Map<Weapon, Long> playerCooldowns = (Map)this.nextHitAt.computeIfAbsent(player.getUniqueId(), (ignored) -> new HashMap());
               Long nextAllowedHit = (Long)playerCooldowns.get(weapon);
               if (nextAllowedHit != null && now < nextAllowedHit) {
                  event.setCancelled(true);
               } else {
                  playerCooldowns.put(weapon, now + weapon.cooldownMillis * 1000000L);
                  double effectiveDamage = (double)2.0F;
                  Entity var12 = event.getEntity();
                  if (var12 instanceof LivingEntity) {
                     LivingEntity target = (LivingEntity)var12;
                     if (target.getEquipment() != null) {
                        ItemStack chestplate = target.getEquipment().getChestplate();
                        if (chestplate != null && chestplate.getType() == Material.DIAMOND_CHESTPLATE) {
                           effectiveDamage = (double)0.5F;
                        } else if (chestplate != null && chestplate.getType() == Material.GOLDEN_CHESTPLATE) {
                           effectiveDamage = (double)1.0F;
                        }
                     }
                  }

                  event.setDamage(effectiveDamage == (double)2.0F ? (double)2.0F : ArmiAtlPlugin.rawDamageForEffectiveDamage(event.getEntity(), effectiveDamage));
                  ItemMeta meta = item.getItemMeta();
                  int durability = (Integer)meta.getPersistentDataContainer().getOrDefault(this.durabilityKey, PersistentDataType.INTEGER, 100);
                  int remaining = Math.max(0, durability - weapon.lossPerHit);
                  if (remaining == 0) {
                     player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
                     player.sendActionBar(Component.text(weapon.displayName + " si è rotta.", NamedTextColor.RED));
                  } else {
                     meta.getPersistentDataContainer().set(this.durabilityKey, PersistentDataType.INTEGER, remaining);
                     meta.lore(createLore(remaining));
                     item.setItemMeta(meta);
                  }
               }
            }
         } else {
            event.setCancelled(true);
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onMeleeKnockback(EntityKnockbackByEntityEvent event) {
      Entity var3 = event.getHitBy();
      if (var3 instanceof Player attacker) {
         if (this.getWeapon(attacker.getInventory().getItemInMainHand()) != null) {
            event.setCancelled(true);
         }
      }

   }

   @EventHandler
   public void onMenuClick(InventoryClickEvent event) {
      if (this.isWeaponMenu(event.getView().title())) {
         event.setCancelled(true);
         HumanEntity var3 = event.getWhoClicked();
         if (var3 instanceof Player) {
            Player player = (Player)var3;
            if (event.getRawSlot() >= 0 && event.getRawSlot() < event.getView().getTopInventory().getSize()) {
               ItemStack selected = event.getCurrentItem();
               if (this.getWeapon(selected) == null) {
                  return;
               }

               Map<Integer, ItemStack> leftovers = player.getInventory().addItem(new ItemStack[]{selected.clone()});
               leftovers.values().forEach((leftover) -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
               return;
            }
         }

      }
   }

   @EventHandler
   public void onMenuDrag(InventoryDragEvent event) {
      if (this.isWeaponMenu(event.getView().title())) {
         event.setCancelled(true);
      }

   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      this.nextHitAt.remove(event.getPlayer().getUniqueId());
   }

   private boolean isWeaponMenu(Component title) {
      return "Armi bianche".equals(PlainTextComponentSerializer.plainText().serialize(title));
   }

   private static enum Weapon {
      MACHETE("machete", "Machete", 214, 1000L, 5),
      KNUCKLES("tirapugni", "Tirapugni", 213, 1000L, 3),
      SPIKED_CLUB("mazza_chiodata", "Mazza chiodata", 215, 1500L, 7),
      FOLDING_KNIFE("coltello", "Coltello a serramanico", 216, 1000L, 2);

      private final String id;
      private final String displayName;
      private final int modelId;
      private final long cooldownMillis;
      private final int lossPerHit;

      private Weapon(String id, String displayName, int modelId, long cooldownMillis, int lossPerHit) {
         this.id = id;
         this.displayName = displayName;
         this.modelId = modelId;
         this.cooldownMillis = cooldownMillis;
         this.lossPerHit = lossPerHit;
      }

      // $FF: synthetic method
      private static Weapon[] $values() {
         return new Weapon[]{MACHETE, KNUCKLES, SPIKED_CLUB, FOLDING_KNIFE};
      }
   }
}
