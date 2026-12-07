package org.example;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

final class ArsenalItemsListener implements Listener {
   private final AdditionalItemFactory items;

   ArsenalItemsListener(AdditionalItemFactory items) {
      this.items = items;
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void addUtilityItemsToArsenals(InventoryOpenEvent event) {
      String title = PlainTextComponentSerializer.plainText().serialize(event.getView().title());
      Inventory inventory = event.getView().getTopInventory();
      if (title.equals("Arsenale Armi") && inventory.getSize() == 27) {
         inventory.setItem(17, (ItemStack)null);

         for(int slot = 18; slot <= 21; ++slot) {
            inventory.setItem(slot, (ItemStack)null);
         }
      } else if (title.equals("Arsenale Munizioni") && inventory.getSize() == 27) {
         inventory.setItem(22, this.items.createTaserDarts());
      }

   }
}
