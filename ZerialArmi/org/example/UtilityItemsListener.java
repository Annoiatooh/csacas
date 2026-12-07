package org.example;

import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.ItemDisplay.ItemDisplayTransform;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

final class UtilityItemsListener implements Listener {
   private static final long SMOKE_DURATION_MILLIS = 20000L;
   private static final long SMOKE_COOLDOWN_MILLIS = 2000L;
   private static final double SMOKE_RADIUS_SQUARED = (double)12.25F;
   private static final NamespacedKey RESTRAINED_KEY = new NamespacedKey("armiatl", "corda_immobilizzato");
   private static final NamespacedKey RESTRAINT_TYPE_KEY = new NamespacedKey("armiatl", "tipo_immobilizzazione");
   private static final NamespacedKey RESTRAINT_OWNER_KEY = new NamespacedKey("armiatl", "immobilizzato_da");
   private final Plugin plugin;
   private final AdditionalItemFactory items;
   private final SmanettaCommand smanettaCommand;
   private final NamespacedKey smokeProjectileKey;
   private final NamespacedKey atlantisSmokeProjectileKey = new NamespacedKey("atlantisweapons", "fumogeno_proiettile");
   private final Map<UUID, Long> smokeCooldowns = new ConcurrentHashMap();
   private final Map<UUID, BukkitTask> restraintActions = new ConcurrentHashMap();
   private final List<SmokeCloud> smokeClouds = new ArrayList();
   private final Random random = new Random();
   private final Set<UUID> visionUsers = ConcurrentHashMap.newKeySet();

   UtilityItemsListener(Plugin plugin, AdditionalItemFactory items, SmanettaCommand smanettaCommand) {
      this.plugin = plugin;
      this.items = items;
      this.smanettaCommand = smanettaCommand;
      this.smokeProjectileKey = new NamespacedKey(plugin, "fumogeno_proiettile");
      Bukkit.getScheduler().runTaskTimer(plugin, this::updateSmokeAndVision, 20L, 5L);
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = false
   )
   public void onRightClick(PlayerInteractEvent event) {
      if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
         Player player = event.getPlayer();
         if (!TaserListener.isTasered(player) && !isRestrained(player)) {
            ItemStack item = event.getItem();
            if (this.items.isType(item, "visore")) {
               event.setCancelled(true);
               this.equipVisor(player, event.getHand());
            } else if (event.getHand() == EquipmentSlot.HAND && this.items.isType(item, "fumogeno")) {
               event.setCancelled(true);
               this.throwSmokeGrenade(player, player.getInventory().getItemInMainHand());
            }

         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onRopeUse(PlayerInteractEntityEvent event) {
      if (event.getHand() == EquipmentSlot.HAND) {
         Entity var3 = event.getRightClicked();
         if (var3 instanceof Player) {
            Player target = (Player)var3;
            if (!target.equals(event.getPlayer())) {
               Player user = event.getPlayer();
               ItemStack restraintItem = user.getInventory().getItemInMainHand();
               String restraintType = this.items.isType(restraintItem, "corda") ? "corda" : (this.items.isType(restraintItem, "manette") ? "manette" : (this.items.isType(restraintItem, "tronchesi") ? "tronchesi" : null));
               if (restraintType == null) {
                  return;
               }

               event.setCancelled(true);
               if (!TaserListener.isTasered(user) && !isRestrained(user) && user.getWorld() == target.getWorld() && !(user.getLocation().distanceSquared(target.getLocation()) > (double)12.25F)) {
                  boolean release = isRestrained(target);
                  if ("tronchesi".equals(restraintType)) {
                     if (!release) {
                        user.sendActionBar(AtlantisActionBar.notice("Questo giocatore non è ammanettato", NamedTextColor.RED));
                        return;
                     }

                     if (!"manette".equals(restraintType(target))) {
                        user.sendActionBar(AtlantisActionBar.notice("È legato con una corda", NamedTextColor.RED));
                        return;
                     }

                     if (this.items.uses(restraintItem) <= 0) {
                        user.sendActionBar(AtlantisActionBar.notice("Tronchesi esaurite", NamedTextColor.RED));
                        return;
                     }
                  } else if (release && !restraintType.equals(restraintType(target))) {
                     return;
                  }

                  if (!release && "corda".equals(restraintType) && this.items.ropeUses(restraintItem) <= 0) {
                     return;
                  }

                  this.startRestraintAction(user, target, restraintType, release);
                  return;
               }

               return;
            }
         }
      }

   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onProjectileHit(ProjectileHitEvent event) {
      Projectile var3 = event.getEntity();
      if (var3 instanceof Snowball snowball) {
         if (snowball.getPersistentDataContainer().has(this.smokeProjectileKey, PersistentDataType.BYTE) || snowball.getPersistentDataContainer().has(this.atlantisSmokeProjectileKey, PersistentDataType.BYTE)) {
            Location location = this.smokeGroundLocation(event);
            ItemStack grenade = snowball.getItem().clone();
            grenade.setAmount(1);
            ItemDisplay grenadeDisplay = (ItemDisplay)location.getWorld().spawn(location, ItemDisplay.class, (display) -> {
               display.setItemStack(grenade);
               display.setItemDisplayTransform(ItemDisplayTransform.GROUND);
               display.setBillboard(Billboard.FIXED);
               display.setPersistent(false);
               display.setTransformation(new Transformation(new Vector3f(0.0F, 0.02F, 0.0F), new AxisAngle4f(), new Vector3f(0.7F, 0.7F, 0.7F), new AxisAngle4f()));
            });
            Bukkit.getScheduler().runTaskLater(this.plugin, () -> this.createSmokeCloud(location, grenadeDisplay), 16L);
            snowball.remove();
            return;
         }
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRestrainedJump(PlayerJumpEvent event) {
      if (isRestrained(event.getPlayer())) {
         event.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRestrainedSlotChange(PlayerItemHeldEvent event) {
      if (isRestrained(event.getPlayer())) {
         event.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRestrainedSwap(PlayerSwapHandItemsEvent event) {
      Player player = event.getPlayer();
      if (isRestrained(player)) {
         event.setCancelled(true);
         if (this.items.isFirearm(player.getInventory().getItemInMainHand())) {
            event.setMainHandItem(player.getInventory().getItemInMainHand().clone());
            event.setOffHandItem(player.getInventory().getItemInOffHand().clone());
         }

      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRestrainedDrop(PlayerDropItemEvent event) {
      if (isRestrained(event.getPlayer())) {
         event.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRestrainedInteract(PlayerInteractEvent event) {
      if (isRestrained(event.getPlayer())) {
         event.setCancelled(true);
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRestrainedAttack(EntityDamageByEntityEvent event) {
      Entity var3 = event.getDamager();
      if (var3 instanceof Player player) {
         if (isRestrained(player)) {
            event.setCancelled(true);
         }
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRestrainedInventoryClick(InventoryClickEvent event) {
      HumanEntity var3 = event.getWhoClicked();
      if (var3 instanceof Player player) {
         if (isRestrained(player)) {
            event.setCancelled(true);
         }
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onRestrainedInventoryDrag(InventoryDragEvent event) {
      HumanEntity var3 = event.getWhoClicked();
      if (var3 instanceof Player player) {
         if (isRestrained(player)) {
            event.setCancelled(true);
         }
      }

   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onJoin(PlayerJoinEvent event) {
      Player player = event.getPlayer();
      Bukkit.getScheduler().runTask(this.plugin, () -> {
         if (isRestrained(player)) {
            this.applyRestraintEffect(player);
         }

      });
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onDeath(PlayerDeathEvent event) {
      Player player = event.getEntity();
      player.getPersistentDataContainer().remove(RESTRAINED_KEY);
      player.getPersistentDataContainer().remove(RESTRAINT_TYPE_KEY);
      player.getPersistentDataContainer().remove(RESTRAINT_OWNER_KEY);
      PlayerInventory inventory = player.getInventory();
      ItemStack[] contents = inventory.getContents();

      for(int slot = 0; slot < contents.length; ++slot) {
         if (this.items.isType(contents[slot], "manette") || this.items.isType(contents[slot], "corda")) {
            inventory.setItem(slot, new ItemStack(Material.AIR));
         }
      }

      event.getDrops().removeIf((item) -> this.items.isType(item, "manette") || this.items.isType(item, "corda"));
      player.removePotionEffect(PotionEffectType.SLOWNESS);
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onQuit(PlayerQuitEvent event) {
      UUID playerId = event.getPlayer().getUniqueId();
      this.smokeCooldowns.remove(playerId);
      this.visionUsers.remove(playerId);
      BukkitTask action = (BukkitTask)this.restraintActions.remove(playerId);
      if (action != null) {
         action.cancel();
      }

   }

   private void equipVisor(Player player, EquipmentSlot hand) {
      PlayerInventory inventory = player.getInventory();
      ItemStack held = hand == EquipmentSlot.OFF_HAND ? inventory.getItemInOffHand() : inventory.getItemInMainHand();
      ItemStack previousHelmet = inventory.getHelmet();
      inventory.setHelmet(held.clone());
      if (hand == EquipmentSlot.OFF_HAND) {
         inventory.setItemInOffHand(previousHelmet == null ? new ItemStack(Material.AIR) : previousHelmet);
      } else {
         inventory.setItemInMainHand(previousHelmet == null ? new ItemStack(Material.AIR) : previousHelmet);
      }

      player.updateInventory();
   }

   private void throwSmokeGrenade(Player player, ItemStack grenade) {
      long now = System.currentTimeMillis();
      long cooldown = (Long)this.smokeCooldowns.getOrDefault(player.getUniqueId(), 0L);
      if (now >= cooldown) {
         this.smokeCooldowns.put(player.getUniqueId(), now + 2000L);
         Snowball projectile = (Snowball)player.launchProjectile(Snowball.class, player.getEyeLocation().getDirection().multiply(1.2));
         ItemStack visual = grenade.clone();
         visual.setAmount(1);
         projectile.setItem(visual);
         projectile.getPersistentDataContainer().set(this.smokeProjectileKey, PersistentDataType.BYTE, (byte)1);
         projectile.getPersistentDataContainer().set(this.atlantisSmokeProjectileKey, PersistentDataType.BYTE, (byte)1);
         player.getWorld().playSound(player.getLocation(), "minecraft:entity.snowball.throw", 1.0F, 1.0F);
         if (player.getGameMode() != GameMode.CREATIVE) {
            grenade.setAmount(grenade.getAmount() - 1);
            if (grenade.getAmount() <= 0) {
               player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
            }
         }

      }
   }

   private Location smokeGroundLocation(ProjectileHitEvent event) {
      Location impact = event.getEntity().getLocation();
      Block hitBlock = event.getHitBlock();
      if (hitBlock != null && event.getHitBlockFace() == BlockFace.UP) {
         return hitBlock.getLocation().add((double)0.5F, 1.02, (double)0.5F);
      } else {
         Block start = hitBlock == null ? impact.getBlock() : hitBlock.getRelative(event.getHitBlockFace() == null ? BlockFace.DOWN : event.getHitBlockFace());

         for(int y = start.getY(); y >= start.getWorld().getMinHeight(); --y) {
            Block candidate = start.getWorld().getBlockAt(start.getX(), y, start.getZ());
            if (!candidate.isPassable()) {
               return candidate.getLocation().add((double)0.5F, 1.02, (double)0.5F);
            }
         }

         return impact;
      }
   }

   private void createSmokeCloud(Location center, ItemDisplay grenadeDisplay) {
      this.smokeClouds.add(new SmokeCloud(center.clone(), System.currentTimeMillis() + 20000L));
      List<ItemDisplay> displays = new ArrayList();

      for(int i = 0; i < 3; ++i) {
         Location location = center.clone().add((this.random.nextDouble() - (double)0.5F) * 2.4, 0.6 + this.random.nextDouble() * 0.4, (this.random.nextDouble() - (double)0.5F) * 2.4);
         location.setYaw(this.random.nextFloat() * 360.0F);
         ItemDisplay display = (ItemDisplay)center.getWorld().spawn(location, ItemDisplay.class, (entity) -> {
            ItemStack cloud = new ItemStack(Material.LEATHER_CHESTPLATE);
            LeatherArmorMeta meta = (LeatherArmorMeta)cloud.getItemMeta();
            meta.setCustomModelData(3);
            cloud.setItemMeta(meta);
            entity.setItemStack(cloud);
            entity.setBillboard(Billboard.FIXED);
            entity.setPersistent(false);
            entity.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(2.5F, 2.5F, 2.5F), new AxisAngle4f()));
         });
         displays.add(display);
      }

      BukkitTask movement = Bukkit.getScheduler().runTaskTimer(this.plugin, () -> {
         for(ItemDisplay display : displays) {
            if (display.isValid()) {
               float scale = 2.5F * (0.92F + this.random.nextFloat() * 0.16F);
               display.setInterpolationDelay(0);
               display.setInterpolationDuration(30);
               display.setTransformation(new Transformation(new Vector3f((float)((this.random.nextDouble() - (double)0.5F) * 1.8), (float)(0.6 + (this.random.nextDouble() - (double)0.5F) * 0.6), (float)((this.random.nextDouble() - (double)0.5F) * 1.8)), new AxisAngle4f((float)Math.toRadians((double)(this.random.nextInt(180) - 90)), 0.0F, 1.0F, 0.0F), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            }
         }

      }, 2L, 30L);
      Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
         movement.cancel();
         displays.forEach(Entity::remove);
         grenadeDisplay.remove();
      }, 400L);
   }

   private void updateSmokeAndVision() {
      long now = System.currentTimeMillis();
      Iterator<SmokeCloud> iterator = this.smokeClouds.iterator();

      while(iterator.hasNext()) {
         SmokeCloud cloud = (SmokeCloud)iterator.next();
         if (cloud.expiresAt() > now && cloud.location().getWorld() != null) {
            for(Player player : cloud.location().getWorld().getPlayers()) {
               if (!(player.getLocation().distanceSquared(cloud.location()) > (double)12.25F)) {
                  MainPm12Patch.cancelAutomaticFire(player.getUniqueId());
                  if (this.hasVisor(player)) {
                     player.removePotionEffect(PotionEffectType.BLINDNESS);
                  } else {
                     player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 70, 0, false, false, false));
                  }
               }
            }
         } else {
            iterator.remove();
         }
      }

      for(Player player : Bukkit.getOnlinePlayers()) {
         if (this.hasVisor(player)) {
            PotionEffect current = player.getPotionEffect(PotionEffectType.NIGHT_VISION);
            if (current == null || !current.isInfinite()) {
               player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, -1, 0, false, false, false));
            }

            this.visionUsers.add(player.getUniqueId());
         } else if (this.visionUsers.remove(player.getUniqueId())) {
            player.removePotionEffect(PotionEffectType.NIGHT_VISION);
         }

         if (isRestrained(player)) {
            this.applyRestraintEffect(player);
         }
      }

   }

   private boolean hasVisor(Player player) {
      return this.items.isType(player.getInventory().getHelmet(), "visore");
   }

   boolean blocksShooting(Player player) {
      if (this.hasVisor(player)) {
         return false;
      } else {
         long now = System.currentTimeMillis();

         for(SmokeCloud cloud : this.smokeClouds) {
            if (cloud.expiresAt() > now && cloud.location().getWorld() != null && cloud.location().getWorld().equals(player.getWorld()) && cloud.location().distanceSquared(player.getLocation()) <= (double)12.25F) {
               return true;
            }
         }

         return false;
      }
   }

   static boolean isRestrained(Player player) {
      return (Byte)player.getPersistentDataContainer().getOrDefault(RESTRAINED_KEY, PersistentDataType.BYTE, (byte)0) == 1;
   }

   static String restraintType(Player player) {
      return (String)player.getPersistentDataContainer().getOrDefault(RESTRAINT_TYPE_KEY, PersistentDataType.STRING, "corda");
   }

   static UUID restrainedBy(Player player) {
      String value = (String)player.getPersistentDataContainer().get(RESTRAINT_OWNER_KEY, PersistentDataType.STRING);
      if (value == null) {
         return null;
      } else {
         try {
            return UUID.fromString(value);
         } catch (IllegalArgumentException var3) {
            return null;
         }
      }
   }

   static boolean hasRestrainedBy(UUID playerId) {
      for(Player player : Bukkit.getOnlinePlayers()) {
         if (playerId.equals(restrainedBy(player))) {
            return true;
         }
      }

      return false;
   }

   private void restrain(Player player, String type, Player owner) {
      player.setSneaking(false);
      Bukkit.getPluginManager().callEvent(new PlayerToggleSneakEvent(player, false));
      if ("manette".equals(type)) {
         ItemStack offhand = player.getInventory().getItemInOffHand();
         if (!offhand.getType().isAir()) {
            player.getInventory().addItem(new ItemStack[]{offhand}).values().forEach((leftover) -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
         }

         player.getInventory().setItemInOffHand(this.items.createHandcuffs());
      }

      player.getPersistentDataContainer().set(RESTRAINED_KEY, PersistentDataType.BYTE, (byte)1);
      player.getPersistentDataContainer().set(RESTRAINT_TYPE_KEY, PersistentDataType.STRING, type);
      player.getPersistentDataContainer().set(RESTRAINT_OWNER_KEY, PersistentDataType.STRING, owner.getUniqueId().toString());
      this.applyRestraintEffect(player);
   }

   private void release(Player player) {
      if ("manette".equals(restraintType(player)) && this.items.isType(player.getInventory().getItemInOffHand(), "manette")) {
         player.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
      }

      player.getPersistentDataContainer().remove(RESTRAINED_KEY);
      player.getPersistentDataContainer().remove(RESTRAINT_TYPE_KEY);
      player.getPersistentDataContainer().remove(RESTRAINT_OWNER_KEY);
      player.removePotionEffect(PotionEffectType.SLOWNESS);
   }

   boolean releaseByStaff(Player player, String expectedType) {
      if (isRestrained(player) && expectedType.equals(restraintType(player))) {
         this.release(player);
         return true;
      } else {
         return false;
      }
   }

   private void startRestraintAction(final Player user, final Player target, final String type, final boolean release) {
      final UUID userId = user.getUniqueId();
      if (!this.restraintActions.containsKey(userId)) {
         if ("manette".equals(type) && !release) {
            this.smanettaCommand.markOfficerAction(user);
         }

         final int heldSlot = user.getInventory().getHeldItemSlot();
         final String label = release ? ("manette".equals(type) ? "Tolgo le manette... " : ("tronchesi".equals(type) ? "Taglio le manette... " : "Slego... ")) : ("manette".equals(type) ? "Ammanetto... " : "Lego... ");
         BukkitRunnable action = new BukkitRunnable() {
            private int elapsedTicks;

            public void run() {
               ItemStack held;
               boolean var10000;
               label116: {
                  label115: {
                     held = user.getInventory().getItemInMainHand();
                     if (user.isOnline() && !user.isDead() && target.isOnline() && !target.isDead() && user.getInventory().getHeldItemSlot() == heldSlot && UtilityItemsListener.this.items.isType(held, type) && !TaserListener.isTasered(user) && !UtilityItemsListener.isRestrained(user) && user.getWorld().equals(target.getWorld()) && user.getLocation().distanceSquared(target.getLocation()) <= (double)12.25F) {
                        if (release) {
                           if (UtilityItemsListener.isRestrained(target)) {
                              if ("tronchesi".equals(type)) {
                                 if ("manette".equals(UtilityItemsListener.restraintType(target))) {
                                    break label115;
                                 }
                              } else if (type.equals(UtilityItemsListener.restraintType(target))) {
                                 break label115;
                              }
                           }
                        } else if (!UtilityItemsListener.isRestrained(target)) {
                           break label115;
                        }
                     }

                     var10000 = false;
                     break label116;
                  }

                  var10000 = true;
               }

               boolean valid = var10000;
               if (!valid) {
                  UtilityItemsListener.this.cancelRestraintAction(userId);
                  if (user.isOnline()) {
                     user.sendActionBar(AtlantisActionBar.notice("Azione interrotta", NamedTextColor.RED));
                  }

               } else {
                  if (this.elapsedTicks % 10 == 0 && !"corda".equals(type)) {
                     String sound = "tronchesi".equals(type) ? "minecraft:block.chain.fall" : "minecraft:block.chain.hit";
                     target.getWorld().playSound(target.getLocation(), sound, 1.0F, 1.0F);
                  }

                  double progress = Math.min(1.0D, (double)this.elapsedTicks / 60.0D);
                  user.sendActionBar(Component.text(label, NamedTextColor.GRAY).append(AtlantisActionBar.smallProgressBar(progress)));
                  this.elapsedTicks += 2;
                  if (this.elapsedTicks >= 60) {
                     UtilityItemsListener.this.cancelRestraintAction(userId);
                     if (release) {
                        UtilityItemsListener.this.release(target);
                        if ("tronchesi".equals(type)) {
                           int uses = UtilityItemsListener.this.items.uses(held) - 1;
                           user.getInventory().setItemInMainHand(uses > 0 ? UtilityItemsListener.this.items.createTronchesi(uses) : new ItemStack(Material.AIR));
                           if (uses <= 0) {
                              user.getWorld().playSound(user.getLocation(), "minecraft:entity.item.break", 1.0F, 1.0F);
                              user.sendMessage(Component.text("Le tronchesi si sono rotte.", NamedTextColor.RED));
                           }
                        }

                        user.sendMessage(Component.text("manette".equals(type) ? "Hai tolto le manette a " + target.getName() + "." : ("tronchesi".equals(type) ? "Hai tagliato le manette a " + target.getName() + "." : "Hai slegato " + target.getName() + "."), NamedTextColor.GREEN));
                        target.sendMessage(Component.text("manette".equals(type) ? "Ti hanno tolto le manette." : ("tronchesi".equals(type) ? "Ti hanno tagliato le manette." : "Ti hanno slegato."), NamedTextColor.GREEN));
                     } else {
                        if ("corda".equals(type)) {
                           int uses = UtilityItemsListener.this.items.ropeUses(held);
                           if (uses <= 0) {
                              return;
                           }

                           user.getInventory().setItemInMainHand(UtilityItemsListener.this.items.createRopeAfterUse(uses - 1));
                        }

                        UtilityItemsListener.this.restrain(target, type, user);
                        user.sendMessage(Component.text("manette".equals(type) ? "Hai ammanettato " + target.getName() + "." : "Hai legato " + target.getName() + ".", NamedTextColor.GREEN));
                        target.sendMessage(Component.text("manette".equals(type) ? "Sei stato ammanettato." : "Sei stato legato.", NamedTextColor.RED));
                     }
                  }
               }
            }
         };
         this.restraintActions.put(userId, action.runTaskTimer(this.plugin, 0L, 2L));
      }
   }

   private void cancelRestraintAction(UUID userId) {
      BukkitTask task = (BukkitTask)this.restraintActions.remove(userId);
      if (task != null) {
         task.cancel();
      }

   }

   private void applyRestraintEffect(Player player) {
      PotionEffect current = player.getPotionEffect(PotionEffectType.SLOWNESS);
      if (current == null || current.getAmplifier() < 3 || current.getDuration() < 40) {
         player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 3, false, false, false));
      }

   }

   private static record SmokeCloud(Location location, long expiresAt) {
   }
}
