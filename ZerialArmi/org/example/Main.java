@EventHandler
public void onInvClick(InventoryClickEvent e) {
    HumanEntity rawSlot = e.getWhoClicked();
    if (rawSlot instanceof Player player) {
        if (this.isAmmoMenu(e.getView())) {
            e.setCancelled(true);
            int clickedSlot = e.getRawSlot();
            if (clickedSlot >= 0 && clickedSlot < e.getInventory().getSize()) {
                ItemStack selected = e.getCurrentItem();
                if (selected != null && selected.getType() != Material.GRAY_STAINED_GLASS_PANE) {
                    HashMap<Integer, ItemStack> leftovers =
                            player.getInventory().addItem(selected.clone());
                    leftovers.values().forEach(item ->
                            player.getWorld().dropItemNaturally(player.getLocation(), item));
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
                if (selected != null
                        && (selected.getType() == Material.GOLDEN_CHESTPLATE
                        || selected.getType() == Material.DIAMOND_CHESTPLATE)) {
                    String displayName = selected.getType() == Material.DIAMOND_CHESTPLATE
                            ? "Giubbotto antiproiettile pesante"
                            : "Giubbotto antiproiettile leggero";

                    HashMap<Integer, ItemStack> leftovers =
                            player.getInventory().addItem(selected.clone());
                    leftovers.values().forEach(item ->
                            player.getWorld().dropItemNaturally(player.getLocation(), item));

                    player.closeInventory();
                    player.sendMessage(Component.text(
                            "Hai ricevuto il " + displayName + ".",
                            NamedTextColor.GREEN
                    ));
                }
            }
            return;
        }
    }

    rawSlot = e.getWhoClicked();
    if (rawSlot instanceof Player player) {
        if (e.getClickedInventory() != null
                && e.getClick() == ClickType.SHIFT_LEFT
                && this.isBalaclava(e.getCurrentItem())
                && (e.getClickedInventory() != player.getInventory()
                || e.getSlot() != player.getInventory().getHeldItemSlot())) {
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
        Bukkit.getScheduler().runTask(this,
                () -> this.updateBalaclavaState(player));
    }

    if (e.getRawSlot() != 45
            || (!this.isPistol(e.getCursor())
            && !this.isPistol(e.getCurrentItem()))) {
        if ((e.getClick() == ClickType.SHIFT_LEFT
                || e.getClick() == ClickType.SHIFT_RIGHT)
                && this.isPistol(e.getCurrentItem())) {
            e.setCancelled(true);
        } else if (e.getView().title() != null) {
            String title = PlainTextComponentSerializer.plainText()
                    .serialize(e.getView().title());

            if (title.equals("Arsenale Armi")) {
                e.setCancelled(true);

                if (e.getRawSlot() < e.getInventory().getSize()
                        && e.getCurrentItem() != null
                        && e.getCurrentItem().getType()
                        != Material.GRAY_STAINED_GLASS_PANE) {
                    e.getWhoClicked().getInventory()
                            .addItem(e.getCurrentItem().clone());
                }
            }
        }
    } else {
        e.setCancelled(true);
    }
}
