package org.example;

import com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Collectors;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.ItemDisplay.ItemDisplayTransform;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.Event.Result;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.scoreboard.Team.Option;
import org.bukkit.scoreboard.Team.OptionStatus;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class Main extends JavaPlugin implements CommandExecutor, Listener, TabCompleter {
   private NamespacedKey shotsKey;
   private NamespacedKey hasMagKey;
   private NamespacedKey magTypeKey;
   private NamespacedKey gunTypeKey;
   private NamespacedKey aimingKey;
   private NamespacedKey balaclavaKey;
   private final HashMap<UUID, Long> cooldowns = new HashMap();
   private final HashMap<UUID, Long> jumpLockedUntil = new HashMap();
   private final Set<ItemDisplay> bulletDisplays = new HashSet();
   private final Set<ItemDisplay> casingDisplays = new HashSet();
   private final Set<UUID> projectileDamage = new HashSet();
   private final Set<Item> casingItems = new HashSet();
   private final HashMap<UUID, BukkitTask> automaticFireTasks = new HashMap();
   private final HashMap<UUID, Integer> aimingAmmo = new HashMap();
   private final HashMap<UUID, BukkitTask> magazineTasks = new HashMap();
   private final HashMap<UUID, Boolean> magazineTaskModes = new HashMap();
   private final HashMap<UUID, String> previousNameplateTeams = new HashMap();
   private final Set<UUID> maskedPlayers = ConcurrentHashMap.newKeySet();
   private final Set<UUID> tabHiddenPlayers = new HashSet();
   private boolean tabApiWarningLogged;
   private final double BARRETT_COOLDOWN = (double)1.5F;
   private final String GUN_GUI_TITLE = "Arsenale Armi";
   private final String AMMO_GUI_TITLE = "Arsenale Munizioni";
   private final String GAP_GUI_TITLE = "Scegli il giubbotto";
   private static final Key MAGAZINE_FONT = Key.key("minecraft", "caricatore");
   private static final Key DEFAULT_FONT = Key.key("minecraft", "default");

   public void onEnable() {
      this.shotsKey = new NamespacedKey(this, "colpi_caricatore");
      this.hasMagKey = new NamespacedKey(this, "ha_caricatore");
      this.magTypeKey = new NamespacedKey(this, "tipo_caricatore");
      this.gunTypeKey = new NamespacedKey(this, "tipo_arma");
      this.aimingKey = new NamespacedKey(this, "mirino");
      this.balaclavaKey = new NamespacedKey(this, "passamontagna");
      this.getCommand("getgun").setExecutor(this);
      this.getCommand("getgun").setTabCompleter(this);
      this.getCommand("getammo").setExecutor(this);
      this.getCommand("getammo").setTabCompleter(this);
      this.getCommand("gap").setExecutor(this);
      this.getCommand("passamontagna").setExecutor(this);
      this.getCommand("passamontagna").setTabCompleter(this);
      this.getServer().getPluginManager().registerEvents(this, this);
      Bukkit.getScheduler().runTaskTimer(this, () -> {
         for(Player player : Bukkit.getOnlinePlayers()) {
            this.updateAmmoActionBar(player);
            this.updateBalaclavaState(player);
         }

      }, 0L, 10L);
      this.getLogger().info("=======================================");
      this.getLogger().info("       ArmiAtl - FIX SWAP SLOT         ");
      this.getLogger().info("=======================================");
   }

   public void onDisable() {
      for(Player player : Bukkit.getOnlinePlayers()) {
         this.flushAimingAmmo(player);
         this.setAnonymousState(player, false);
      }

      for(ItemDisplay display : this.bulletDisplays) {
         display.remove();
      }

      this.bulletDisplays.clear();

      for(ItemDisplay display : this.casingDisplays) {
         display.remove();
      }

      this.casingDisplays.clear();

      for(Item casing : this.casingItems) {
         casing.remove();
      }

      this.casingItems.clear();

      for(BukkitTask task : this.magazineTasks.values()) {
         task.cancel();
      }

      this.magazineTasks.clear();
      this.magazineTaskModes.clear();

      for(BukkitTask task : this.automaticFireTasks.values()) {
         task.cancel();
      }

      this.automaticFireTasks.clear();
   }

   public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
      if (MainPm12Patch.handlePm12Command(this, sender, command, args)) {
         return true;
      } else if (command.getName().equalsIgnoreCase("passamontagna")) {
         return this.handleBalaclavaCommand(sender, args);
      } else if (command.getName().equalsIgnoreCase("gap")) {
         if (sender instanceof Player) {
            Player player = (Player)sender;
            this.openGapMenu(player);
            return true;
         } else {
            sender.sendMessage(Component.text("Solo un giocatore può usare /gap.", NamedTextColor.RED));
            return true;
         }
      } else if ((command.getName().equalsIgnoreCase("getgun") || command.getName().equalsIgnoreCase("getammo")) && !sender.hasPermission("staff.armi")) {
         sender.sendMessage(Component.text("Non hai il permesso staff.armi.", NamedTextColor.RED));
         return true;
      } else if (sender instanceof Player) {
         Player player = (Player)sender;
         if (command.getName().equalsIgnoreCase("getgun")) {
            if (args.length == 0) {
               this.openGunGUI(player);
               return true;
            } else {
               switch (args[0].toLowerCase()) {
                  case "armi" -> this.openGunGUI(player);
                  case "px4" -> player.getInventory().addItem(new ItemStack[]{this.createGun("Beretta PX4", 6)});
                  case "glock" -> player.getInventory().addItem(new ItemStack[]{this.createGun("Glock", 18)});
                  case "92fs" -> player.getInventory().addItem(new ItemStack[]{this.createGun("Beretta 92FS", 8)});
                  case "mp5" -> player.getInventory().addItem(new ItemStack[]{this.createGun("MP5", 17)});
                  case "pmx" -> player.getInventory().addItem(new ItemStack[]{this.createGun("PMX", 5)});
                  case "m4" -> player.getInventory().addItem(new ItemStack[]{this.createGun("M4", 9)});
                  case "barrett" -> player.getInventory().addItem(new ItemStack[]{this.createGun("Barrett M82", 2)});
                  case "px4halloween" -> player.getInventory().addItem(new ItemStack[]{this.createGun("PX4 Halloween", 24)});
                  default -> player.sendMessage(Component.text("Arma non trovata.", NamedTextColor.RED));
               }

               return true;
            }
         } else if (command.getName().equalsIgnoreCase("getammo")) {
            if (args.length == 0) {
               this.openAmmoGUI(player);
               return true;
            } else {
               switch (args[0].toLowerCase()) {
                  case "gui" -> this.openAmmoGUI(player);
                  case "mag_px4" -> player.getInventory().addItem(new ItemStack[]{this.createMag("Caricatore PX4", 0, 17, 394)});
                  case "mag_glock" -> player.getInventory().addItem(new ItemStack[]{this.createMag("Caricatore Glock", 0, 17, 394)});
                  case "mag_92fs" -> player.getInventory().addItem(new ItemStack[]{this.createMag("Caricatore 92FS", 0, 15, 394)});
                  case "mag_mp5" -> player.getInventory().addItem(new ItemStack[]{this.createMag("Caricatore MP5", 0, 30, 395)});
                  case "mag_pmx" -> player.getInventory().addItem(new ItemStack[]{this.createMag("Caricatore PMX", 0, 30, 395)});
                  case "mag_m4" -> player.getInventory().addItem(new ItemStack[]{this.createMag("Caricatore M4", 0, 30, 395)});
                  case "mag_barrett" -> player.getInventory().addItem(new ItemStack[]{this.createMag("Caricatore Barrett", 0, 10, 396)});
                  case "9mm" -> player.getInventory().addItem(new ItemStack[]{this.createBullet("9mm", 91, 64)});
                  case "m4_bullets" -> player.getInventory().addItem(new ItemStack[]{this.createBullet("Colpi M4", 94, 64)});
                  case "50cal" -> player.getInventory().addItem(new ItemStack[]{this.createBullet("Colpi .50 BMG", 92, 64)});
               }

               return true;
            }
         } else {
            return true;
         }
      } else {
         return true;
      }
   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void onShotDamage(EntityDamageByEntityEvent event) {
      Entity var4 = event.getEntity();
      if (var4 instanceof Player target) {
         var4 = event.getDamager();
         if (var4 instanceof Player shooter) {
            if (this.projectileDamage.contains(shooter.getUniqueId()) && event.getFinalDamage() > (double)0.0F) {
               UUID targetId = target.getUniqueId();
               long jumpUnlockTime = System.currentTimeMillis() + 3000L;
               this.jumpLockedUntil.put(targetId, jumpUnlockTime);
               Bukkit.getScheduler().runTaskLater(this, () -> this.jumpLockedUntil.remove(targetId, jumpUnlockTime), 60L);
            }
         }
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onPlayerJump(PlayerJumpEvent event) {
      UUID playerId = event.getPlayer().getUniqueId();
      Long jumpUnlockTime = (Long)this.jumpLockedUntil.get(playerId);
      if (jumpUnlockTime != null) {
         if (jumpUnlockTime > System.currentTimeMillis()) {
            event.setCancelled(true);
         } else {
            this.jumpLockedUntil.remove(playerId, jumpUnlockTime);
         }
      }

   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void onWeaponKnockback(EntityKnockbackByEntityEvent event) {
      if (this.projectileDamage.contains(event.getHitBy().getUniqueId())) {
         event.setCancelled(true);
      }

   }

   private boolean handleBalaclavaCommand(CommandSender sender, String[] args) {
      if (args.length == 1 && args[0].equalsIgnoreCase("get")) {
         if (sender instanceof Player) {
            Player player = (Player)sender;
            this.giveBalaclava(player);
            sender.sendMessage(Component.text("Hai ricevuto il passamontagna.", NamedTextColor.GREEN));
            return true;
         } else {
            sender.sendMessage(Component.text("Solo un giocatore può usare /passamontagna get.", NamedTextColor.RED));
            return true;
         }
      } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
         if (!sender.isOp() && !sender.hasPermission("armiatl.passamontagna.give")) {
            sender.sendMessage(Component.text("Non hai il permesso.", NamedTextColor.RED));
            return true;
         } else {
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
         }
      } else {
         sender.sendMessage(Component.text("Uso: /passamontagna get oppure /passamontagna give <giocatore>", NamedTextColor.YELLOW));
         return true;
      }
   }

   private void giveBalaclava(Player player) {
      ItemStack item = this.createBalaclava();
      if (player.getInventory().firstEmpty() == -1) {
         player.getWorld().dropItemNaturally(player.getLocation(), item);
      } else {
         player.getInventory().addItem(new ItemStack[]{item});
      }

   }

   private void openGapMenu(Player player) {
      InventoryHolder var10000 = (InventoryHolder)null;
      Objects.requireNonNull(this);
      Inventory inventory = Bukkit.createInventory(var10000, 9, Component.text("Scegli il giubbotto", NamedTextColor.GOLD));
      inventory.setItem(2, this.createGapVest(Material.GOLDEN_CHESTPLATE, "Giubbotto antiproiettile leggero"));
      inventory.setItem(6, this.createGapVest(Material.DIAMOND_CHESTPLATE, "Giubbotto antiproiettile pesante"));
      player.openInventory(inventory);
   }

   private ItemStack createGapVest(Material material, String displayName) {
      ItemStack vest = new ItemStack(material);
      ItemMeta meta = vest.getItemMeta();
      meta.setUnbreakable(true);
      meta.displayName(Component.text(displayName, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
      vest.setItemMeta(meta);
      return vest;
   }

   private boolean isGapMenu(InventoryView view) {
      String var10000 = PlainTextComponentSerializer.plainText().serialize(view.title());
      Objects.requireNonNull(this);
      return var10000.equals("Scegli il giubbotto");
   }

   private boolean isAmmoMenu(InventoryView view) {
      String var10000 = PlainTextComponentSerializer.plainText().serialize(view.title());
      Objects.requireNonNull(this);
      return var10000.equals("Arsenale Munizioni");
   }

   private ItemStack createBalaclava() {
      ItemStack item = new ItemStack(Material.STICK);
      ItemMeta meta = item.getItemMeta();
      meta.setCustomModelData(64);
      meta.displayName(Component.text("Passamontagna", NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false));
      meta.getPersistentDataContainer().set(this.balaclavaKey, PersistentDataType.BYTE, (byte)1);
      item.setItemMeta(meta);
      return item;
   }

   private boolean isBalaclava(ItemStack item) {
      return item != null && item.getType() == Material.STICK && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(this.balaclavaKey, PersistentDataType.BYTE);
   }

   private void equipBalaclava(Player player, Inventory sourceInventory, int sourceSlot) {
      ItemStack source = sourceInventory.getItem(sourceSlot);
      if (this.isBalaclava(source)) {
         ItemStack equipped = source.clone();
         equipped.setAmount(1);
         if (source.getAmount() > 1) {
            source.setAmount(source.getAmount() - 1);
            sourceInventory.setItem(sourceSlot, source);
         } else {
            sourceInventory.setItem(sourceSlot, (ItemStack)null);
         }

         ItemStack previousHelmet = player.getInventory().getHelmet();
         player.getInventory().setHelmet(equipped);
         player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 1.0F, 1.0F);
         if (previousHelmet != null && !previousHelmet.getType().isAir()) {
            HashMap<Integer, ItemStack> leftovers = player.getInventory().addItem(new ItemStack[]{previousHelmet});
            leftovers.values().forEach((item) -> player.getWorld().dropItemNaturally(player.getLocation(), item));
         }

         player.updateInventory();
         this.updateBalaclavaState(player);
      }
   }

   private void updateBalaclavaState(Player player) {
      this.setAnonymousState(player, this.isBalaclava(player.getInventory().getHelmet()));
   }

   private void setAnonymousState(Player player, boolean anonymous) {
      UUID playerId = player.getUniqueId();
      if (this.isTabEnabled()) {
         if (anonymous) {
            this.maskedPlayers.add(playerId);
            if (!this.tabHiddenPlayers.contains(playerId) && this.setTabNametagVisibility(player, false)) {
               this.tabHiddenPlayers.add(playerId);
            }
         } else {
            this.maskedPlayers.remove(playerId);
            if (this.tabHiddenPlayers.contains(playerId) && this.setTabNametagVisibility(player, true)) {
               this.tabHiddenPlayers.remove(playerId);
            }
         }

      } else {
         Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
         Team team = scoreboard.getTeam("armiatl_anon");
         if (team == null) {
            if (!anonymous) {
               return;
            }

            team = scoreboard.registerNewTeam("armiatl_anon");
         }

         team.setOption(Option.NAME_TAG_VISIBILITY, OptionStatus.NEVER);
         String entry = player.getName();
         if (anonymous) {
            if (!this.maskedPlayers.contains(playerId)) {
               for(Team existingTeam : scoreboard.getTeams()) {
                  if (existingTeam.hasEntry(entry) && !existingTeam.equals(team)) {
                     this.previousNameplateTeams.put(playerId, existingTeam.getName());
                     existingTeam.removeEntry(entry);
                     break;
                  }
               }

               this.maskedPlayers.add(playerId);
            }

            if (!team.hasEntry(entry)) {
               team.addEntry(entry);
            }
         } else {
            boolean wasMasked = this.maskedPlayers.remove(playerId);
            if (team.hasEntry(entry)) {
               team.removeEntry(entry);
               wasMasked = true;
            }

            if (!wasMasked) {
               return;
            }

            String previousTeamName = (String)this.previousNameplateTeams.remove(playerId);
            if (previousTeamName != null) {
               Team previousTeam = scoreboard.getTeam(previousTeamName);
               if (previousTeam != null) {
                  previousTeam.addEntry(entry);
               }
            }
         }

      }
   }

   private boolean isTabEnabled() {
      Plugin tabPlugin = Bukkit.getPluginManager().getPlugin("TAB");
      return tabPlugin != null && tabPlugin.isEnabled();
   }

   private boolean setTabNametagVisibility(Player player, boolean visible) {
      Plugin tabPlugin = Bukkit.getPluginManager().getPlugin("TAB");
      if (tabPlugin != null && tabPlugin.isEnabled()) {
         try {
            ClassLoader tabClassLoader = tabPlugin.getClass().getClassLoader();
            Class<?> tabApiClass = tabClassLoader.loadClass("me.neznamy.tab.api.TabAPI");
            Object tabApi = tabApiClass.getMethod("getInstance").invoke((Object)null);
            Object tabPlayer = null;

            for(Class<?> parameterType : List.of(Player.class, UUID.class, String.class)) {
               try {
                  Method getPlayer = tabApiClass.getMethod("getPlayer", parameterType);
                  Object argument = parameterType == Player.class ? player : (parameterType == UUID.class ? player.getUniqueId() : player.getName());
                  tabPlayer = getPlayer.invoke(tabApi, argument);
                  break;
               } catch (NoSuchMethodException var12) {
               }
            }

            if (tabPlayer == null) {
               return false;
            } else {
               Method getNameTagManager = tabApiClass.getMethod("getNameTagManager");
               Object nameTagManager = getNameTagManager.invoke(tabApi);
               Class<?> tabPlayerClass = tabClassLoader.loadClass("me.neznamy.tab.api.TabPlayer");
               Method setVisibility = getNameTagManager.getReturnType().getMethod(visible ? "showNametag" : "hideNametag", tabPlayerClass);
               setVisibility.invoke(nameTagManager, tabPlayer);
               return true;
            }
         } catch (LinkageError | ReflectiveOperationException exception) {
            if (!this.tabApiWarningLogged) {
               this.getLogger().log(Level.WARNING, "Unable to update nametag visibility through TAB.", exception);
               this.tabApiWarningLogged = true;
            }

            return false;
         }
      } else {
         return false;
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onBalaclavaChat(AsyncPlayerChatEvent event) {
      if (this.maskedPlayers.contains(event.getPlayer().getUniqueId())) {
         event.setFormat("Anonimo: %2$s");
      }

   }

   @EventHandler
   public void onJoin(PlayerJoinEvent event) {
      Bukkit.getScheduler().runTask(this, () -> this.updateBalaclavaState(event.getPlayer()));
   }

   @EventHandler
   public void onPluginEnable(PluginEnableEvent event) {
      if (event.getPlugin().getName().equalsIgnoreCase("TAB")) {
         this.tabHiddenPlayers.clear();
         this.tabApiWarningLogged = false;
         Bukkit.getScheduler().runTask(this, () -> Bukkit.getOnlinePlayers().forEach(this::updateBalaclavaState));
      }
   }

   @EventHandler
   public void onPluginDisable(PluginDisableEvent event) {
      if (event.getPlugin().getName().equalsIgnoreCase("TAB")) {
         this.tabHiddenPlayers.clear();
      }

   }

   public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
      if (args.length == 1) {
         List<String> options = new ArrayList();
         if (command.getName().equalsIgnoreCase("getgun")) {
            options.addAll(List.of("armi", "px4", "glock", "92fs", "mp5", "pmx", "m4", "barrett", "px4halloween"));
         } else if (command.getName().equalsIgnoreCase("getammo")) {
            options.addAll(List.of("gui", "mag_px4", "mag_glock", "mag_92fs", "mag_mp5", "mag_pmx", "mag_m4", "mag_barrett", "9mm", "m4_bullets", "50cal"));
         } else if (command.getName().equalsIgnoreCase("passamontagna")) {
            options.addAll(List.of("get", "give"));
         }

         return (List)options.stream().filter((s) -> s.toLowerCase().startsWith(args[0].toLowerCase())).collect(Collectors.toList());
      } else {
         return (List<String>)(args.length != 2 || !command.getName().equalsIgnoreCase("passamontagna") || !args[0].equalsIgnoreCase("give") || !sender.isOp() && !sender.hasPermission("armiatl.passamontagna.give") ? new ArrayList() : (List)Bukkit.getOnlinePlayers().stream().map(Player::getName).filter((name) -> name.toLowerCase().startsWith(args[1].toLowerCase())).collect(Collectors.toList()));
      }
   }

   private void openGunGUI(Player p) {
      Inventory inv = Bukkit.createInventory((InventoryHolder)null, 27, Component.text("Arsenale Armi", NamedTextColor.GOLD));
      ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
      ItemMeta fm = filler.getItemMeta();
      if (fm != null) {
         fm.displayName(Component.text(" "));
         filler.setItemMeta(fm);
      }

      for(int i = 0; i < 27; ++i) {
         inv.setItem(i, filler);
      }

      inv.setItem(9, this.createGun("Beretta PX4", 6));
      inv.setItem(10, this.createGun("Glock", 18));
      inv.setItem(11, this.createGun("Beretta 92FS", 8));
      inv.setItem(12, this.createGun("PMX", 5));
      inv.setItem(13, this.createGun("MP5", 17));
      inv.setItem(14, this.createGun("M4", 9));
      inv.setItem(15, this.createGun("Barrett M82", 2));
      inv.setItem(17, this.createGun("PX4 Halloween", 24));
      p.openInventory(inv);
      MainPm12Patch.addPm12ToGui(this, p.getOpenInventory().getTopInventory());
   }

   private void openAmmoGUI(Player player) {
      InventoryHolder var10000 = (InventoryHolder)null;
      Objects.requireNonNull(this);
      Inventory inventory = Bukkit.createInventory(var10000, 27, Component.text("Arsenale Munizioni", NamedTextColor.GOLD));
      ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
      ItemMeta fillerMeta = filler.getItemMeta();
      if (fillerMeta != null) {
         fillerMeta.displayName(Component.text(" "));
         filler.setItemMeta(fillerMeta);
      }

      for(int slot = 0; slot < inventory.getSize(); ++slot) {
         inventory.setItem(slot, filler);
      }

      inventory.setItem(10, this.createMag("Caricatore PX4", 0, 17, 394));
      inventory.setItem(11, this.createMag("Caricatore Glock", 0, 17, 394));
      inventory.setItem(12, this.createMag("Caricatore 92FS", 0, 15, 394));
      inventory.setItem(13, this.createMag("Caricatore MP5", 0, 30, 395));
      inventory.setItem(14, this.createMag("Caricatore PMX", 0, 30, 395));
      inventory.setItem(15, this.createMag("Caricatore M4", 0, 30, 395));
      inventory.setItem(16, this.createMag("Caricatore Barrett", 0, 10, 396));
      inventory.setItem(19, this.createBullet("9mm", 91, 64));
      inventory.setItem(20, this.createBullet("Colpi M4", 94, 64));
      inventory.setItem(21, this.createBullet("Colpi .50 BMG", 92, 64));
      player.openInventory(inventory);
      MainPm12Patch.addPm12MagazineToGui(this, player.getOpenInventory().getTopInventory());
   }

   @EventHandler(
      priority = EventPriority.HIGHEST
   )
   public void onInteract(PlayerInteractEvent event) {
      if (event.getHand() != EquipmentSlot.OFF_HAND) {
         Player player = event.getPlayer();
         Bukkit.getScheduler().runTask(this, () -> this.updateBalaclavaState(player));
         ItemStack main = player.getInventory().getItemInMainHand();
         ItemStack off = player.getInventory().getItemInOffHand();
         if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            if (this.isBalaclava(main)) {
               this.cancelRightClickUse(event);
               this.equipBalaclava(player, player.getInventory(), player.getInventory().getHeldItemSlot());
               return;
            }

            if (this.isMag(main)) {
               this.cancelRightClickUse(event);
               if (this.shouldUnloadMagazine(player, main)) {
                  this.unloadMagProgressively(player);
               } else {
                  this.loadMagProgressively(player);
               }

               return;
            }

            if (this.isPistol(main) && this.isMag(off)) {
               this.cancelRightClickUse(event);
               this.handleMagInsertion(player, main, off);
               return;
            }

            if (this.isPistol(main) || this.isAiming(main)) {
               this.cancelRightClickUse(event);
               ItemStack weapon = this.isPistol(main) ? main : off;
               if (this.hasMagazine(weapon)) {
                  this.handleMagExtraction(player, weapon);
               } else {
                  BukkitScheduler var10000 = Bukkit.getScheduler();
                  Objects.requireNonNull(player);
                  var10000.runTask(this, player::updateInventory);
               }

               return;
            }
         }

         if ((event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) && this.isAiming(main)) {
            event.setCancelled(true);
            ItemStack gun = player.getInventory().getItemInOffHand();
            if (this.isAutomaticGunType(this.getGunType(gun))) {
               this.startAutomaticFire(player);
            } else {
               this.handleWeaponFire(player);
            }
         }

      }
   }

   private void cancelRightClickUse(PlayerInteractEvent event) {
      event.setCancelled(true);
      event.setUseItemInHand(Result.DENY);
      event.setUseInteractedBlock(Result.DENY);
   }

   @EventHandler
   public void onViewModelsCommand(PlayerCommandPreprocessEvent event) {
      String[] parts = event.getMessage().substring(1).split("\\s+", 2);
      String command = parts[0];
      int namespaceSeparator = command.lastIndexOf(58);
      if (namespaceSeparator >= 0) {
         command = command.substring(namespaceSeparator + 1);
      }

      if (command.equalsIgnoreCase("viewmodels")) {
         this.getGunType(event.getPlayer().getInventory().getItemInMainHand());
      }

   }

   private void handleMagInsertion(Player player, ItemStack gun, ItemStack mag) {
      String gunN = this.getDisplayName(gun);
      String magN = this.getDisplayName(mag);
      boolean compatible = gunN.contains("PX4") && magN.contains("PX4") || gunN.contains("Glock") && magN.contains("Glock") || gunN.contains("92FS") && magN.contains("92FS") || gunN.contains("MP5") && magN.contains("MP5") || gunN.contains("PMX") && magN.contains("PMX") || gunN.contains("M4") && magN.contains("M4") || gunN.contains("Barrett") && magN.contains("Barrett");
      compatible = MainPm12Patch.isPm12MagazineCompatible(gunN, magN) | compatible;
      if (!compatible) {
         player.sendActionBar(Component.text("Caricatore non compatibile!", NamedTextColor.RED));
      } else {
         ItemMeta meta = gun.getItemMeta();
         if (meta != null && (Integer)meta.getPersistentDataContainer().getOrDefault(this.hasMagKey, PersistentDataType.INTEGER, 0) == 0) {
            int ammo = (Integer)mag.getItemMeta().getPersistentDataContainer().getOrDefault(this.shotsKey, PersistentDataType.INTEGER, 0);
            meta.getPersistentDataContainer().set(this.hasMagKey, PersistentDataType.INTEGER, 1);
            meta.getPersistentDataContainer().set(this.shotsKey, PersistentDataType.INTEGER, ammo);
            meta.getPersistentDataContainer().set(this.magTypeKey, PersistentDataType.STRING, magN);
            gun.setItemMeta(meta);
            this.updateGunLore(gun);
            player.getInventory().setItemInOffHand((ItemStack)null);
            this.updateAmmoActionBar(player);
            player.playSound(player.getLocation(), "weapons.reloadmagin", 1.0F, 1.0F);
         }
      }

   }

   private void handleMagExtraction(Player var1, ItemStack var2) {
      MainPm12Patch.handleMagExtraction(this, var1, var2);
   }

   private void handleWeaponFire(Player player) {
      ItemStack mainHand = player.getInventory().getItemInMainHand();
      ItemStack gun = this.isPistol(mainHand) ? mainHand : player.getInventory().getItemInOffHand();
      if (this.isPistol(gun)) {
         ItemMeta gMeta = gun.getItemMeta();
         if (gMeta != null) {
            int shots = this.getGunAmmo(player, gun);
            int hasMag = (Integer)gMeta.getPersistentDataContainer().getOrDefault(this.hasMagKey, PersistentDataType.INTEGER, 0);
            if (hasMag == 1 && shots > 0) {
               long now = System.currentTimeMillis();
               int cmd = this.getGunType(gun);
               double cd = this.fireCooldown(cmd);
               if (cd > (double)0.0F && (Long)this.cooldowns.getOrDefault(player.getUniqueId(), 0L) > now) {
                  return;
               }

               if (cd > (double)0.0F) {
                  this.cooldowns.put(player.getUniqueId(), now + (long)(cd * (double)1000.0F));
               }

               this.aimingAmmo.put(player.getUniqueId(), shots - 1);
               this.updateAmmoActionBar(player);
               this.performShoot(player, cmd);
            } else {
               player.playSound(player.getLocation(), "weapons.empty", 1.0F, 1.0F);
            }
         }
      }

   }

   private double fireCooldown(int var1) {
      return MainPm12Patch.fireCooldown(var1);
   }

   private boolean isAutomaticGunType(int var1) {
      return MainPm12Patch.isAutomaticGunType(var1);
   }

   private int getGunAmmo(Player player, ItemStack gun) {
      if (this.isAiming(player.getInventory().getItemInMainHand()) && this.isPistol(gun)) {
         Integer cachedAmmo = (Integer)this.aimingAmmo.get(player.getUniqueId());
         if (cachedAmmo != null) {
            return cachedAmmo;
         }
      }

      return !gun.hasItemMeta() ? 0 : (Integer)gun.getItemMeta().getPersistentDataContainer().getOrDefault(this.shotsKey, PersistentDataType.INTEGER, 0);
   }

   private void flushAimingAmmo(Player player) {
      Integer ammo = (Integer)this.aimingAmmo.remove(player.getUniqueId());
      ItemStack gun = player.getInventory().getItemInOffHand();
      if (ammo != null && this.isPistol(gun) && gun.hasItemMeta()) {
         ItemMeta meta = gun.getItemMeta();
         if ((Integer)meta.getPersistentDataContainer().getOrDefault(this.hasMagKey, PersistentDataType.INTEGER, 0) == 1) {
            meta.getPersistentDataContainer().set(this.shotsKey, PersistentDataType.INTEGER, ammo);
            gun.setItemMeta(meta);
         }

      }
   }

   private boolean hasLoadedRounds(Player player, ItemStack gun) {
      if (this.isPistol(gun) && gun.hasItemMeta()) {
         ItemMeta meta = gun.getItemMeta();
         int shots = this.getGunAmmo(player, gun);
         int hasMag = (Integer)meta.getPersistentDataContainer().getOrDefault(this.hasMagKey, PersistentDataType.INTEGER, 0);
         return hasMag == 1 && shots > 0;
      } else {
         return false;
      }
   }

   private void startAutomaticFire(Player var1) {
      MainPm12Patch.startAutomaticFire(this, var1);
   }

   private void cancelAutomaticFire(UUID playerId) {
      MainPm12Patch.cancelAutomaticFire(playerId);
      BukkitTask task = (BukkitTask)this.automaticFireTasks.remove(playerId);
      if (task != null) {
         task.cancel();
      }

   }

   private void performShoot(Player p, int cmd) {
      MainPm12Patch.breakHitGlass(this, p);
      p.swingMainHand();
      String sound = cmd == 2 ? "weapons.bullethigh" : (cmd != 17 && cmd != 5 && cmd != 9 && cmd != 25 ? "weapons.bulletlow" : "weapons.bulletmedium");
      p.playSound(p.getLocation(), sound, 0.8F, 1.0F);
      final Vector shotDirection = p.getEyeLocation().getDirection().normalize();
      final Location projectileStart = p.getEyeLocation().add(shotDirection.clone().multiply((double)0.5F));
      RayTraceResult hit = p.getWorld().rayTrace(projectileStart, shotDirection, (double)50.0F, FluidCollisionMode.NEVER, true, 0.2, (entity) -> entity != p && !(entity instanceof Item) && !(entity instanceof ItemDisplay));
      if (hit != null) {
         Entity var8 = hit.getHitEntity();
         if (var8 instanceof LivingEntity) {
            LivingEntity livingEntity = (LivingEntity)var8;
            this.damageShot(p, livingEntity, cmd);
         }
      }

      final double visibleDistance = hit == null ? (double)50.0F : projectileStart.toVector().distance(hit.getHitPosition());
      final int visibleTicks = Math.max(1, (int)Math.ceil(visibleDistance / (double)5.0F));
      int bulletModel = 91;
      String bulletName = "9mm";
      final ItemDisplay display = (ItemDisplay)p.getWorld().spawn(projectileStart, ItemDisplay.class);
      display.setItemStack(this.createBullet(bulletName, bulletModel, 1));
      display.setItemDisplayTransform(ItemDisplayTransform.GROUND);
      display.setDisplayWidth(2.0F);
      display.setDisplayHeight(2.0F);
      display.setViewRange(4.0F);
      display.setGravity(false);
      display.setInvulnerable(true);
      display.setPersistent(false);
      this.bulletDisplays.add(display);
      (new BukkitRunnable() {
         private int ticks;

         public void run() {
            if (display.isValid() && this.ticks < visibleTicks) {
               ++this.ticks;
               double distance = Math.min((double)this.ticks * (double)5.0F, visibleDistance);
               Location visualLocation = projectileStart.clone().add(shotDirection.clone().multiply(distance));
               display.teleport(visualLocation);
               Location facing = visualLocation.clone().setDirection(shotDirection);
               display.setRotation(facing.getYaw(), facing.getPitch());
            } else {
               Main.this.removeBulletDisplay(display);
               this.cancel();
            }
         }
      }).runTaskTimer(this, 0L, 1L);
      this.ejectCasing(p);
      this.applyAutomaticRecoil(p, cmd);
   }

   private void applyAutomaticRecoil(Player var1, int var2) {
      MainPm12Patch.applyRecoil(this, var1, var2);
   }

   private void ejectCasing(Player player) {
      Vector direction = player.getLocation().getDirection().normalize();
      Vector side = direction.clone().crossProduct(new Vector((double)0.0F, (double)1.0F, (double)0.0F)).normalize();
      Location location = player.getEyeLocation().add(side.clone().multiply((double)0.25F)).add(direction.clone().multiply(0.2)).add((double)0.0F, -0.2, (double)0.0F);
      final Item casing = player.getWorld().dropItem(location, this.createBullet("Bossolo vuoto", 555, 1));
      this.hideCasingItem(casing);
      casing.setVelocity(side.multiply(0.18).add(new Vector((double)0.0F, 0.13, (double)0.0F)));
      casing.setInvulnerable(true);
      casing.setPersistent(false);
      casing.setPickupDelay(100);
      this.casingItems.add(casing);
      (new BukkitRunnable() {
         private int ticks;
         private ItemDisplay landedDisplay;

         public void run() {
            Main.this.hideCasingItem(casing);
            if (!casing.isValid() && this.landedDisplay == null) {
               Main.this.casingItems.remove(casing);
               this.cancel();
            } else {
               if (this.landedDisplay == null) {
                  casing.isOnGround();
                  Location landedLocation = casing.getLocation().clone();
                  ItemStack casingStack = casing.getItemStack().clone();
                  World casingWorld = casing.getWorld();
                  Item var10000 = casing;
                  Set var4 = Main.this.casingItems;
                  Item var10001 = casing;
                  boolean var5 = false;
                  this.landedDisplay = (ItemDisplay)casingWorld.spawn(landedLocation, ItemDisplay.class);
                  this.landedDisplay.setItemStack(casingStack);
                  this.landedDisplay.setItemDisplayTransform(ItemDisplayTransform.GROUND);
                  this.landedDisplay.setTransformation(new Transformation(new Vector3f(0.0F, 0.0F, 0.0F), new Quaternionf(), new Vector3f(0.5F, 0.5F, 0.5F), new Quaternionf()));
                  this.landedDisplay.setGravity(false);
                  this.landedDisplay.setInvulnerable(true);
                  this.landedDisplay.setPersistent(false);
                  this.landedDisplay.setViewRange(4.0F);
                  Main.this.casingDisplays.add(this.landedDisplay);
               }

               this.landedDisplay.teleport(casing.getLocation());
               this.landedDisplay.setTransformation(new Transformation(new Vector3f(0.0F, 0.0F, 0.0F), (new Quaternionf()).rotateZ((float)Math.min(this.ticks, 10) * 0.45F), new Vector3f(0.5F, 0.5F, 0.5F), new Quaternionf()));
               if (++this.ticks >= 30) {
                  if (casing.isValid()) {
                     casing.remove();
                  }

                  Main.this.casingItems.remove(casing);
                  if (this.landedDisplay != null) {
                     Main.this.casingDisplays.remove(this.landedDisplay);
                     this.landedDisplay.remove();
                  }

                  this.cancel();
               }

            }
         }
      }).runTaskTimer(this, 1L, 1L);
   }

   @EventHandler
   public void onDamage(EntityDamageByEntityEvent event) {
      Entity var3 = event.getDamager();
      if (var3 instanceof Player player) {
         if (this.projectileDamage.contains(player.getUniqueId())) {
            return;
         }

         ItemStack mainHand = player.getInventory().getItemInMainHand();
         ItemStack offHand = player.getInventory().getItemInOffHand();
         boolean aiming = this.isAiming(mainHand);
         if (this.isPistol(mainHand) || aiming || this.isPistol(offHand)) {
            event.setCancelled(true);
            if (!(event.getEntity() instanceof Player) || aiming) {
               MainPm12Patch.handleCloseRangeFire(this, player);
            }

            return;
         }
      }

   }

   private void damageShot(Player shooter, LivingEntity target, int gunType) {
      if (!MainPm12Patch.overrideDamage(this, shooter, target, gunType)) {
         double damage;
         if (target instanceof Animals) {
            damage = this.damageForHits(target, 2);
         } else if (gunType == 2) {
            ItemStack chestplate = target.getEquipment() == null ? null : target.getEquipment().getChestplate();
            double desiredDamage = chestplate != null && chestplate.getType() == Material.DIAMOND_CHESTPLATE ? Math.max((double)0.0F, target.getHealth() - (double)2.0F) : target.getHealth();
            damage = this.damageForEffectiveDamage(target, desiredDamage);
         } else if (gunType == 18) {
            damage = this.damageForHits(target, 6);
         } else if (gunType == 6) {
            ItemStack chestplate = target.getEquipment() == null ? null : target.getEquipment().getChestplate();
            int hitsToKill = chestplate != null && chestplate.getType() == Material.DIAMOND_CHESTPLATE ? 8 : 4;
            damage = this.damageForHits(target, hitsToKill);
         } else {
            double var10000;
            switch (gunType) {
               case 2 -> var10000 = (double)14.0F;
               case 5 -> var10000 = (double)5.5F;
               case 8 -> var10000 = (double)5.0F;
               case 9 -> var10000 = (double)6.0F;
               case 17 -> var10000 = (double)4.5F;
               case 24 -> var10000 = (double)8.0F;
               default -> var10000 = (double)8.0F;
            }

            damage = var10000;
         }

         UUID shooterId = shooter.getUniqueId();
         this.projectileDamage.add(shooterId);

         try {
            target.damage(damage, shooter);
         } finally {
            this.projectileDamage.remove(shooterId);
         }

      }
   }

   private double damageForHits(LivingEntity target, int hitsToKill) {
      double maxHealth = target.getAttribute(Attribute.GENERIC_MAX_HEALTH).getValue();
      return this.damageForEffectiveDamage(target, maxHealth / (double)hitsToKill);
   }

   private double damageForEffectiveDamage(LivingEntity target, double desiredDamage) {
      double armor = target.getAttribute(Attribute.GENERIC_ARMOR) == null ? (double)0.0F : target.getAttribute(Attribute.GENERIC_ARMOR).getValue();
      double toughness = target.getAttribute(Attribute.GENERIC_ARMOR_TOUGHNESS) == null ? (double)0.0F : target.getAttribute(Attribute.GENERIC_ARMOR_TOUGHNESS).getValue();
      double low = desiredDamage;

      double high;
      for(high = desiredDamage; this.damageAfterArmor(high, armor, toughness) < desiredDamage; high *= (double)2.0F) {
      }

      for(int i = 0; i < 32; ++i) {
         double mid = (low + high) / (double)2.0F;
         if (this.damageAfterArmor(mid, armor, toughness) < desiredDamage) {
            low = mid;
         } else {
            high = mid;
         }
      }

      return high;
   }

   private double damageAfterArmor(double damage, double armor, double toughness) {
      double reduction = Math.min((double)20.0F, Math.max(armor / (double)5.0F, armor - damage / ((double)2.0F + toughness / (double)4.0F)));
      return damage * ((double)1.0F - reduction / (double)25.0F);
   }

   private boolean hasMagazine(ItemStack gun) {
      if (this.isPistol(gun) && gun.hasItemMeta()) {
         return (Integer)gun.getItemMeta().getPersistentDataContainer().getOrDefault(this.hasMagKey, PersistentDataType.INTEGER, 0) == 1;
      } else {
         return false;
      }
   }

   @EventHandler
   public void onAim(PlayerToggleSneakEvent event) {
      Player player = event.getPlayer();
      ItemStack main = player.getInventory().getItemInMainHand();
      if (event.isSneaking() && this.isPistol(main)) {
         this.aimingAmmo.put(player.getUniqueId(), this.getGunAmmo(player, main));
         ItemStack off = player.getInventory().getItemInOffHand();
         if (off != null && off.getType() != Material.AIR) {
            player.getInventory().addItem(new ItemStack[]{off.clone()});
         }

         player.getInventory().setItemInOffHand(main.clone());
         player.getInventory().setItemInMainHand(this.createAimItem());
         player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 999999, 3, false, false, false));
      } else if (!event.isSneaking()) {
         this.cancelAutomaticFire(player.getUniqueId());
         if (this.isAiming(main)) {
            this.resetAimState(player);
         }
      }

      this.updateAmmoActionBar(player);
   }

   @EventHandler
   public void onItemHeld(PlayerItemHeldEvent event) {
      Player player = event.getPlayer();
      this.cancelAutomaticFire(player.getUniqueId());
      ItemStack offHand = player.getInventory().getItemInOffHand();
      if (this.isAiming(player.getInventory().getItemInMainHand()) || this.isPistol(offHand)) {
         this.resetAimState(player);
      }

      Bukkit.getScheduler().runTask(this, () -> this.updateAmmoActionBar(player));
   }

   private void resetAimState(Player player) {
      this.flushAimingAmmo(player);
      ItemStack off = player.getInventory().getItemInOffHand();
      if (this.isPistol(off)) {
         player.getInventory().setItemInMainHand(off.clone());
         player.getInventory().setItemInOffHand((ItemStack)null);
      } else if (this.isAiming(player.getInventory().getItemInMainHand())) {
         player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
      }

      player.removePotionEffect(PotionEffectType.SLOWNESS);
   }

   private void loadMagProgressively(Player player) {
      this.startMagazineProgress(player, false);
   }

   private void unloadMagProgressively(Player player) {
      this.startMagazineProgress(player, true);
   }

   private void startMagazineProgress(final Player player, final boolean unloading) {
      final UUID playerId = player.getUniqueId();
      BukkitTask activeTask = (BukkitTask)this.magazineTasks.get(playerId);
      if (activeTask != null && !activeTask.isCancelled()) {
         Boolean activeMode = (Boolean)this.magazineTaskModes.get(playerId);
         if (activeMode != null && activeMode == unloading) {
            return;
         }

         activeTask.cancel();
      }

      BukkitRunnable task = new BukkitRunnable() {
         public void run() {
            ItemStack item = player.getInventory().getItemInMainHand();
            if (!Main.this.isMag(item)) {
               Main.this.finishMagazineProgress(playerId, this);
            } else {
               ItemMeta meta = item.getItemMeta();
               int current = (Integer)meta.getPersistentDataContainer().getOrDefault(Main.this.shotsKey, PersistentDataType.INTEGER, 0);
               String name = Main.this.getDisplayName(item);
               int bCmd = name.contains("M4") ? 94 : (name.contains("Barrett") ? 92 : 91);
               int max = Main.this.magazineCapacity(name);
               if (unloading) {
                  if (current > 0) {
                     meta.getPersistentDataContainer().set(Main.this.shotsKey, PersistentDataType.INTEGER, current - 1);
                     item.setItemMeta(meta);
                     Main.this.updateMagLore(item, current - 1, max);
                     Main.this.updateAmmoActionBar(player);
                     String bulletName = bCmd == 92 ? "Colpo .50" : (bCmd == 94 ? "Colpo M4" : "9mm");
                     player.getInventory().addItem(new ItemStack[]{Main.this.createBullet(bulletName, bCmd, 1)});
                     player.playSound(player.getLocation(), "weapons.reloadbullet", 1.0F, 1.0F);
                  } else {
                     Main.this.finishMagazineProgress(playerId, this);
                  }
               } else if (current < max && Main.this.consumeBullet(player, bCmd)) {
                  meta.getPersistentDataContainer().set(Main.this.shotsKey, PersistentDataType.INTEGER, current + 1);
                  item.setItemMeta(meta);
                  Main.this.updateMagLore(item, current + 1, max);
                  Main.this.updateAmmoActionBar(player);
                  player.playSound(player.getLocation(), "weapons.reloadbullet", 1.0F, 1.0F);
               } else {
                  Main.this.finishMagazineProgress(playerId, this);
               }

            }
         }
      };
      BukkitTask taskHandle = task.runTaskTimer(this, 4L, 4L);
      this.magazineTasks.put(playerId, taskHandle);
      this.magazineTaskModes.put(playerId, unloading);
   }

   private boolean shouldUnloadMagazine(Player player, ItemStack magazine) {
      UUID playerId = player.getUniqueId();
      BukkitTask activeTask = (BukkitTask)this.magazineTasks.get(playerId);
      ItemMeta meta = magazine.getItemMeta();
      int current = (Integer)meta.getPersistentDataContainer().getOrDefault(this.shotsKey, PersistentDataType.INTEGER, 0);
      String name = this.getDisplayName(magazine);
      int capacity = this.magazineCapacity(name);
      int bulletModel = name.contains("M4") ? 94 : (name.contains("Barrett") ? 92 : 91);
      boolean hasReserveAmmo = this.hasBullet(player, bulletModel);
      if (current < capacity && hasReserveAmmo) {
         return false;
      } else {
         if (activeTask != null && !activeTask.isCancelled()) {
            Boolean activeMode = (Boolean)this.magazineTaskModes.get(playerId);
            if (activeMode != null && activeMode) {
               return true;
            }
         }

         return current > 0;
      }
   }

   private void finishMagazineProgress(UUID playerId, BukkitRunnable task) {
      BukkitTask activeTask = (BukkitTask)this.magazineTasks.get(playerId);
      if (activeTask != null && activeTask.getTaskId() == task.getTaskId()) {
         this.magazineTasks.remove(playerId);
         this.magazineTaskModes.remove(playerId);
      }

      task.cancel();
   }

   private void cancelMagazineProgress(UUID playerId) {
      BukkitTask task = (BukkitTask)this.magazineTasks.remove(playerId);
      this.magazineTaskModes.remove(playerId);
      if (task != null) {
         task.cancel();
      }

   }

   private boolean isPistol(ItemStack i) {
      if (i != null && i.getType() == Material.CROSSBOW && i.hasItemMeta()) {
         return this.getGunType(i) != 0;
      } else {
         return false;
      }
   }

   private boolean isAiming(ItemStack i) {
      if (i != null && i.getType() == Material.CROSSBOW && i.hasItemMeta()) {
         ItemMeta meta = i.getItemMeta();
         return (Integer)meta.getPersistentDataContainer().getOrDefault(this.aimingKey, PersistentDataType.INTEGER, 0) == 1 || this.getDisplayName(i).equals("Mirino");
      } else {
         return false;
      }
   }

   private int getGunType(ItemStack item) {
      if (item != null && item.getType() == Material.CROSSBOW && item.hasItemMeta()) {
         ItemMeta meta = item.getItemMeta();
         int type = (Integer)meta.getPersistentDataContainer().getOrDefault(this.gunTypeKey, PersistentDataType.INTEGER, 0);
         if (type != 0) {
            return type;
         } else {
            if (meta.hasCustomModelData()) {
               int model = meta.getCustomModelData();
               if (this.isKnownGunType(model)) {
                  meta.getPersistentDataContainer().set(this.gunTypeKey, PersistentDataType.INTEGER, model);
                  item.setItemMeta(meta);
                  return model;
               }
            }

            return 0;
         }
      } else {
         return 0;
      }
   }

   private boolean isKnownGunType(int var1) {
      return MainPm12Patch.isKnownGunType(this, var1);
   }

   private void removeBulletDisplay(ItemDisplay display) {
      this.bulletDisplays.remove(display);
      if (display.isValid()) {
         display.remove();
      }

   }

   private boolean isMag(ItemStack var1) {
      return var1 != null && var1.getType() == Material.STICK && var1.hasItemMeta() && var1.getItemMeta().getCustomModelData() >= 394 && var1.getItemMeta().getCustomModelData() <= 396;
   }

   private String getDisplayName(ItemStack i) {
      return i != null && i.hasItemMeta() && i.getItemMeta().displayName() != null ? PlainTextComponentSerializer.plainText().serialize(i.getItemMeta().displayName()) : "";
   }

   private ItemStack createGun(String name, int cmd) {
      ItemStack i = new ItemStack(Material.CROSSBOW);
      ItemMeta m = i.getItemMeta();
      m.displayName(Component.text(name, NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
      m.setCustomModelData(cmd);
      m.getPersistentDataContainer().set(this.gunTypeKey, PersistentDataType.INTEGER, cmd);
      i.setItemMeta(m);
      this.updateGunLore(i);
      return i;
   }

   private ItemStack createAimItem() {
      ItemStack i = new ItemStack(Material.CROSSBOW);
      ItemMeta m = i.getItemMeta();
      m.displayName(Component.text("Mirino", NamedTextColor.GRAY));
      m.setCustomModelData(100);
      m.getPersistentDataContainer().set(this.aimingKey, PersistentDataType.INTEGER, 1);
      i.setItemMeta(m);
      return i;
   }

   private ItemStack createMag(String name, int ammo, int max, int cmd) {
      ItemStack i = new ItemStack(Material.STICK);
      ItemMeta m = i.getItemMeta();
      m.displayName(((TextComponent)Component.text(name, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true)).decoration(TextDecoration.ITALIC, false));
      m.setCustomModelData(cmd);
      m.getPersistentDataContainer().set(this.shotsKey, PersistentDataType.INTEGER, ammo);
      i.setItemMeta(m);
      this.updateMagLore(i, ammo, max);
      return i;
   }

   private void updateGunLore(ItemStack i) {
      ItemMeta m = i.getItemMeta();
      m.lore(new ArrayList());
      i.setItemMeta(m);
   }

   private void updateAmmoActionBar(Player player) {
      ItemStack held = player.getInventory().getItemInMainHand();
      if (this.isAiming(held)) {
         held = player.getInventory().getItemInOffHand();
      }

      if (this.isMag(held)) {
         ItemMeta meta = held.getItemMeta();
         int ammo = (Integer)meta.getPersistentDataContainer().getOrDefault(this.shotsKey, PersistentDataType.INTEGER, 0);
         player.sendActionBar(this.magazineStatus(held, ammo));
      } else if (!this.isPistol(held)) {
         player.sendActionBar(Component.empty());
      } else {
         ItemMeta meta = held.getItemMeta();
         if (meta != null) {
            player.sendActionBar(this.magazineStatus(meta, this.getGunAmmo(player, held)));
         }
      }
   }

   private Component magazineStatus(ItemStack magazine, int ammo) {
      return this.magazinePanel().append(Component.text("Caricatore » ", NamedTextColor.GRAY).font(DEFAULT_FONT)).append(Component.text(ammo + "/" + this.magazineCapacity(this.getDisplayName(magazine)), NamedTextColor.WHITE).font(DEFAULT_FONT));
   }

   private Component magazineStatus(ItemMeta meta, int ammo) {
      int hasMag = (Integer)meta.getPersistentDataContainer().getOrDefault(this.hasMagKey, PersistentDataType.INTEGER, 0);
      if (hasMag == 0) {
         return this.magazinePanel().append(Component.text("Caricatore » ", NamedTextColor.GRAY).font(DEFAULT_FONT)).append(Component.text("Scarico", NamedTextColor.WHITE).font(DEFAULT_FONT));
      } else {
         String magName = (String)meta.getPersistentDataContainer().get(this.magTypeKey, PersistentDataType.STRING);
         return this.magazinePanel().append(Component.text("Caricatore » ", NamedTextColor.GRAY).font(DEFAULT_FONT)).append(Component.text(ammo + "/" + this.magazineCapacity(magName), NamedTextColor.WHITE).font(DEFAULT_FONT));
      }
   }

   private Component magazinePanel() {
      return Component.text("\ue900\ue901", NamedTextColor.WHITE).font(MAGAZINE_FONT).decoration(TextDecoration.ITALIC, false);
   }

   private int magazineCapacity(String var1) {
      return MainPm12Patch.magazineCapacity(this, var1);
   }

   private void updateMagLore(ItemStack i, int ammo, int max) {
      ItemMeta m = i.getItemMeta();
      List<Component> lore = new ArrayList();
      lore.add(this.magazinePanel().append(Component.text("Caricatore » ", NamedTextColor.GRAY).font(DEFAULT_FONT)).append(Component.text(ammo + "/" + (max > 0 ? max : this.magazineCapacity(this.getDisplayName(i))), NamedTextColor.WHITE).font(DEFAULT_FONT)).decoration(TextDecoration.ITALIC, false));
      m.lore(lore);
      i.setItemMeta(m);
   }

   private ItemStack createBullet(String name, int cmd, int amount) {
      ItemStack i = new ItemStack(Material.STICK, amount);
      ItemMeta m = i.getItemMeta();
      m.displayName(Component.text(name, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
      m.setCustomModelData(cmd);
      i.setItemMeta(m);
      return i;
   }

   private boolean consumeBullet(Player p, int cmd) {
      for(ItemStack is : p.getInventory().getContents()) {
         if (is != null && is.getType() == Material.STICK && is.hasItemMeta() && is.getItemMeta().getCustomModelData() == cmd) {
            is.setAmount(is.getAmount() - 1);
            return true;
         }
      }

      return false;
   }

   private boolean hasBullet(Player player, int cmd) {
      for(ItemStack item : player.getInventory().getContents()) {
         if (item != null && item.getType() == Material.STICK && item.hasItemMeta() && item.getItemMeta().hasCustomModelData() && item.getItemMeta().getCustomModelData() == cmd && item.getAmount() > 0) {
            return true;
         }
      }

      return false;
   }

   @EventHandler
   public void onInvClick(InventoryClickEvent e) {
      HumanEntity rawSlot = e.getWhoClicked();
      if (rawSlot instanceof Player player) {
         if (this.isAmmoMenu(e.getView())) {
            e.setCancelled(true);
            int rawSlot = e.getRawSlot();
            if (rawSlot >= 0 && rawSlot < e.getInventory().getSize()) {
               ItemStack selected = e.getCurrentItem();
               if (selected != null && selected.getType() != Material.GRAY_STAINED_GLASS_PANE) {
                  HashMap<Integer, ItemStack> leftovers = player.getInventory().addItem(new ItemStack[]{selected.clone()});
                  leftovers.values().forEach((item) -> player.getWorld().dropItemNaturally(player.getLocation(), item));
               }
            }

            return;
         }
      }

      rawSlot = e.getWhoClicked();
      if (rawSlot instanceof Player player) {
         if (this.isGapMenu(e.getView())) {
            e.setCancelled(true);
            if (e.getRawSlot() == 2 || e.getRawSlot() == 6) {
               ItemStack selected = e.getCurrentItem();
               if (selected != null && (selected.getType() == Material.GOLDEN_CHESTPLATE || selected.getType() == Material.DIAMOND_CHESTPLATE)) {
                  String displayName = selected.getType() == Material.DIAMOND_CHESTPLATE ? "Giubbotto antiproiettile pesante" : "Giubbotto antiproiettile leggero";
                  HashMap<Integer, ItemStack> leftovers = player.getInventory().addItem(new ItemStack[]{selected.clone()});
                  leftovers.values().forEach((item) -> player.getWorld().dropItemNaturally(player.getLocation(), item));
                  player.closeInventory();
                  player.sendMessage(Component.text("Hai ricevuto il " + displayName + ".", NamedTextColor.GREEN));
               }
            }

            return;
         }
      }

      rawSlot = e.getWhoClicked();
      if (rawSlot instanceof Player player) {
         if (e.getClickedInventory() != null && e.getClick() == ClickType.SHIFT_LEFT && this.isBalaclava(e.getCurrentItem()) && (e.getClickedInventory() != player.getInventory() || e.getSlot() != 39)) {
            Inventory sourceInventory = e.getClickedInventory();
            int sourceSlot = e.getSlot();
            e.setCancelled(true);
            Bukkit.getScheduler().runTask(this, () -> {
               if (player.isOnline()) {
                  this.equipBalaclava(player, sourceInventory, sourceSlot);
               }

            });
            return;
         }
      }

      rawSlot = e.getWhoClicked();
      if (rawSlot instanceof Player player) {
         Bukkit.getScheduler().runTask(this, () -> this.updateBalaclavaState(player));
      }

      if (e.getRawSlot() != 45 || !this.isPistol(e.getCursor()) && !this.isPistol(e.getCurrentItem())) {
         if ((e.getClick() == ClickType.SHIFT_LEFT || e.getClick() == ClickType.SHIFT_RIGHT) && this.isPistol(e.getCurrentItem())) {
            e.setCancelled(true);
         } else if (e.getView().title() != null) {
            String title = PlainTextComponentSerializer.plainText().serialize(e.getView().title());
            if (title.equals("Arsenale Armi")) {
               e.setCancelled(true);
               if (e.getRawSlot() < e.getInventory().getSize() && e.getCurrentItem() != null && e.getCurrentItem().getType() != Material.GRAY_STAINED_GLASS_PANE) {
                  e.getWhoClicked().getInventory().addItem(new ItemStack[]{e.getCurrentItem().clone()});
               }
            }
         }
      } else {
         e.setCancelled(true);
      }

   }

   @EventHandler
   public void onInventoryDrag(InventoryDragEvent event) {
      if (this.isGapMenu(event.getView()) || this.isAmmoMenu(event.getView())) {
         event.setCancelled(true);
      }

   }

   @EventHandler
   public void onSwap(PlayerSwapHandItemsEvent e) {
      if (this.isPistol(e.getMainHandItem()) || this.isPistol(e.getOffHandItem())) {
         e.setCancelled(true);
      }

      Bukkit.getScheduler().runTask(this, () -> this.updateAmmoActionBar(e.getPlayer()));
   }

   @EventHandler
   public void onDrop(PlayerDropItemEvent e) {
      if (this.isPistol(e.getItemDrop().getItemStack()) || this.isAiming(e.getItemDrop().getItemStack())) {
         e.setCancelled(true);
      }

      Bukkit.getScheduler().runTask(this, () -> this.updateAmmoActionBar(e.getPlayer()));
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      UUID playerId = e.getPlayer().getUniqueId();
      this.cancelAutomaticFire(playerId);
      this.cancelMagazineProgress(playerId);
      this.jumpLockedUntil.remove(playerId);
      this.resetAimState(e.getPlayer());
   }

   @EventHandler
   public void onDeath(PlayerDeathEvent event) {
      this.cancelAutomaticFire(event.getEntity().getUniqueId());
      this.flushAimingAmmo(event.getEntity());
      this.jumpLockedUntil.remove(event.getEntity().getUniqueId());
   }

   public void hideCasingItem(Item var1) {
      Bukkit.getOnlinePlayers().forEach(new Main$5(this, var1));
   }
}
