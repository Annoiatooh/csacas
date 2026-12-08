package it.annoiatooh.kits;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class KitsPlugin extends JavaPlugin implements Listener, TabExecutor {
    private static final int MENU_SIZE = 54;
    private static final int[] KIT_ITEM_SLOTS = new int[36];
    private static final String ADMIN_PERMISSION = "kits.admin";
    private KitStore store;

    static {
        for (int i = 0; i < KIT_ITEM_SLOTS.length; i++) {
            KIT_ITEM_SLOTS[i] = i + 9;
        }
    }

    @Override
    public void onEnable() {
        store = new KitStore(new File(getDataFolder(), "kits.yml"));
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("adminkit").setExecutor(this);
        getCommand("adminkit").setTabCompleter(this);
        getCommand("kit").setExecutor(this);
        getCommand("kit").setTabCompleter(this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("adminkit")) {
            return handleAdminCommand(sender, args);
        }
        return handlePlayerCommand(sender, args);
    }

    private boolean handleAdminCommand(CommandSender sender, String[] args) {
        if (!(sender.isOp() || sender.hasPermission(ADMIN_PERMISSION))) {
            sender.sendMessage("§cNon hai il permesso per gestire i kit.");
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("§eUso: /adminkit <crea|lista|modifica|elimina> [nome kit]");
            return true;
        }

        String action = args[0].toLowerCase(Locale.ROOT);

        if (action.equals("lista") || action.equals("list")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§cSolo un giocatore può aprire la lista dei kit.");
                return true;
            }
            openAdminList(player, 0);
            return true;
        }

        if (action.equals("elimina") || action.equals("delete")) {
            if (args.length < 2) {
                sender.sendMessage("§eUso: /adminkit elimina <nome kit>");
                return true;
            }

            String name = joinArgs(args, 1);
            String key = KitStore.key(name);

            if (!store.exists(key)) {
                sender.sendMessage("§cKit non trovato.");
                return true;
            }

            store.deleteKit(key);
            sender.sendMessage("§aKit §e" + name + " §aeliminato.");
            return true;
        }

        boolean create = action.equals("crea") || action.equals("create");
        boolean modify = action.equals("modifica") || action.equals("modify");

        if (!create && !modify) {
            sender.sendMessage("§eUso: /adminkit <crea|lista|modifica|elimina> [nome kit]");
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cSolo un giocatore può modificare i kit.");
            return true;
        }

        if (args.length < 2) {
            player.sendMessage("§eInserisci il nome del kit.");
            return true;
        }

        String name = joinArgs(args, 1);
        String key = KitStore.key(name);

        if (!isValidKitName(name)) {
            player.sendMessage("§cNome non valido: usa lettere, numeri, spazi, _ o - (massimo 32 caratteri).");
            return true;
        }

        if (create && store.exists(key)) {
            player.sendMessage("§cEsiste già un kit con questo nome.");
            return true;
        }

        if (modify && !store.exists(key)) {
            player.sendMessage("§cKit non trovato.");
            return true;
        }

        if (!hasEmptyCursor(player)) {
            return true;
        }

        openEditor(
                player,
                key,
                create ? name : store.displayName(key),
                create ? KitData.empty() : store.loadKit(key),
                false
        );

        player.sendMessage(create
                ? "§aInserisci gli oggetti e l'armatura, poi premi §eSalva§a."
                : "§aModifica il kit e premi §eSalva§a per confermare.");
        return true;
    }

    private boolean handlePlayerCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cQuesto comando può essere usato solo da un giocatore.");
            return true;
        }

        if (args.length < 2) {
            player.sendMessage("§eUso: /kit <claim|preview|customize> <nome kit>");
            return true;
        }

        String action = args[0].toLowerCase(Locale.ROOT);
        String key = KitStore.key(joinArgs(args, 1));

        if (!store.exists(key)) {
            player.sendMessage("§cKit non trovato.");
            return true;
        }

        switch (action) {
            case "claim" -> claimKit(player, key);
            case "preview" -> openKitView(player, key, store.loadKit(key), MenuMode.PREVIEW);
            case "customize", "personalizza" -> {
                if (!hasEmptyCursor(player)) {
                    return true;
                }
                KitData personal = store.loadPersonalKit(player.getUniqueId(), key);
                openKitView(
                        player,
                        key,
                        personal == null ? store.loadKit(key) : personal,
                        MenuMode.CUSTOMIZE
                );
            }
            default -> player.sendMessage("§eUso: /kit <claim|preview|customize> <nome kit>");
        }

        return true;
    }

    private void claimKit(Player player, String key) {
        KitData kit = store.loadPersonalKit(player.getUniqueId(), key);
        if (kit == null) {
            kit = store.loadKit(key);
        }

        PlayerInventory inventory = player.getInventory();
        ItemStack[] oldArmor = armorContents(inventory);
        ItemStack[] newArmor = kit.armor();

        for (int i = 0; i < newArmor.length; i++) {
            if (!isEmpty(newArmor[i])) {
                if (!isEmpty(oldArmor[i])) {
                    giveOrDrop(player, oldArmor[i]);
                }
                setArmorSlot(inventory, i, newArmor[i].clone());
            }
        }

        for (ItemStack item : kit.items()) {
            if (!isEmpty(item)) {
                giveOrDrop(player, item.clone());
            }
        }

        player.sendMessage("§aHai reclamato il kit §e" + store.displayName(key) + "§a.");
    }

    private void giveOrDrop(Player player, ItemStack item) {
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
        leftovers.values().forEach(leftover ->
                player.getWorld().dropItemNaturally(player.getLocation(), leftover));
    }

    private void openEditor(Player player, String key, String displayName, KitData data, boolean customize) {
        MenuHolder holder = new MenuHolder(
                customize ? MenuMode.CUSTOMIZE : MenuMode.ADMIN_EDITOR,
                key,
                displayName,
                0
        );
        Inventory inventory = createMenu(
                holder,
                (customize ? "Personalizza: " : "Modifica kit: ") + displayName
        );

        renderKit(inventory, data);
        inventory.setItem(4, namedItem(Material.IRON_HELMET, "§bCasco", "§7Slot armatura del kit"));
        inventory.setItem(5, namedItem(Material.IRON_CHESTPLATE, "§bCorazza", "§7Slot armatura del kit"));
        inventory.setItem(6, namedItem(Material.IRON_LEGGINGS, "§bGambali", "§7Slot armatura del kit"));
        inventory.setItem(7, namedItem(Material.IRON_BOOTS, "§bStivali", "§7Slot armatura del kit"));
        inventory.setItem(8, namedItem(Material.BOOK, "§eOggetti del kit", "§7Sposta gli oggetti negli slot vuoti sotto."));

        if (!customize) {
            inventory.setItem(45, namedItem(Material.BARRIER, "§cAnnulla", "§7Chiudi senza salvare"));
            inventory.setItem(49, namedItem(Material.EMERALD, "§aSalva", "§7Salva il kit e chiudi"));
        } else {
            inventory.setItem(49, namedItem(
                    Material.PAPER,
                    "§aPersonalizzazione",
                    "§7Viene salvata quando chiudi questa GUI."
            ));
        }

        player.openInventory(inventory);
    }

    private void openKitView(Player player, String key, KitData kit, MenuMode mode) {
        String display = store.displayName(key);
        MenuHolder holder = new MenuHolder(mode, key, display, 0);
        Inventory inventory = createMenu(holder, "Kit: " + display);

        renderKit(inventory, kit);
        inventory.setItem(4, namedItem(Material.IRON_HELMET, "§bCasco", "§7Armatura del kit"));
        inventory.setItem(5, namedItem(Material.IRON_CHESTPLATE, "§bCorazza", "§7Armatura del kit"));
        inventory.setItem(6, namedItem(Material.IRON_LEGGINGS, "§bGambali", "§7Armatura del kit"));
        inventory.setItem(7, namedItem(Material.IRON_BOOTS, "§bStivali", "§7Armatura del kit"));
        inventory.setItem(49, namedItem(Material.BARRIER, "§cChiudi", "§7Chiudi l'anteprima"));

        player.openInventory(inventory);
    }

    private void openAdminList(Player player, int page) {
        List<String> kits = store.kitKeys();
        int maxPage = Math.max(0, (kits.size() - 1) / 45);
        int safePage = Math.min(Math.max(0, page), maxPage);

        MenuHolder holder = new MenuHolder(MenuMode.ADMIN_LIST, "", "Lista kit", safePage);
        Inventory inventory = createMenu(holder, "Kit disponibili - Pagina " + (safePage + 1));
        int start = safePage * 45;

        for (int i = start; i < Math.min(start + 45, kits.size()); i++) {
            String key = kits.get(i);
            int slot = i - start;
            holder.kitSlots.put(slot, key);

            ItemStack icon = store.icon(key);
            ItemMeta meta = icon.getItemMeta();
            meta.setDisplayName("§e" + store.displayName(key));
            meta.setLore(List.of(
                    "§7Clicca per vedere il kit",
                    "§8Poi usa /adminkit modifica " + store.displayName(key)
            ));
            icon.setItemMeta(meta);
            inventory.setItem(slot, icon);
        }

        inventory.setItem(45, namedItem(Material.ARROW, "§ePagina precedente", "§7Clicca per tornare indietro"));
        inventory.setItem(49, namedItem(
                Material.BOOK,
                "§bLista kit",
                "§7Kit totali: " + kits.size(),
                "§7Clicca un kit per vederne l'anteprima"
        ));
        inventory.setItem(53, namedItem(Material.ARROW, "§ePagina successiva", "§7Clicca per continuare"));

        player.openInventory(inventory);
    }

    private Inventory createMenu(MenuHolder holder, String title) {
        Inventory inventory = Bukkit.createInventory(holder, MENU_SIZE, title);
        holder.inventory = inventory;
        return inventory;
    }

    private void renderKit(Inventory inventory, KitData kit) {
        ItemStack[] armor = kit.armor();
        for (int i = 0; i < 4; i++) {
            if (!isEmpty(armor[i])) {
                inventory.setItem(i, armor[i].clone());
            }
        }

        ItemStack[] items = kit.items();
        for (int i = 0; i < items.length; i++) {
            if (!isEmpty(items[i])) {
                inventory.setItem(KIT_ITEM_SLOTS[i], items[i].clone());
            }
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory topInventory = event.getView().getTopInventory();
        if (!(topInventory.getHolder() instanceof MenuHolder holder)) {
            return;
        }

        int rawSlot = event.getRawSlot();
        int topSize = topInventory.getSize();

        if (holder.mode == MenuMode.ADMIN_LIST) {
            event.setCancelled(true);

            if (!(event.getWhoClicked() instanceof Player player)
                    || rawSlot < 0
                    || rawSlot >= topSize) {
                return;
            }

            if (rawSlot == 45 && holder*
