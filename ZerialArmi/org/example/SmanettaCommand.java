package org.example;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.EntityEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.ItemDisplay.ItemDisplayTransform;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

final class SmanettaCommand implements CommandExecutor {
   private static final String PERM_FDO = "fdo.smanetta";
   private static final long REQUEST_TICKS = 300L;
   private static final double MAX_RANGE = (double)15.0F;
   private static final double MAX_RANGE_SQUARED = (double)225.0F;
   private final Plugin plugin;
   private final AdditionalItemFactory items;
   private final Map<UUID, BukkitTask> requests = new HashMap();
   private final Map<UUID, Location> activeRequestLocations = new HashMap();
   private final Map<UUID, TextDisplay> requestDisplays = new HashMap();
   private final Map<UUID, TextDisplay> abbattibileDisplays = new HashMap();
   private final Set<ItemDisplay> totemDisplays = new HashSet();

   SmanettaCommand(Plugin plugin, AdditionalItemFactory items) {
      this.plugin = plugin;
      this.items = items;
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!(sender instanceof Player requester)) {
         sender.sendMessage("Solo i giocatori possono usare questo comando.");
         return true;
      } else {
         boolean operator = requester.isOp();
         if (UtilityItemsListener.isRestrained(requester)) {
            this.error(requester, "Chi è ammanettato non può avviare lo smanetta.");
            return true;
         } else if (!this.hasFirearm(requester)) {
            this.error(requester, "Devi avere un arma in mano per iniziare uno smanetta");
            return true;
         } else if (!operator && requester.hasPermission("fdo.smanetta")) {
            this.error(requester, "Gli fdo non possono richiedere lo smanetta.");
            return true;
         } else if (!operator && UtilityItemsListener.hasRestrainedBy(requester.getUniqueId())) {
            this.error(requester, "Chi ha ammanettato non può richiedere lo smanetta.");
            return true;
         } else {
            Player restrained = null;
            Player officer = null;
            if (args.length > 0) {
               restrained = Bukkit.getPlayerExact(args[0]);
               if (restrained == null) {
                  this.error(requester, "Giocatore non trovato.");
                  return true;
               }

               if (!"manette".equals(UtilityItemsListener.restraintType(restrained)) || !UtilityItemsListener.isRestrained(restrained)) {
                  this.error(requester, restrained.getName() + " non è ammanettato.");
                  return true;
               }

               UUID officerId = UtilityItemsListener.restrainedBy(restrained);
               officer = officerId == null ? null : Bukkit.getPlayer(officerId);
               if (officer == null) {
                  this.error(requester, "L'fdo che lo ha ammanettato non è online.");
                  return true;
               }
            } else {
               double nearestDistance = Double.MAX_VALUE;

               for(Player candidate : Bukkit.getOnlinePlayers()) {
                  if (UtilityItemsListener.isRestrained(candidate) && "manette".equals(UtilityItemsListener.restraintType(candidate))) {
                     UUID officerId = UtilityItemsListener.restrainedBy(candidate);
                     Player candidateOfficer = officerId == null ? null : Bukkit.getPlayer(officerId);
                     if (candidateOfficer != null && candidateOfficer.getWorld().equals(requester.getWorld())) {
                        double distance = candidateOfficer.getLocation().distance(requester.getLocation());
                        if ((operator || !(distance > (double)15.0F)) && !(distance >= nearestDistance)) {
                           restrained = candidate;
                           officer = candidateOfficer;
                           nearestDistance = distance;
                        }
                     }
                  }
               }

               if (restrained == null) {
                  this.error(requester, "Non c'è nessun player vicino ammanettato");
                  return true;
               }
            }

            if (operator || officer.getWorld().equals(requester.getWorld()) && !(officer.getLocation().distance(requester.getLocation()) > (double)15.0F)) {
               if (this.requests.containsKey(restrained.getUniqueId())) {
                  this.error(requester, "Una richiesta di smanetta è già in corso.");
                  return true;
               } else {
                  this.startRequest(requester, restrained, officer);
                  return true;
               }
            } else {
               this.error(requester, "L'fdo è troppo lontano (massimo 15 blocchi).");
               return true;
            }
         }
      }
   }

   void shutdown() {
      this.requests.values().forEach(BukkitTask::cancel);
      this.requests.clear();
      this.activeRequestLocations.clear();
      this.requestDisplays.values().forEach(Entity::remove);
      this.requestDisplays.clear();
      this.abbattibileDisplays.values().forEach(Entity::remove);
      this.abbattibileDisplays.clear();
      this.totemDisplays.forEach(Entity::remove);
      this.totemDisplays.clear();
   }

   private void startRequest(final Player requester, final Player restrained, final Player officer) {
      final UUID targetId = restrained.getUniqueId();
      Set<UUID> announced = new HashSet();
      this.showTotemOnce(restrained, announced);
      this.showTotemOnce(requester, announced);
      this.showTotemOnce(officer, announced);

      for(Player online : Bukkit.getOnlinePlayers()) {
         if (online.getWorld() == restrained.getWorld() && !(online.getLocation().distanceSquared(restrained.getLocation()) > (double)225.0F)) {
            if (online.hasPermission("fdo.smanetta")) {
               this.showTotemOnce(online, announced);
            } else if (this.hasMaskOrFirearmInHand(online)) {
               this.showTotemOnce(online, announced);
            }
         }
      }

      final String officerName = PlainTextComponentSerializer.plainText().serialize(officer.displayName());
      final TextDisplay display = this.createRequestDisplay(restrained);
      this.activeRequestLocations.put(targetId, restrained.getLocation().clone());
      BukkitTask task = (new BukkitRunnable() {
         private long elapsedTicks;

         private void finish(Component text) {
            SmanettaCommand.this.requests.remove(targetId);
            SmanettaCommand.this.activeRequestLocations.remove(targetId);
            this.cancel();
            if (display.isValid()) {
               display.text(text);
               Bukkit.getScheduler().runTaskLater(SmanettaCommand.this.plugin, () -> {
                  display.remove();
                  SmanettaCommand.this.requestDisplays.remove(targetId, display);
               }, 60L);
            }
         }

         public void run() {
            if (restrained.isOnline() && UtilityItemsListener.isRestrained(restrained)) {
               if (requester.isOnline() && officer.isOnline()) {
                  if (this.elapsedTicks >= 300L) {
                     this.finish(Component.text("RICHIESTA FALLITA", NamedTextColor.RED).decoration(TextDecoration.BOLD, true));
                     officer.sendMessage(Component.text("Non hai smanettato: sei abbattibile.", NamedTextColor.RED));
                     SmanettaCommand.this.markAbbatibile(officer);
                  } else {
                     double secondsLeft = (double)(300L - this.elapsedTicks) / (double)20.0F;
                     Component progress = ((TextComponent)((TextComponent)Component.text("SMANETTA", NamedTextColor.RED).decoration(TextDecoration.BOLD, true)).append(Component.text(String.format(Locale.ROOT, " (%.1fs)", secondsLeft), NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))).appendNewline().append(Component.text("Richiesto a " + officerName, NamedTextColor.GRAY));
                     display.text(progress);
                     this.elapsedTicks += 4L;
                  }
               } else {
                  SmanettaCommand.this.requests.remove(targetId);
                  SmanettaCommand.this.activeRequestLocations.remove(targetId);
                  this.cancel();
                  display.remove();
                  SmanettaCommand.this.requestDisplays.remove(targetId, display);
               }
            } else {
               this.finish(Component.text("SMANETTA ACCETTATA", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true));
            }
         }
      }).runTaskTimer(this.plugin, 0L, 4L);
      this.requests.put(targetId, task);
   }

   void markOfficerAction(Player player) {
      if (player.hasPermission("fdo.smanetta")) {
         for(Location location : this.activeRequestLocations.values()) {
            if (location.getWorld() != null && location.getWorld().equals(player.getWorld()) && location.distanceSquared(player.getLocation()) <= (double)225.0F) {
               player.sendMessage(Component.text("Sei abbattibile durante lo smanetta.", NamedTextColor.RED));
               this.markAbbatibile(player);
               return;
            }
         }

      }
   }

   private TextDisplay createRequestDisplay(Player target) {
      TextDisplay previous = (TextDisplay)this.requestDisplays.remove(target.getUniqueId());
      if (previous != null) {
         previous.remove();
      }

      TextDisplay display = (TextDisplay)target.getWorld().spawn(target.getLocation(), TextDisplay.class, (entity) -> {
         entity.text(Component.text("SMANETTA", NamedTextColor.RED));
         entity.setBillboard(Billboard.CENTER);
         entity.setPersistent(false);
         entity.setTransformation(new Transformation(new Vector3f(0.0F, 1.0F, 0.0F), new AxisAngle4f(), new Vector3f(1.0F, 1.0F, 1.0F), new AxisAngle4f()));
      });
      target.addPassenger(display);
      this.requestDisplays.put(target.getUniqueId(), display);
      return display;
   }

   private void showTotemOnce(Player player, Set<UUID> announced) {
      if (announced.add(player.getUniqueId())) {
         int model = player.hasPermission("fdo.smanetta") ? 2 : 3;
         ItemStack totem = new ItemStack(Material.TOTEM_OF_UNDYING);
         ItemMeta meta = totem.getItemMeta();
         meta.setCustomModelData(model);
         totem.setItemMeta(meta);
         player.playEffect(EntityEffect.TOTEM_RESURRECT);
         player.playSound(player.getLocation(), "minecraft:item.totem.use", 1.0F, 1.0F);
         ItemDisplay display = (ItemDisplay)player.getWorld().spawn(player.getLocation(), ItemDisplay.class, (entity) -> {
            entity.setItemStack(totem);
            entity.setItemDisplayTransform(ItemDisplayTransform.FIXED);
            entity.setBillboard(Billboard.CENTER);
            entity.setPersistent(false);
            entity.setTransformation(new Transformation(new Vector3f(0.0F, 1.0F, 0.0F), new AxisAngle4f(), new Vector3f(0.7F, 0.7F, 0.7F), new AxisAngle4f()));
         });
         player.addPassenger(display);
         this.totemDisplays.add(display);
         Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
            display.remove();
            this.totemDisplays.remove(display);
         }, 8L);
      }
   }

   private void markAbbatibile(Player officer) {
      this.removeAbbatibile(officer.getUniqueId());
      TextDisplay display = (TextDisplay)officer.getWorld().spawn(officer.getLocation(), TextDisplay.class, (entity) -> {
         entity.text(Component.text("ABBATTIBILE", NamedTextColor.RED).decoration(TextDecoration.BOLD, true));
         entity.setBillboard(Billboard.CENTER);
         entity.setPersistent(false);
         entity.setTransformation(new Transformation(new Vector3f(0.0F, 1.0F, 0.0F), new AxisAngle4f(), new Vector3f(1.0F, 1.0F, 1.0F), new AxisAngle4f()));
      });
      officer.addPassenger(display);
      UUID officerId = officer.getUniqueId();
      this.abbattibileDisplays.put(officerId, display);
      Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
         if (this.abbattibileDisplays.get(officerId) == display) {
            this.removeAbbatibile(officerId);
         }

      }, 1200L);
   }

   private void removeAbbatibile(UUID id) {
      TextDisplay display = (TextDisplay)this.abbattibileDisplays.remove(id);
      if (display != null) {
         display.remove();
      }

   }

   private boolean hasFirearm(Player player) {
      ItemStack mainHand = player.getInventory().getItemInMainHand();
      ItemStack offHand = player.getInventory().getItemInOffHand();
      return this.items.isFirearm(mainHand) || this.items.isFirearm(offHand);
   }

   private boolean hasMaskOrFirearmInHand(Player player) {
      ItemStack mainHand = player.getInventory().getItemInMainHand();
      ItemStack selected = this.items.isType(mainHand, "mirino") ? player.getInventory().getItemInOffHand() : mainHand;
      return this.items.isType(selected, "passamontagna") || this.items.isFirearm(selected);
   }

   private void error(Player player, String text) {
      player.sendMessage(Component.text(text, NamedTextColor.RED));
   }
}
