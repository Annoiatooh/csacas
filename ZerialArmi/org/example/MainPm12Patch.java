package org.example;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;

public final class MainPm12Patch {
   private static final Map<UUID, BukkitTask> FIRE_TASKS = new ConcurrentHashMap();

   private MainPm12Patch() {
   }

   public static boolean handlePm12Command(Main main, CommandSender commandSender, Command command, String[] stringArray) {
      if (commandSender instanceof Player player) {
         if (stringArray.length != 0) {
            if (!player.hasPermission("staff.armi")) {
               return false;
            }

            if (!command.getName().equalsIgnoreCase("getgun") || !stringArray[0].equalsIgnoreCase("pm12") && !stringArray[0].equalsIgnoreCase("pm-12")) {
               if (!command.getName().equalsIgnoreCase("getammo") || !stringArray[0].equalsIgnoreCase("mag_pm12") && !stringArray[0].equalsIgnoreCase("mag_pm-12")) {
                  return false;
               }

               player.getInventory().addItem(new ItemStack[]{createPm12Magazine(main)});
               return true;
            }

            player.getInventory().addItem(new ItemStack[]{createPm12(main)});
            return true;
         }
      }

      return false;
   }

   public static void addPm12ToGui(Main main, Inventory inventory) {
      inventory.setItem(16, createPm12(main));
   }

   public static void addPm12MagazineToGui(Main main, Inventory inventory) {
      inventory.setItem(17, createPm12Magazine(main));
   }

   private static ItemStack createPm12(Main main) {
      try {
         Method method = Main.class.getDeclaredMethod("createGun", String.class, Integer.TYPE);
         method.setAccessible(true);
         ItemStack itemStack = (ItemStack)method.invoke(main, "PM-12", 4);
         ItemMeta itemMeta = itemStack.getItemMeta();
         itemMeta.displayName(Component.text("PM-12", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
         itemMeta.getPersistentDataContainer().set(new NamespacedKey(main, "tipo_arma"), PersistentDataType.INTEGER, 25);
         itemStack.setItemMeta(itemMeta);
         return itemStack;
      } catch (ReflectiveOperationException reflectiveOperationException) {
         throw new IllegalStateException("Cannot create PM-12", reflectiveOperationException);
      }
   }

   private static ItemStack createPm12Magazine(Main main) {
      try {
         Method method = Main.class.getDeclaredMethod("createMag", String.class, Integer.TYPE, Integer.TYPE, Integer.TYPE);
         method.setAccessible(true);
         return (ItemStack)method.invoke(main, "Caricatore PM-12", 0, 30, 395);
      } catch (ReflectiveOperationException reflectiveOperationException) {
         throw new IllegalStateException("Cannot create PM-12 magazine", reflectiveOperationException);
      }
   }

   public static void handleMagExtraction(Main main, Player player, ItemStack itemStack) {
      try {
         invoke(main, "flushAimingAmmo", new Class[]{Player.class}, player);
         ItemMeta itemMeta = itemStack.getItemMeta();
         if (itemMeta == null) {
            return;
         }

         NamespacedKey namespacedKey = key(main, "hasMagKey");
         if ((Integer)itemMeta.getPersistentDataContainer().getOrDefault(namespacedKey, PersistentDataType.INTEGER, 0) != 1) {
            return;
         }

         NamespacedKey namespacedKey2 = key(main, "shotsKey");
         NamespacedKey namespacedKey3 = key(main, "magTypeKey");
         int n = (Integer)itemMeta.getPersistentDataContainer().getOrDefault(namespacedKey2, PersistentDataType.INTEGER, 0);
         String string = (String)itemMeta.getPersistentDataContainer().get(namespacedKey3, PersistentDataType.STRING);
         itemMeta.getPersistentDataContainer().set(namespacedKey, PersistentDataType.INTEGER, 0);
         itemStack.setItemMeta(itemMeta);
         invoke(main, "updateGunLore", new Class[]{ItemStack.class}, itemStack);
         int n2 = 17;
         int n3 = 394;
         if (string != null) {
            if (string.contains("PM-12")) {
               n2 = 30;
               n3 = 395;
            } else if (string.contains("92FS")) {
               n2 = 15;
            } else if (string.contains("Barrett")) {
               n2 = 10;
               n3 = 396;
            } else if (string.contains("MP5") || string.contains("PMX") || string.contains("M4")) {
               n2 = 30;
               n3 = 395;
            }
         }

         Method method = Main.class.getDeclaredMethod("createMag", String.class, Integer.TYPE, Integer.TYPE, Integer.TYPE);
         method.setAccessible(true);
         ItemStack itemStack2 = (ItemStack)method.invoke(main, string != null ? string : "Caricatore", n, n2, n3);
         player.getInventory().addItem(new ItemStack[]{itemStack2});
         invoke(main, "updateAmmoActionBar", new Class[]{Player.class}, player);
         player.playSound(player.getLocation(), "weapons.reloadmagout", 1.0F, 1.0F);
      } catch (ReflectiveOperationException reflectiveOperationException) {
         main.getLogger().log(Level.SEVERE, "Could not extract magazine.", reflectiveOperationException);
      }

   }

   public static int magazineCapacity(Main main, String string) {
      if (string == null) {
         return 17;
      } else if (string.contains("Barrett")) {
         return 10;
      } else if (string.contains("92FS")) {
         return 15;
      } else {
         return !string.contains("PM-12") && !string.contains("MP5") && !string.contains("PMX") && !string.contains("M4") ? 17 : 30;
      }
   }

   private static NamespacedKey key(Main main, String string) throws ReflectiveOperationException {
      Field field = Main.class.getDeclaredField(string);
      field.setAccessible(true);
      return (NamespacedKey)field.get(main);
   }

   public static void startAutomaticFire(Main main, Player player) {
      UUID uUID = player.getUniqueId();
      BukkitTask bukkitTask = (BukkitTask)FIRE_TASKS.get(uUID);
      if (bukkitTask == null || bukkitTask.isCancelled()) {
         try {
            ItemStack itemStack = player.getInventory().getItemInOffHand();
            int n = gunType(main, itemStack);
            if (!isAutomaticGunType(n)) {
               return;
            }

            fireAutomaticShot(main, player);
            if (!player.isOnline() || !player.isSneaking() || !isAiming(main, player.getInventory().getItemInMainHand()) || !hasLoadedRounds(main, player, itemStack)) {
               return;
            }

            BukkitTask bukkitTask2 = Bukkit.getScheduler().runTaskTimer(main, () -> {
               try {
                  if (!player.isOnline() || !player.isSneaking() || !isAiming(main, player.getInventory().getItemInMainHand())) {
                     cancelAutomaticFire(uUID);
                     return;
                  }

                  ItemStack currentGun = player.getInventory().getItemInOffHand();
                  if (gunType(main, currentGun) != n || !hasLoadedRounds(main, player, currentGun)) {
                     cancelAutomaticFire(uUID);
                     return;
                  }

                  fireAutomaticShot(main, player);
               } catch (ReflectiveOperationException reflectiveOperationException) {
                  main.getLogger().log(Level.SEVERE, "Automatic fire failed.", reflectiveOperationException);
                  cancelAutomaticFire(uUID);
               }

            }, 1L, 1L);
            FIRE_TASKS.put(uUID, bukkitTask2);
         } catch (ReflectiveOperationException reflectiveOperationException) {
            main.getLogger().log(Level.SEVERE, "Could not start automatic fire.", reflectiveOperationException);
         }

      }
   }

   private static void fireAutomaticShot(Main main, Player player) throws ReflectiveOperationException {
      ItemStack gun = player.getInventory().getItemInOffHand();
      int ammoBefore = (Integer)invoke(main, "getGunAmmo", new Class[]{Player.class, ItemStack.class}, player, gun);
      invoke(main, "handleWeaponFire", new Class[]{Player.class}, player);
      ItemStack aimItem = player.getInventory().getItemInMainHand();
      ItemStack currentGun = player.getInventory().getItemInOffHand();
      int ammoAfter = (Integer)invoke(main, "getGunAmmo", new Class[]{Player.class, ItemStack.class}, player, currentGun);
      if (ammoAfter < ammoBefore && player.isOnline() && player.isSneaking() && isAiming(main, aimItem) && isAutomaticGunType(gunType(main, currentGun))) {
         ItemMeta gunMeta = currentGun.getItemMeta();
         if (gunMeta instanceof CrossbowMeta) {
            CrossbowMeta crossbowMeta = (CrossbowMeta)gunMeta;
            if (!crossbowMeta.hasChargedProjectiles()) {
               crossbowMeta.addChargedProjectile(new ItemStack(Material.ARROW));
               currentGun.setItemMeta(crossbowMeta);
            }
         }
      }

   }

   public static void handleCloseRangeFire(Main main, Player player) {
      try {
         if (isAiming(main, player.getInventory().getItemInMainHand()) && isAutomaticGunType(gunType(main, player.getInventory().getItemInOffHand()))) {
            startAutomaticFire(main, player);
         } else {
            invoke(main, "handleWeaponFire", new Class[]{Player.class}, player);
         }
      } catch (ReflectiveOperationException reflectiveOperationException) {
         main.getLogger().log(Level.SEVERE, "Close-range weapon fire failed.", reflectiveOperationException);
      }

   }

   public static void cancelAutomaticFire(UUID uUID) {
      BukkitTask bukkitTask = (BukkitTask)FIRE_TASKS.remove(uUID);
      if (bukkitTask != null && !bukkitTask.isCancelled()) {
         bukkitTask.cancel();
      }

   }

   public static boolean isKnownGunType(Main main, int n) {
      return n == 2 || n == 5 || n == 6 || n == 8 || n == 9 || n == 17 || n == 18 || n == 24 || n == 25;
   }

   public static boolean isAutomaticGunType(int n) {
      return n == 5 || n == 9 || n == 17 || n == 25;
   }

   public static double fireCooldown(int n) {
      double var10000;
      switch (n) {
         case 2:
            var10000 = (double)1.5F;
            break;
         case 3:
         case 4:
         case 7:
         case 10:
         case 11:
         case 12:
         case 13:
         case 14:
         case 15:
         case 16:
         case 19:
         case 20:
         case 21:
         case 22:
         case 23:
         default:
            var10000 = 0.8;
            break;
         case 5:
            var10000 = 0.3;
            break;
         case 6:
         case 8:
         case 18:
         case 24:
            var10000 = 0.65;
            break;
         case 9:
            var10000 = 0.3;
            break;
         case 17:
            var10000 = 0.35;
            break;
         case 25:
            var10000 = 0.4;
      }

      return var10000;
   }

   public static void breakHitGlass(Main main, Player player) {
      Location location = player.getEyeLocation();
      Location location2 = location.clone().add(location.getDirection().normalize().multiply((double)0.5F));
      RayTraceResult rayTraceResult = player.getWorld().rayTrace(location2, location.getDirection().normalize(), (double)50.0F, FluidCollisionMode.NEVER, true, 0.2, (entity) -> entity != player && !(entity instanceof Item) && !(entity instanceof ItemDisplay));
      RayTraceResult rayTraceResult2 = player.getWorld().rayTraceBlocks(location2, location.getDirection().normalize(), (double)50.0F);
      if (rayTraceResult2 != null && rayTraceResult2.getHitBlock() != null) {
         if (rayTraceResult == null || !(location2.toVector().distance(rayTraceResult.getHitPosition()) < location2.toVector().distance(rayTraceResult2.getHitPosition()))) {
            Block block = rayTraceResult2.getHitBlock();
            if (isGlass(block.getType())) {
               BlockData blockData = block.getBlockData().clone();
               block.setType(Material.AIR, false);
               Bukkit.getScheduler().runTaskLater(main, () -> {
                  if (block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4) && block.getType() == Material.AIR) {
                     block.setBlockData(blockData, false);
                  }

               }, 400L);
            }
         }
      }
   }

   public static boolean overrideDamage(Main main, Player player, LivingEntity livingEntity, int n) {
      double d;
      if (n == 5) {
         d = (double)4.0F;
      } else {
         if (n != 25) {
            return false;
         }

         d = (double)8.0F;
      }

      try {
         Field field = Main.class.getDeclaredField("projectileDamage");
         field.setAccessible(true);
         Set set = (Set)field.get(main);
         UUID uUID = player.getUniqueId();
         set.add(uUID);

         try {
            livingEntity.damage(d, player);
         } finally {
            set.remove(uUID);
         }

         return true;
      } catch (ReflectiveOperationException reflectiveOperationException) {
         throw new IllegalStateException("Could not mark weapon damage event.", reflectiveOperationException);
      }
   }

   public static boolean isPm12MagazineCompatible(String string, String string2) {
      return string.contains("PM-12") && string2.contains("PM-12");
   }

   public static void applyRecoil(Main main, Player player, int n) {
      if (isAutomaticGunType(n)) {
         Location location = player.getLocation();
         float f = n == 25 ? 0.7F : 0.25F;
         float f2 = n == 25 ? 1.0F : 0.55F;
         float f3 = ThreadLocalRandom.current().nextBoolean() ? f : -f;
         player.setRotation(location.getYaw() + f3, (float)Math.max((double)-90.0F, (double)(location.getPitch() - f2)));
      }
   }

   private static boolean isGlass(Material material) {
      String string = material.name();
      return material == Material.GLASS || string.endsWith("_GLASS") || string.endsWith("_GLASS_PANE");
   }

   private static int gunType(Main main, ItemStack itemStack) throws ReflectiveOperationException {
      return (Integer)invoke(main, "getGunType", new Class[]{ItemStack.class}, itemStack);
   }

   private static boolean isAiming(Main main, ItemStack itemStack) throws ReflectiveOperationException {
      return (Boolean)invoke(main, "isAiming", new Class[]{ItemStack.class}, itemStack);
   }

   private static boolean hasLoadedRounds(Main main, Player player, ItemStack itemStack) throws ReflectiveOperationException {
      return (Boolean)invoke(main, "hasLoadedRounds", new Class[]{Player.class, ItemStack.class}, player, itemStack);
   }

   private static Object invoke(Main main, String string, Class<?>[] classArray, Object... objectArray) throws ReflectiveOperationException {
      Method method = Main.class.getDeclaredMethod(string, classArray);
      method.setAccessible(true);

      try {
         return method.invoke(main, objectArray);
      } catch (InvocationTargetException invocationTargetException) {
         Throwable throwable = invocationTargetException.getCause();
         if (throwable instanceof RuntimeException runtimeException) {
            throw runtimeException;
         } else {
            throw new ReflectiveOperationException("Invocation failed: " + string, throwable);
         }
      }
   }
}
