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
        inventory.setItem(8, namedItem(Material.BOOK, "§eOggetti del kit", "§7Sposta gli oggetti negli slot vuoti."));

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

        int topSize = topInventory.getSize();
        int rawSlot = event.getRawSlot();

        if (holder.mode == MenuMode.ADMIN_LIST) {
            event.setCancelled(true);

            if (!(event.getWhoClicked() instanceof Player player)
                    || rawSlot < 0
                    || rawSlot >= topSize) {
                return;
            }

            if (rawSlot == 45 && holder.page > 0) {
                openAdminList(player, holder.page - 1);
            } else if (rawSlot == 53
                    && (holder.page + 1) * 45 < store.kitKeys().size()) {
                openAdminList(player, holder.page + 1);
            } else {
                String key = holder.kitSlots.get(rawSlot);
                if (key != null) {
                    openKitView(player, key, store.loadKit(key), MenuMode.PREVIEW);
                }
            }
            return;
        }

        if (holder.mode == MenuMode.PREVIEW) {
            event.setCancelled(true);
            return;
        }

        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }

        // Clic nell'inventario del giocatore: non va annullato.
        if (rawSlot >= topSize) {
            if ((holder.mode == MenuMode.ADMIN_EDITOR
                    || holder.mode == MenuMode.CUSTOMIZE)
                    && event.getClick().isShiftClick()
                    && event.getCurrentItem() != null
                    && !event.getCurrentItem().getType().isAir()) {
                event.setCancelled(true);

                int target = findFirstEmptyKitSlot(topInventory);

                if (target == -1) {
                    player.sendMessage("§cNon ci sono slot liberi nel kit.");
                    return;
                }

                topInventory.setItem(target, event.getCurrentItem().clone());
                event.setCurrentItem(null);
            }
            return;
        }

        boolean customize = holder.mode == MenuMode.CUSTOMIZE;

        if (rawSlot == 49 && !customize) {
            event.setCancelled(true);

            if (!isEmpty(event.getCursor())) {
                player.sendMessage("§cPrima svuota il cursore negli slot del kit.");
                return;
            }

            store.saveKit(
                    holder.kitKey,
                    holder.displayName,
                    readKit(topInventory)
            );
            player.sendMessage("§aKit §e" + holder.displayName + " §asalvato.");
            player.closeInventory();
            return;
        }

        if (rawSlot == 45 && !customize) {
            event.setCancelled(true);
            player.closeInventory();
            player.sendMessage("§7Modifica annullata: nessuna modifica salvata.");
            return;
        }

        if (!isEditableSlot(rawSlot)) {
            event.setCancelled(true);
        }
    }

    private int findFirstEmptyKitSlot(Inventory inventory) {
        for (int slot = 9; slot <= 44; slot++) {
            if (isEmpty(inventory.getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory topInventory = event.getView().getTopInventory();

        if (!(topInventory.getHolder() instanceof MenuHolder holder)) {
            return;
        }

        if (holder.mode == MenuMode.PREVIEW
                || holder.mode == MenuMode.ADMIN_LIST) {
            event.setCancelled(true);
            return;
        }

        int topSize = topInventory.getSize();

        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < topSize && !isEditableSlot(rawSlot)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }

        if (holder.mode == MenuMode.CUSTOMIZE
                && event.getPlayer() instanceof Player player) {
            store.savePersonalKit(
                    player.getUniqueId(),
                    holder.kitKey,
                    readKit(event.getView().getTopInventory())
            );
            player.sendMessage("§aDisposizione del kit §e"
                    + holder.displayName
                    + " §asalvata.");
        }
    }

    private KitData readKit(Inventory inventory) {
        ItemStack[] items = new ItemStack[36];

        for (int i = 0; i < items.length; i++) {
            items[i] = cloneOrNull(inventory.getItem(KIT_ITEM_SLOTS[i]));
        }

        ItemStack[] armor = new ItemStack[4];

        for (int i = 0; i < armor.length; i++) {
            armor[i] = cloneOrNull(inventory.getItem(i));
        }

        return new KitData(items, armor);
    }

    private boolean isEditableSlot(int slot) {
        return (slot >= 0 && slot <= 3) || (slot >= 9 && slot <= 44);
    }

    private boolean hasEmptyCursor(Player player) {
        if (!isEmpty(player.getItemOnCursor())) {
            player.sendMessage("§cSposta prima l'oggetto che hai sul cursore, poi riprova.");
            return false;
        }
        return true;
    }

    private boolean isValidKitName(String name) {
        return name.length() <= 32
                && name.matches("[A-Za-z0-9_-]+(?: [A-Za-z0-9_-]+)*");
    }

    private static String joinArgs(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length)).trim();
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    private static ItemStack cloneOrNull(ItemStack item) {
        return isEmpty(item) ? null : item.clone();
    }

    private static ItemStack namedItem(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack[] armorContents(PlayerInventory inventory) {
        return new ItemStack[]{
                inventory.getHelmet(),
                inventory.getChestplate(),
                inventory.getLeggings(),
                inventory.getBoots()
        };
    }

    private static void setArmorSlot(PlayerInventory inventory, int slot, ItemStack item) {
        switch (slot) {
            case 0 -> inventory.setHelmet(item);
            case 1 -> inventory.setChestplate(item);
            case 2 -> inventory.setLeggings(item);
            case 3 -> inventory.setBoots(item);
            default -> throw new IllegalArgumentException("Armor slot: " + slot);
        }
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] args
    ) {
        if (command.getName().equalsIgnoreCase("adminkit")
                && !(sender.isOp() || sender.hasPermission(ADMIN_PERMISSION))) {
            return List.of();
        }

        if (args.length == 1) {
            List<String> actions = command.getName().equalsIgnoreCase("adminkit")
                    ? List.of("crea", "lista", "modifica", "elimina")
                    : List.of("claim", "preview", "customize");

            String prefix = args[0].toLowerCase(Locale.ROOT);
            return actions.stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }

        if (args.length >= 2
                && (args[0].equalsIgnoreCase("modifica")
                || args[0].equalsIgnoreCase("elimina")
                || args[0].equalsIgnoreCase("delete")
                || args[0].equalsIgnoreCase("claim")
                || args[0].equalsIgnoreCase("preview")
                || args[0].equalsIgnoreCase("customize"))) {
            String prefix = String.join(
                    " ",
                    Arrays.copyOfRange(args, 1, args.length)
            ).toLowerCase(Locale.ROOT);

            return store.kitKeys().stream()
                    .map(store::displayName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .toList();
        }

        return List.of();
    }

    private enum MenuMode {
        ADMIN_LIST,
        ADMIN_EDITOR,
        PREVIEW,
        CUSTOMIZE
    }

    private static final class MenuHolder implements InventoryHolder {
        private final MenuMode mode;
        private final String kitKey;
        private final String displayName;
        private final int page;
        private final Map<Integer, String> kitSlots = new HashMap<>();
        private Inventory inventory;

        private MenuHolder(MenuMode mode, String kitKey, String displayName, int page) {
            this.mode = mode;
            this.kitKey = kitKey;
            this.displayName = displayName;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private record KitData(ItemStack[] items, ItemStack[] armor) {
        private static KitData empty() {
            return new KitData(new ItemStack[36], new ItemStack[4]);
        }
    }

    private static final class KitStore {
        private final File file;
        private YamlConfiguration yaml;

        private KitStore(File file) {
            this.file = file;

            if (!file.getParentFile().exists()
                    && !file.getParentFile().mkdirs()) {
                throw new IllegalStateException(
                        "Impossibile creare la cartella dati del plugin."
                );
            }

            yaml = YamlConfiguration.loadConfiguration(file);
        }

        private static String key(String name) {
            return name.trim()
                    .replaceAll("\\s+", " ")
                    .toLowerCase(Locale.ROOT);
        }

        private boolean exists(String key) {
            return yaml.isConfigurationSection("kits." + key);
        }

        private String displayName(String key) {
            return yaml.getString("kits." + key + ".name", key);
        }

        private List<String> kitKeys() {
            ConfigurationSection section =
                    yaml.getConfigurationSection("kits");

            if (section == null) {
                return List.of();
            }

            return section.getKeys(false).stream()
                    .sorted(Comparator.comparing(
                            this::displayName,
                            String.CASE_INSENSITIVE_ORDER
                    ))
                    .toList();
        }

        private ItemStack icon(String key) {
            KitData data = loadKit(key);

            for (ItemStack item : data.items()) {
                if (!isEmpty(item)) {
                    return item.clone();
                }
            }

            for (ItemStack item : data.armor()) {
                if (!isEmpty(item)) {
                    return item.clone();
                }
            }

            return new ItemStack(Material.CHEST);
        }

        private KitData loadKit(String key) {
            return readData("kits." + key);
        }

        private KitData loadPersonalKit(UUID player, String key) {
            String path = "players." + player + "." + key;
            return yaml.isConfigurationSection(path)
                    ? readData(path)
                    : null;
        }

        private KitData readData(String path) {
            ItemStack[] items = new ItemStack[36];
            ItemStack[] armor = new ItemStack[4];

            for (int i = 0; i < items.length; i++) {
                items[i] = cloneOrNull(
                        yaml.getItemStack(path + ".items." + i)
                );
            }

            for (int i = 0; i < armor.length; i++) {
                armor[i] = cloneOrNull(
                        yaml.getItemStack(path + ".armor." + i)
                );
            }

            return new KitData(items, armor);
        }

        private void saveKit(String key, String displayName, KitData data) {
            String path = "kits." + key;
            yaml.set(path, null);
            yaml.set(path + ".name", displayName);
            writeData(path, data);
            save();
        }

        private void deleteKit(String key) {
            yaml.set("kits." + key, null);
            save();
        }

        private void savePersonalKit(UUID player, String key, KitData data) {
            String path = "players." + player + "." + key;
            yaml.set(path, null);
            writeData(path, data);
            save();
        }

        private void writeData(String path, KitData data) {
            for (int i = 0; i < data.items().length; i++) {
                if (!isEmpty(data.items()[i])) {
                    yaml.set(
                            path + ".items." + i,
                            data.items()[i]
                    );
                }
            }

            for (int i = 0; i < data.armor().length; i++) {
                if (!isEmpty(data.armor()[i])) {
                    yaml.set(
                            path + ".armor." + i,
                            data.armor()[i]
                    );
                }
            }
        }

        private void save() {
            try {
                yaml.save(file);
            } catch (IOException exception) {
                Bukkit.getLogger().severe(
                        "Impossibile salvare kits.yml: "
                                + exception.getMessage()
                );
            }
        }
    }
}
