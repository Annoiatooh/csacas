package org.example;

import java.util.List;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class AdditionalItemFactory {
   private static final int FIRST_MAGAZINE_MODEL_ID = 394;
   private static final int LAST_MAGAZINE_MODEL_ID = 396;
   private static final Set<String> FIREARM_TYPES = Set.of("glock", "fs92", "px4", "mp5", "pm12", "pmx", "m4a1", "aug", "sc7090", "hk416", "arx200", "spas15", "barrett", "sako");
   private static final Set<Integer> ARMIATL_GUN_TYPES = Set.of(2, 4, 5, 6, 8, 9, 17, 18, 24, 25);
   private final NamespacedKey typeKey;
   private final NamespacedKey gunTypeKey;
   private final NamespacedKey chargesKey;
   private final NamespacedKey usesKey;
   private final NamespacedKey balaclavaKey;
   private final NamespacedKey atlantisTypeKey = new NamespacedKey("atlantisweapons", "tipo");
   private final NamespacedKey atlantisChargesKey = new NamespacedKey("atlantisweapons", "taser_cariche");
   private final NamespacedKey atlantisLoadedKey = new NamespacedKey("atlantisweapons", "taser_caricato");
   private final NamespacedKey atlantisUsesKey = new NamespacedKey("atlantisweapons", "usi");

   AdditionalItemFactory(Plugin plugin) {
      this.typeKey = new NamespacedKey(plugin, "tipo_oggetto_extra");
      this.gunTypeKey = new NamespacedKey(plugin, "tipo_arma");
      this.chargesKey = new NamespacedKey(plugin, "cariche_taser");
      this.usesKey = new NamespacedKey(plugin, "usi_corda");
      this.balaclavaKey = new NamespacedKey(plugin, "passamontagna");
   }

   ItemStack createTaser() {
      return this.createTaser(4);
   }

   ItemStack createTaser(int charges) {
      ItemStack item = new ItemStack(Material.CROSSBOW);
      ItemMeta meta = item.getItemMeta();
      meta.displayName(this.displayName("Pistola elettrica"));
      meta.setCustomModelData(charges > 0 ? 20 : 21);
      meta.setMaxStackSize(1);
      this.tagType(meta, "taser");
      meta.getPersistentDataContainer().set(this.chargesKey, PersistentDataType.INTEGER, charges);
      meta.getPersistentDataContainer().set(this.atlantisChargesKey, PersistentDataType.INTEGER, charges);
      meta.getPersistentDataContainer().set(this.atlantisLoadedKey, PersistentDataType.BYTE, (byte)(charges > 0 ? 1 : 0));
      item.setItemMeta(meta);
      return item;
   }

   ItemStack createTaserDarts() {
      ItemStack item = this.createStick("Dardo Pistola elettrica", 398, "dardo_taser", 16);
      item.setAmount(16);
      return item;
   }

   ItemStack createSmokeGrenade() {
      return this.createStick("Fumogeno", 144, "fumogeno", 16);
   }

   ItemStack createNightVisionVisor() {
      return this.createStick("Visore Notturno", 290, "visore", 1);
   }

   ItemStack createHandcuffs() {
      return this.createStick("Manette", 68, "manette", 1);
   }

   ItemStack createTronchesi() {
      return this.createTronchesi(10);
   }

   ItemStack createTronchesi(int uses) {
      return this.createItemWithUses("Tronchesi", 291, "tronchesi", uses);
   }

   ItemStack createBalaclava() {
      ItemStack item = this.createStick("Passamontagna", 64, "passamontagna", 1);
      ItemMeta meta = item.getItemMeta();
      meta.getPersistentDataContainer().set(this.balaclavaKey, PersistentDataType.BYTE, (byte)1);
      item.setItemMeta(meta);
      return item;
   }

   ItemStack createFireAxe() {
      ItemStack item = new ItemStack(Material.IRON_AXE);
      ItemMeta meta = item.getItemMeta();
      meta.displayName(this.displayName("Ascia Vigili del Fuoco"));
      meta.setCustomModelData(1);
      meta.setMaxStackSize(1);
      this.tagType(meta, "ascia_vdf");
      item.setItemMeta(meta);
      return item;
   }

   ItemStack createCrowbar() {
      return this.createStick("Piede di Porco", 65, "piede_porco", 1);
   }

   ItemStack createBatteringRam() {
      return this.createStick("Ariete", 66, "ariete", 1);
   }

   ItemStack createRope() {
      return this.createRope(10);
   }

   ItemStack createRope(int uses) {
      return this.createItemWithUses("Corda", 142, "corda", uses);
   }

   private ItemStack createItemWithUses(String name, int customModelData, String type, int uses) {
      ItemStack item = this.createStick(name, customModelData, type, 1);
      ItemMeta meta = item.getItemMeta();
      meta.getPersistentDataContainer().set(this.usesKey, PersistentDataType.INTEGER, uses);
      meta.getPersistentDataContainer().set(this.atlantisUsesKey, PersistentDataType.INTEGER, uses);
      meta.lore(List.of((TextComponent)Component.text("Utilizzi: " + uses, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
      item.setItemMeta(meta);
      return item;
   }

   boolean isType(ItemStack item, String type) {
      if (item != null && item.hasItemMeta()) {
         String localType = (String)item.getItemMeta().getPersistentDataContainer().get(this.typeKey, PersistentDataType.STRING);
         String atlantisType = (String)item.getItemMeta().getPersistentDataContainer().get(this.atlantisTypeKey, PersistentDataType.STRING);
         return type.equals(localType) || type.equals(atlantisType);
      } else {
         return false;
      }
   }

   boolean isFirearm(ItemStack item) {
      if (item != null && item.hasItemMeta()) {
         PersistentDataContainer data = item.getItemMeta().getPersistentDataContainer();
         String type = (String)data.get(this.atlantisTypeKey, PersistentDataType.STRING);
         Integer gunType = (Integer)data.get(this.gunTypeKey, PersistentDataType.INTEGER);
         return type != null && FIREARM_TYPES.contains(type) || gunType != null && ARMIATL_GUN_TYPES.contains(gunType);
      } else {
         return false;
      }
   }

   static boolean isMagazine(ItemStack item) {
      if (item != null && item.getType() == Material.STICK && item.hasItemMeta() && item.getItemMeta().hasCustomModelData()) {
         int model = item.getItemMeta().getCustomModelData();
         return model >= 394 && model <= 396;
      } else {
         return false;
      }
   }

   int charges(ItemStack item) {
      return item != null && item.hasItemMeta() ? (Integer)item.getItemMeta().getPersistentDataContainer().getOrDefault(this.chargesKey, PersistentDataType.INTEGER, (Integer)item.getItemMeta().getPersistentDataContainer().getOrDefault(this.atlantisChargesKey, PersistentDataType.INTEGER, 0)) : 0;
   }

   int ropeUses(ItemStack item) {
      return this.uses(item);
   }

   int uses(ItemStack item) {
      return item != null && item.hasItemMeta() ? (Integer)item.getItemMeta().getPersistentDataContainer().getOrDefault(this.usesKey, PersistentDataType.INTEGER, (Integer)item.getItemMeta().getPersistentDataContainer().getOrDefault(this.atlantisUsesKey, PersistentDataType.INTEGER, 0)) : 0;
   }

   ItemStack createRopeAfterUse(int uses) {
      return uses > 0 ? this.createRope(uses) : new ItemStack(Material.AIR);
   }

   private ItemStack createStick(String name, int customModelData, String type, int maxStackSize) {
      ItemStack item = new ItemStack(Material.STICK);
      ItemMeta meta = item.getItemMeta();
      meta.displayName(this.displayName(name));
      meta.setCustomModelData(customModelData);
      meta.setMaxStackSize(maxStackSize);
      this.tagType(meta, type);
      item.setItemMeta(meta);
      return item;
   }

   void tagType(ItemMeta meta, String type) {
      meta.getPersistentDataContainer().set(this.typeKey, PersistentDataType.STRING, type);
      meta.getPersistentDataContainer().set(this.atlantisTypeKey, PersistentDataType.STRING, type);
   }

   private Component displayName(String name) {
      return Component.text(name, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
   }
}
