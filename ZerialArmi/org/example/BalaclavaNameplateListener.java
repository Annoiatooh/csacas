package org.example;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.scoreboard.Team.Option;
import org.bukkit.scoreboard.Team.OptionStatus;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

final class BalaclavaNameplateListener implements Listener {
   private final Plugin plugin;
   private final AdditionalItemFactory items;
   private final Map<UUID, TextDisplay> nameplates = new ConcurrentHashMap();
   private final Map<UUID, Map<Scoreboard, String>> previousTeams = new HashMap();
   private final Map<UUID, Component> previousDisplayNames = new HashMap();
   private final Map<UUID, String> maskedNames = new HashMap();
   private final BukkitTask syncTask;
   private boolean tabApiWarningLogged;

   BalaclavaNameplateListener(Plugin plugin, AdditionalItemFactory items) {
      this.plugin = plugin;
      this.items = items;
      this.syncTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateOnlinePlayers, 1L, 10L);
   }

   void shutdown() {
      this.syncTask.cancel();
      this.nameplates.values().forEach(Entity::remove);
      this.nameplates.clear();

      for(UUID playerId : new HashSet(this.previousTeams.keySet())) {
         this.restoreNameTag(playerId);
      }

   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void onInventoryClick(InventoryClickEvent event) {
      HumanEntity var3 = event.getWhoClicked();
      if (var3 instanceof Player player) {
         Bukkit.getScheduler().runTask(this.plugin, () -> this.updatePlayer(player));
      }

   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void onInventoryDrag(InventoryDragEvent event) {
      HumanEntity var3 = event.getWhoClicked();
      if (var3 instanceof Player player) {
         Bukkit.getScheduler().runTask(this.plugin, () -> this.updatePlayer(player));
      }

   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onJoin(PlayerJoinEvent event) {
      Bukkit.getScheduler().runTask(this.plugin, () -> this.updatePlayer(event.getPlayer()));
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void onQuit(PlayerQuitEvent event) {
      this.removeNameplate(event.getPlayer().getUniqueId());
   }

   private void updateOnlinePlayers() {
      for(Player player : Bukkit.getOnlinePlayers()) {
         this.updatePlayer(player);
      }

   }

   private void updatePlayer(Player player) {
      UUID playerId = player.getUniqueId();
      ItemStack helmet = player.getInventory().getHelmet();
      if (this.items.isType(helmet, "passamontagna")) {
         this.hideNameTag(player);
         TextDisplay display = (TextDisplay)this.nameplates.get(playerId);
         if (display == null || !display.isValid() || !player.getPassengers().contains(display)) {
            this.removeNameplate(playerId);
            display = (TextDisplay)player.getWorld().spawn(player.getLocation(), TextDisplay.class, (entity) -> {
               entity.text(Component.text("Anonimo", NamedTextColor.WHITE));
               entity.setBillboard(Billboard.CENTER);
               entity.setPersistent(false);
               entity.setTransformation(new Transformation(new Vector3f(0.0F, 0.4F, 0.0F), new AxisAngle4f(), new Vector3f(1.0F, 1.0F, 1.0F), new AxisAngle4f()));
            });
            player.addPassenger(display);
            player.hideEntity(this.plugin, display);
            this.nameplates.put(playerId, display);
         }
      } else {
         this.removeNameplate(playerId);
         this.restoreNameTag(playerId);
      }

   }

   private void hideNameTag(Player player) {
      UUID playerId = player.getUniqueId();
      this.maskedNames.put(playerId, player.getName());
      Map<Scoreboard, String> original = (Map)this.previousTeams.computeIfAbsent(playerId, (ignored) -> new HashMap());
      Set<Scoreboard> scoreboards = new HashSet();
      scoreboards.add(Bukkit.getScoreboardManager().getMainScoreboard());

      for(Player viewer : Bukkit.getOnlinePlayers()) {
         scoreboards.add(viewer.getScoreboard());
      }

      for(Scoreboard scoreboard : scoreboards) {
         Team anonymous = scoreboard.getTeam("armiatl_anon");
         if (anonymous == null) {
            anonymous = scoreboard.registerNewTeam("armiatl_anon");
         }

         anonymous.setOption(Option.NAME_TAG_VISIBILITY, OptionStatus.NEVER);
         Team current = scoreboard.getEntryTeam(player.getName());
         if (current != anonymous) {
            if (!original.containsKey(scoreboard)) {
               original.put(scoreboard, current == null ? null : current.getName());
            }

            if (current != null) {
               current.removeEntry(player.getName());
            }

            anonymous.addEntry(player.getName());
         }
      }

      this.previousDisplayNames.putIfAbsent(playerId, player.displayName());
      player.displayName(Component.text("Anonimo", NamedTextColor.WHITE));
      this.setTabNameTagVisibility(player, false);
   }

   private void restoreNameTag(UUID playerId) {
      Map<Scoreboard, String> original = (Map)this.previousTeams.remove(playerId);
      Player player = Bukkit.getPlayer(playerId);
      String playerName = player == null ? (String)this.maskedNames.remove(playerId) : player.getName();
      if (playerName != null) {
         this.maskedNames.remove(playerId);
         Component previousDisplayName = (Component)this.previousDisplayNames.remove(playerId);
         if (player != null) {
            if (previousDisplayName != null) {
               player.displayName(previousDisplayName);
            }

            this.setTabNameTagVisibility(player, true);
         }

         Set<Scoreboard> scoreboards = new HashSet();
         scoreboards.add(Bukkit.getScoreboardManager().getMainScoreboard());

         for(Player viewer : Bukkit.getOnlinePlayers()) {
            scoreboards.add(viewer.getScoreboard());
         }

         if (original != null) {
            scoreboards.addAll(original.keySet());
         }

         for(Scoreboard scoreboard : scoreboards) {
            Team anonymous = scoreboard.getTeam("armiatl_anon");
            if (anonymous != null) {
               anonymous.removeEntry(playerName);
            }

            String previousTeamName = original == null ? null : (String)original.get(scoreboard);
            Team previous = previousTeamName != null && !previousTeamName.equals("armiatl_anon") ? scoreboard.getTeam(previousTeamName) : null;
            if (previous != null) {
               previous.addEntry(playerName);
            }
         }

      }
   }

   private void setTabNameTagVisibility(Player player, boolean visible) {
      Plugin tabPlugin = Bukkit.getPluginManager().getPlugin("TAB");
      if (tabPlugin != null && tabPlugin.isEnabled()) {
         try {
            ClassLoader classLoader = tabPlugin.getClass().getClassLoader();
            Class<?> tabApiClass = classLoader.loadClass("me.neznamy.tab.api.TabAPI");
            Object tabApi = tabApiClass.getMethod("getInstance").invoke((Object)null);
            Object tabPlayer = this.getTabPlayer(tabApiClass, tabApi, player);
            if (tabPlayer == null) {
               throw new ReflectiveOperationException("TAB did not return a player for " + player.getName());
            }

            Object nameTagManager = tabApiClass.getMethod("getNameTagManager").invoke(tabApi);
            Class<?> managerClass = classLoader.loadClass("me.neznamy.tab.api.nametag.NameTagManager");
            Class<?> tabPlayerClass = classLoader.loadClass("me.neznamy.tab.api.TabPlayer");
            String methodName = visible ? "showNameTag" : "hideNameTag";
            Method method = managerClass.getMethod(methodName, tabPlayerClass);
            method.invoke(nameTagManager, tabPlayer);
         } catch (LinkageError | ReflectiveOperationException exception) {
            if (!this.tabApiWarningLogged) {
               this.plugin.getLogger().log(Level.WARNING, "Unable to update nametag visibility through TAB.", exception);
               this.tabApiWarningLogged = true;
            }
         }

      }
   }

   private Object getTabPlayer(Class<?> tabApiClass, Object tabApi, Player player) throws ReflectiveOperationException {
      Class<?>[] parameterTypes = new Class[]{UUID.class, Player.class, String.class};
      Object[] identifiers = new Object[]{player.getUniqueId(), player, player.getName()};

      for(int i = 0; i < parameterTypes.length; ++i) {
         try {
            Object tabPlayer = tabApiClass.getMethod("getPlayer", parameterTypes[i]).invoke(tabApi, identifiers[i]);
            if (tabPlayer != null) {
               return tabPlayer;
            }
         } catch (NoSuchMethodException var8) {
         }
      }

      return null;
   }

   private void removeNameplate(UUID playerId) {
      TextDisplay display = (TextDisplay)this.nameplates.remove(playerId);
      if (display != null) {
         display.remove();
      }

   }
}
