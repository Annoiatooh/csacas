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
   private final double BARRETT_COOLDOWN = 1.5D;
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
   }

   public void onDisable() {
      for(Player player : Bukkit.getOnlinePlayers()) {
         this.flushAimingAmmo(player);
         this.setAnonymousState(player, false);
      }
      for(ItemDisplay display : this.bulletDisplays) display.remove();
      this.bulletDisplays.clear();
      for(ItemDisplay display : this.casingDisplays) display.remove();
      this.casingDisplays.clear();
      for(Item casing : this.casingItems) casing.remove();
      this.casingItems.clear();
      for(BukkitTask task : this.magazineTasks.values()) task.cancel();
      this.magazineTasks.clear();
      this.magazineTaskModes.clear();
      for(BukkitTask task : this.automaticFireTasks.values()) task.cancel();
      this.automaticFireTasks.clear();
   }

   // Rest of the plugin implementation must remain below this declaration.
}
