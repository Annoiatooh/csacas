package org.example;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

final class ObjectsMenuListener implements Listener {
   private static final String MENU_TITLE = "Oggetti";
   private final AdditionalItemFactory items;

   ObjectsMenuListener(AdditionalItemFactory items) {
      this.items = items;
   }

   boolean openMenu(CommandSender sender, Command command, String label, String[] args) {
      if (!(sender instanceof Player player)) {
         sender.sendMessage("Questo comando può essere usato solo da un giocatore.");
         return true;
      } else {
         Inventory inventory = Bukkit.createInventory((InventoryHolder)null, 27, Component.text("Oggetti", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false));
         ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
         ItemMeta fillerMeta = filler.getItemMeta();
         fillerMeta.displayName(Component.text(" "));
         filler.setItemMeta(fillerMeta);

         for(int slot = 0; slot < inventory.getSize(); ++slot) {
            inventory.setItem(slot, filler);
         }

         inventory.setItem(10, this.items.createTaser());
         inventory.setItem(12, this.items.createNightVisionVisor());
         inventory.setItem(14, this.items.createHandcuffs());
         inventory.setItem(16, this.items.createRope());
         inventory.setItem(18, this.items.createTronchesi());
         inventory.setItem(20, this.items.createFireAxe());
         inventory.setItem(22, this.items.createSmokeGrenade());
         inventory.setItem(24, this.items.createCrowbar());
         inventory.setItem(26, this.items.createBatteringRam());
         player.openInventory(inventory);
         return true;
      }
   }

   @EventHandler
   public void onClick(InventoryClickEvent event) {
      if (this.isObjectsMenu(event)) {
         event.setCancelled(true);
         HumanEntity var3 = event.getWhoClicked();
         if (var3 instanceof Player) {
            Player player = (Player)var3;
            if (event.getRawSlot() >= 0 && event.getRawSlot() < event.getView().getTopInventory().getSize()) {
               ItemStack item = switch (event.getRawSlot()) {
                  case 10 -> this.items.createTaser();
                  case 12 -> this.items.createNightVisionVisor();
                  case 14 -> this.items.createHandcuffs();
                  case 16 -> this.items.createRope();
                  case 18 -> this.items.createTronchesi();
                  case 20 -> this.items.createFireAxe();
                  case 22 -> this.items.createSmokeGrenade();
                  case 24 -> this.items.createCrowbar();
                  case 26 -> this.items.createBatteringRam();
                  default -> null;
               };
               if (item != null) {
                  player.getInventory().addItem(new ItemStack[]{item}).values().forEach((leftover) -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
               }

               return;
            }
         }

      }
   }

   @EventHandler
   public void onDrag(InventoryDragEvent event) {
      if (this.isObjectsMenu(event)) {
         event.setCancelled(true);
      }

   }

   private boolean isObjectsMenu(InventoryEvent event) {
      return "Oggetti".equals(PlainTextComponentSerializer.plainText().serialize(event.getView().title()));
   }
}
