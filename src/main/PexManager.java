package it.annoiatooh.kits;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.types.InheritanceNode;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.Locale;
import java.util.Optional;

public final class PexManager {
    private final LuckPerms luckPerms;

    public PexManager() {
        RegisteredServiceProvider<LuckPerms> provider =
                Bukkit.getServicesManager().getRegistration(LuckPerms.class);

        this.luckPerms = provider == null ? null : provider.getProvider();
    }

    public boolean isAvailable() {
        return luckPerms != null;
    }

    public static String normalizeName(String name) {
        return name.trim()
                .toLowerCase(Locale.ROOT)
                .replace(" ", "-");
    }

    public boolean createPex(String name) {
        if (!isAvailable()) {
            return false;
        }

        String key = normalizeName(name);

        if (luckPerms.getGroupManager().getGroup(key) != null) {
            return false;
        }

        Group group = luckPerms.getGroupManager()
                .createAndLoadGroup(key)
                .join();

        if (group == null) {
            return false;
        }

        group.data().add(Node.builder("prefix.100." + key)
                .value("[&]" + name)
                .build());

        luckPerms.getGroupManager().saveGroup(group);
        return true;
    }

    public boolean deletePex(String name) {
        if (!isAvailable()) {
            return false;
        }

        String key = normalizeName(name);
        Group group = luckPerms.getGroupManager().getGroup(key);

        if (group == null) {
            return false;
        }

        luckPerms.getGroupManager().deleteGroup(key).join();
        return true;
    }

    public String getPexInfo(String name) {
        if (!isAvailable()) {
            return "LuckPerms non disponibile";
        }

        String key = normalizeName(name);
        Group group = luckPerms.getGroupManager().getGroup(key);

        if (group == null) {
            return "PEX non trovata";
        }

        return "Nome: " + key
                + "\nDisplay name: " + (group.getDisplayName() == null
                ? key : group.getDisplayName())
                + "\nPeso: " + group.getWeight().orElse(-1);
    }

    public boolean joinPex(Player player, String name) {
        if (!isAvailable()) {
            return false;
        }

        String key = normalizeName(name);
        if (luckPerms.getGroupManager().getGroup(key) == null) {
            return false;
        }

        User user = luckPerms.getPlayerAdapter(Player.class).getUser(player);

        removePexInheritance(user);
        user.data().add(InheritanceNode.builder(key).build());
        luckPerms.getUserManager().saveUser(user);

        return true;
    }

    public boolean leavePex(Player player) {
        if (!isAvailable()) {
            return false;
        }

        User user = luckPerms.getPlayerAdapter(Player.class).getUser(player);
        boolean removed = false;

        for (InheritanceNode node : user.getNodes(InheritanceNode.class)) {
            String groupName = node.getGroupName();

            if (isPexGroup(groupName)) {
                user.data().remove(node);
                removed = true;
            }
        }

        if (removed) {
            luckPerms.getUserManager().saveUser(user);
        }

        return removed;
    }

    public Optional<String> getCurrentPex(Player player) {
        if (!isAvailable()) {
            return Optional.empty();
        }

        User user = luckPerms.getPlayerAdapter(Player.class).getUser(player);

        for (InheritanceNode node : user.getNodes(InheritanceNode.class)) {
            if (isPexGroup(node.getGroupName())) {
                return Optional.of(node.getGroupName());
            }
        }

        return Optional.empty();
    }

    private boolean isPexGroup(String groupName) {
        Group group = luckPerms.getGroupManager().getGroup(groupName);

        if (group == null) {
            return false;
        }

        return group.data().toCollection().stream()
                .anyMatch(node -> node.getKey().startsWith("tag.pex."));
    }

    private void removePexInheritance(User user) {
        for (InheritanceNode node : user.getNodes(InheritanceNode.class)) {
            if (isPexGroup(node.getGroupName())) {
                user.data().remove(node);
            }
        }
    }
}
