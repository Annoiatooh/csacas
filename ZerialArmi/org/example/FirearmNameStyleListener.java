package org.example;

import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

final class FirearmNameStyleListener implements Listener {
   private static final Set<Integer> FIREARM_MODEL_IDS = Set.of(2, 4, 5, 6, 8, 9, 17, 18, 24, 25);

   FirearmNameStyleListener(Plugin plugin) {
      Bukkit.getScheduler().runTaskTimer(plugin, this::updateOnlineItems, 1L, 10L);
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onInventoryOpen(InventoryOpenEvent event) {
      this.updateInventory(event.getView().getTopInventory());
      this.updateInventory(event.getPlayer().getInventory());
   }

   private void updateOnlineItems() {
      for(Player player : Bukkit.getOnlinePlayers()) {
         this.updateInventory(player.getInventory());
         this.updateInventory(player.getOpenInventory().getTopInventory());
      }

   }

   private void updateInventory(Inventory inventory) {
      for(ItemStack item : inventory.getContents()) {
         this.updateItemName(item);
      }

   }

   private void updateItemName(ItemStack item) {
      if (item != null && item.hasItemMeta()) {
         ItemMeta meta = item.getItemMeta();
         if (this.isFirearm(item, meta) || AdditionalItemFactory.isMagazine(item)) {
            String name = meta.displayName() == null ? "" : PlainTextComponentSerializer.plainText().serialize(meta.displayName());
            Component normalized = ((TextComponent)Component.text(name, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).decoration(TextDecoration.BOLD, false);
            if (!normalized.equals(meta.displayName())) {
               meta.displayName(normalized);
               item.setItemMeta(meta);
            }

         }
      }
   }

   private boolean isFirearm(ItemStack item, ItemMeta meta) {
      return item.getType() == Material.CROSSBOW && meta.hasCustomModelData() && FIREARM_MODEL_IDS.contains(meta.getCustomModelData());
   }
}
