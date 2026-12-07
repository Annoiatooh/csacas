package org.example;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Level;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Event.Result;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.projectiles.ProjectileSource;

public final class ArmiAtlPlugin extends Main {
   private MeleeWeaponListener meleeWeaponListener;
   private AdditionalItemFactory additionalItems;
   private ObjectsMenuListener objectsMenuListener;
   private UtilityItemsListener utilityItemsListener;
   private SmanettaCommand smanettaCommand;
   private BalaclavaNameplateListener balaclavaNameplateListener;
   private Field firearmCooldownsField;
   private NamespacedKey gunTypeKey;
   private NamespacedKey hasMagazineKey;

   public void onEnable() {
      super.onEnable();

      try {
         this.firearmCooldownsField = Main.class.getDeclaredField("cooldowns");
         this.firearmCooldownsField.setAccessible(true);
      } catch (ReflectiveOperationException exception) {
         throw new IllegalStateException("Impossibile inizializzare il reset del cooldown dopo il teletrasporto.", exception);
      }

      this.gunTypeKey = new NamespacedKey(this, "tipo_arma");
      this.hasMagazineKey = new NamespacedKey(this, "ha_caricatore");
      this.additionalItems = new AdditionalItemFactory(this);
      this.meleeWeaponListener = new MeleeWeaponListener(this);
      this.objectsMenuListener = new ObjectsMenuListener(this.additionalItems);
      this.smanettaCommand = new SmanettaCommand(this, this.additionalItems);
      this.balaclavaNameplateListener = new BalaclavaNameplateListener(this, this.additionalItems);
      this.utilityItemsListener = new UtilityItemsListener(this, this.additionalItems, this.smanettaCommand);
      AdminRestraintCommand adminRestraintCommand = new AdminRestraintCommand(this.utilityItemsListener);
      this.getCommand("armibianche").setExecutor(this::openMeleeWeapons);
      PluginCommand var10000 = this.getCommand("oggetti");
      ObjectsMenuListener var10001 = this.objectsMenuListener;
      Objects.requireNonNull(var10001);
      var10000.setExecutor(var10001::openMenu);
      this.getCommand("smanetta").setExecutor(this.smanettaCommand);
      this.getCommand("adminsmanetta").setExecutor(adminRestraintCommand);
      this.getCommand("adminscorda").setExecutor(adminRestraintCommand);
      this.getCommand("passamontagna").setExecutor(this::handleBalaclavaCommand);
      this.getCommand("passamontagna").setTabCompleter(this::completeBalaclavaCommand);
      this.getServer().getPluginManager().registerEvents(this.meleeWeaponListener, this);
      this.getServer().getPluginManager().registerEvents(this.objectsMenuListener, this);
      this.getServer().getPluginManager().registerEvents(new AimVisualListener(this), this);
      this.getServer().getPluginManager().registerEvents(this.balaclavaNameplateListener, this);
      this.getServer().getPluginManager().registerEvents(new ArsenalItemsListener(this.additionalItems), this);
      this.getServer().getPluginManager().registerEvents(new FirearmNameStyleListener(this), this);
      this.getServer().getPluginManager().registerEvents(new TaserListener(this, this.additionalItems, this.utilityItemsListener, this.smanettaCommand), this);
      this.getServer().getPluginManager().registerEvents(this.utilityItemsListener, this);
      this.getServer().getPluginManager().registerEvents(new BreachingToolsListener(this, this.additionalItems), this);
   }

   public void onDisable() {
      if (this.smanettaCommand != null) {
         this.smanettaCommand.shutdown();
      }

      if (this.balaclavaNameplateListener != null) {
         this.balaclavaNameplateListener.shutdown();
      }

      super.onDisable();
   }

   @EventHandler
   public void onAim(PlayerToggleSneakEvent event) {
      if (!event.isSneaking() || !UtilityItemsListener.isRestrained(event.getPlayer())) {
         super.onAim(event);
      }
   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void onTeleport(PlayerTeleportEvent event) {
      try {
         Object cooldownState = this.firearmCooldownsField.get(this);
         if (cooldownState instanceof Map<?, ?> cooldowns) {
            cooldowns.remove(event.getPlayer().getUniqueId());
         } else {
            this.getLogger().severe("Il cooldown delle armi non è disponibile dopo il teletrasporto.");
         }
      } catch (IllegalAccessException exception) {
         this.getLogger().log(Level.SEVERE, "Impossibile azzerare il cooldown dell'arma dopo il teletrasporto.", exception);
      }

   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (command.getName().equalsIgnoreCase("gap") && !sender.hasPermission("staff.armi")) {
         sender.sendMessage("Non hai il permesso staff.armi.");
         return true;
      } else if (command.getName().equalsIgnoreCase("getgun") && args.length > 0 && sender.hasPermission("staff.armi") && this.isExcludedFromGetGun(args)) {
         sender.sendMessage("Questo oggetto non è disponibile con /getgun.");
         return true;
      } else {
         if (command.getName().equalsIgnoreCase("getgun") && args.length > 0) {
            String itemName = args[0].toLowerCase();
            if (itemName.equals("manette")) {
               if (!sender.hasPermission("staff.armi")) {
                  sender.sendMessage("Non hai il permesso staff.armi.");
                  return true;
               }

               if (sender instanceof Player) {
                  Player player = (Player)sender;
                  switch (itemName) {
                     case "manette":
                        this.giveItem(player, this.additionalItems.createHandcuffs());
                        return true;
                     default:
                        throw new IllegalStateException("Unexpected item: " + itemName);
                  }
               }

               sender.sendMessage("Solo un giocatore può usare questo comando.");
               return true;
            }
         }

         if (command.getName().equalsIgnoreCase("getammo") && args.length > 0 && (args[0].equalsIgnoreCase("dardo_taser") || args[0].equalsIgnoreCase("taser"))) {
            if (!sender.hasPermission("staff.armi")) {
               sender.sendMessage("Non hai il permesso staff.armi.");
               return true;
            } else if (sender instanceof Player) {
               Player player = (Player)sender;
               this.giveItem(player, this.additionalItems.createTaserDarts());
               return true;
            } else {
               sender.sendMessage("Solo un giocatore può usare questo comando.");
               return true;
            }
         } else {
            return super.onCommand(sender, command, label, args);
         }
      }
   }

   private boolean isExcludedFromGetGun(String[] args) {
      String itemName = String.join("_", args).toLowerCase(Locale.ROOT);
      return Set.of("taser", "pistola_elettrica", "corda", "px4halloween", "px4_halloween", "fumogeno", "visore", "visore_notturno").contains(itemName);
   }

   private boolean handleBalaclavaCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!sender.hasPermission("staff.armi")) {
         sender.sendMessage("Non hai il permesso staff.armi.");
         return true;
      } else if (args.length == 1 && args[0].equalsIgnoreCase("get")) {
         if (sender instanceof Player) {
            Player player = (Player)sender;
            this.giveBalaclava(player);
            sender.sendMessage(Component.text("Hai ricevuto il passamontagna.", NamedTextColor.GREEN));
            return true;
         } else {
            sender.sendMessage("Solo un giocatore può usare /passamontagna get.");
            return true;
         }
      } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
         Player target = Bukkit.getPlayerExact(args[1]);
         if (target == null) {
            sender.sendMessage(Component.text("Giocatore non trovato o offline.", NamedTextColor.RED));
            return true;
         } else {
            this.giveBalaclava(target);
            sender.sendMessage(Component.text("Passamontagna dato a " + target.getName() + ".", NamedTextColor.GREEN));
            if (target != sender) {
               target.sendMessage(Component.text("Hai ricevuto un passamontagna.", NamedTextColor.GREEN));
            }

            return true;
         }
      } else {
         sender.sendMessage(Component.text("Uso: /passamontagna get oppure /passamontagna give <giocatore>", NamedTextColor.YELLOW));
         return true;
      }
   }

   private List<String> completeBalaclavaCommand(CommandSender sender, Command command, String alias, String[] args) {
      if (!sender.hasPermission("staff.armi")) {
         return List.of();
      } else if (args.length == 1) {
         String prefix = args[0].toLowerCase(Locale.ROOT);
         return (List)List.of("get", "give").stream().filter((option) -> option.startsWith(prefix)).collect(Collectors.toList());
      } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
         String prefix = args[1].toLowerCase(Locale.ROOT);
         return (List)Bukkit.getOnlinePlayers().stream().map(Player::getName).filter((name) -> name.toLowerCase(Locale.ROOT).startsWith(prefix)).collect(Collectors.toList());
      } else {
         return List.of();
      }
   }

   private void giveBalaclava(Player player) {
      ItemStack item = this.additionalItems.createBalaclava();
      if (player.getInventory().firstEmpty() == -1) {
         player.getWorld().dropItemNaturally(player.getLocation(), item);
      } else {
         player.getInventory().addItem(new ItemStack[]{item});
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onInteract(PlayerInteractEvent event) {
      Player player = event.getPlayer();
      if (!TaserListener.isTasered(player) && !UtilityItemsListener.isRestrained(player)) {
         boolean clickAction = event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK || event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK;
         if (!clickAction || event.getHand() != EquipmentSlot.OFF_HAND || !this.additionalItems.isType(event.getItem(), "taser") && !this.additionalItems.isType(event.getItem(), "mirino")) {
            if (clickAction && this.utilityItemsListener.blocksShooting(player) && this.isShootingWeaponInUse(player, event.getItem())) {
               event.setCancelled(true);
               event.setUseItemInHand(Result.DENY);
               event.setUseInteractedBlock(Result.DENY);
               player.sendActionBar(AtlantisActionBar.notice("Non puoi sparare dentro un fumogeno", NamedTextColor.RED));
               MainPm12Patch.cancelAutomaticFire(player.getUniqueId());
            } else {
               if ((event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) && this.isMissingMagazineRightClick(player, event.getHand(), event.getItem())) {
                  event.setUseItemInHand(Result.DENY);
               }

               if (event.getHand() == EquipmentSlot.HAND && (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) && this.additionalItems.isType(player.getInventory().getItemInMainHand(), "mirino") && this.additionalItems.isFirearm(player.getInventory().getItemInOffHand())) {
                  this.smanettaCommand.markOfficerAction(player);
               }

               if (event.getHand() == EquipmentSlot.HAND && event.getAction() != Action.PHYSICAL) {
                  ItemStack item = event.getItem();
                  boolean aimingWithTaser = player.isSneaking() && this.additionalItems.isType(player.getInventory().getItemInOffHand(), "taser");
                  if (this.additionalItems.isType(item, "taser") || this.additionalItems.isType(item, "fumogeno") || this.additionalItems.isType(item, "visore") || aimingWithTaser) {
                     event.setCancelled(true);
                     event.setUseItemInHand(Result.DENY);
                     event.setUseInteractedBlock(Result.DENY);
                     return;
                  }
               }

               super.onInteract(event);
            }
         } else {
            event.setCancelled(true);
            event.setUseItemInHand(Result.DENY);
            event.setUseInteractedBlock(Result.DENY);
         }
      } else {
         event.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onDamage(EntityDamageByEntityEvent event) {
      Entity var6 = event.getDamager();
      Player var10000;
      if (var6 instanceof Player player) {
         var10000 = player;
      } else {
         label48: {
            var6 = event.getDamager();
            if (var6 instanceof Projectile projectile) {
               ProjectileSource var9 = projectile.getShooter();
               if (var9 instanceof Player shooter) {
                  var10000 = shooter;
                  break label48;
               }
            }

            var10000 = null;
         }
      }

      Player attacker = var10000;
      if (attacker != null && event.getDamager() == attacker) {
         double desiredDamage = this.isGunType((Player)attacker, 25) ? this.pm12EffectiveDamage(event.getEntity()) : (this.isGunType((Player)attacker, 2) ? this.barrettEffectiveDamage(event.getEntity()) : (double)0.0F);
         if (desiredDamage > (double)0.0F) {
            event.setDamage(rawDamageForEffectiveDamage(event.getEntity(), desiredDamage));
         }
      }

      if (attacker == null || !TaserListener.isTasered(attacker) && !UtilityItemsListener.isRestrained(attacker)) {
         if (attacker != null && this.utilityItemsListener.blocksShooting(attacker)) {
            event.setCancelled(true);
            attacker.sendActionBar(AtlantisActionBar.notice("Non puoi sparare dentro un fumogeno", NamedTextColor.RED));
            MainPm12Patch.cancelAutomaticFire(attacker.getUniqueId());
         } else {
            super.onDamage(event);
         }
      } else {
         event.setCancelled(true);
      }
   }

   private boolean isGunType(Player player, int type) {
      return this.isGunType(player.getInventory().getItemInMainHand(), type) || this.isGunType(player.getInventory().getItemInOffHand(), type);
   }

   private boolean isGunType(ItemStack item, int type) {
      return item != null && item.getType() == Material.CROSSBOW && item.hasItemMeta() && (Integer)item.getItemMeta().getPersistentDataContainer().getOrDefault(this.gunTypeKey, PersistentDataType.INTEGER, 0) == type;
   }

   private double pm12EffectiveDamage(Entity target) {
      if (target instanceof LivingEntity livingTarget) {
         EntityEquipment equipment = livingTarget.getEquipment();
         if (equipment == null) {
            return (double)6.0F;
         } else {
            ItemStack chestplate = equipment.getChestplate();
            if (chestplate != null && chestplate.getType() == Material.DIAMOND_CHESTPLATE) {
               return (double)4.0F;
            } else if (chestplate != null && chestplate.getType() == Material.GOLDEN_CHESTPLATE) {
               return (double)5.0F;
            } else {
               for(ItemStack armorPiece : equipment.getArmorContents()) {
                  if (armorPiece != null && !armorPiece.getType().isAir()) {
                     return (double)0.0F;
                  }
               }

               return (double)6.0F;
            }
         }
      } else {
         return (double)0.0F;
      }
   }

   private double barrettEffectiveDamage(Entity target) {
      if (target instanceof LivingEntity livingTarget) {
         EntityEquipment equipment = livingTarget.getEquipment();
         ItemStack chestplate = equipment == null ? null : equipment.getChestplate();
         return chestplate != null && chestplate.getType() == Material.DIAMOND_CHESTPLATE ? (double)18.0F : livingTarget.getHealth();
      } else {
         return (double)0.0F;
      }
   }

   static double rawDamageForEffectiveDamage(Entity target, double desiredDamage) {
      if (!(target instanceof LivingEntity livingTarget)) {
         return desiredDamage;
      } else {
         double armor = livingTarget.getAttribute(Attribute.GENERIC_ARMOR) == null ? (double)0.0F : livingTarget.getAttribute(Attribute.GENERIC_ARMOR).getValue();
         double toughness = livingTarget.getAttribute(Attribute.GENERIC_ARMOR_TOUGHNESS) == null ? (double)0.0F : livingTarget.getAttribute(Attribute.GENERIC_ARMOR_TOUGHNESS).getValue();
         double low = desiredDamage;

         double high;
         for(high = desiredDamage; damageAfterArmor(high, armor, toughness) < desiredDamage; high *= (double)2.0F) {
         }

         for(int i = 0; i < 32; ++i) {
            double middle = (low + high) / (double)2.0F;
            if (damageAfterArmor(middle, armor, toughness) < desiredDamage) {
               low = middle;
            } else {
               high = middle;
            }
         }

         return high;
      }
   }

   private static double damageAfterArmor(double damage, double armor, double toughness) {
      double reduction = Math.min((double)20.0F, Math.max(armor / (double)5.0F, armor - damage / ((double)2.0F + toughness / (double)4.0F)));
      return damage * ((double)1.0F - reduction / (double)25.0F);
   }

   private boolean isShootingWeaponInUse(Player player, ItemStack clickedItem) {
      ItemStack mainHand = player.getInventory().getItemInMainHand();
      ItemStack offHand = player.getInventory().getItemInOffHand();
      return this.isShootingWeapon(clickedItem) || this.isShootingWeapon(mainHand) || this.additionalItems.isType(clickedItem, "mirino") && this.isShootingWeapon(offHand) || player.isSneaking() && this.additionalItems.isType(offHand, "taser");
   }

   private boolean isShootingWeapon(ItemStack item) {
      return this.additionalItems.isFirearm(item) || this.additionalItems.isType(item, "taser");
   }

   private boolean isMissingMagazineRightClick(Player player, EquipmentSlot hand, ItemStack clickedItem) {
      ItemStack mainHand = player.getInventory().getItemInMainHand();
      ItemStack offHand = player.getInventory().getItemInOffHand();
      if (!AdditionalItemFactory.isMagazine(mainHand) && !AdditionalItemFactory.isMagazine(offHand)) {
         ItemStack firearm;
         if (this.additionalItems.isFirearm(clickedItem)) {
            firearm = clickedItem;
         } else if (hand == EquipmentSlot.HAND && this.additionalItems.isFirearm(mainHand)) {
            firearm = mainHand;
         } else if (hand == EquipmentSlot.HAND && (this.additionalItems.isType(clickedItem, "mirino") || this.additionalItems.isType(mainHand, "mirino")) && this.additionalItems.isFirearm(offHand)) {
            firearm = offHand;
         } else if (hand == EquipmentSlot.OFF_HAND && this.additionalItems.isFirearm(offHand)) {
            firearm = offHand;
         } else {
            firearm = null;
         }

         if (firearm == null) {
            return false;
         } else {
            return !firearm.hasItemMeta() || (Integer)firearm.getItemMeta().getPersistentDataContainer().getOrDefault(this.hasMagazineKey, PersistentDataType.INTEGER, 0) != 1;
         }
      } else {
         return false;
      }
   }

   private boolean openMeleeWeapons(CommandSender sender, Command command, String label, String[] args) {
      if (sender instanceof Player player) {
         this.meleeWeaponListener.openMenu(player);
         return true;
      } else {
         sender.sendMessage("Questo comando può essere usato solo da un giocatore.");
         return true;
      }
   }

   private void giveItem(Player player, ItemStack item) {
      player.getInventory().addItem(new ItemStack[]{item}).values().forEach((leftover) -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
   }
}
