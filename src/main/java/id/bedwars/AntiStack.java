package id.bedwars;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stops oversized item stacks (for example from stack-size mods, dupes or creative exploits).
 * Any stack above the item's real maximum is trimmed down (or deleted, see config).
 */
class AntiStack implements Listener {

    private static final Set<InventoryType> CONTAINERS = EnumSet.of(InventoryType.CHEST, InventoryType.ENDER_CHEST,
            InventoryType.SHULKER_BOX, InventoryType.BARREL, InventoryType.HOPPER, InventoryType.DROPPER,
            InventoryType.DISPENSER);

    private final BedWars plugin;
    private final Map<UUID, Long> lastAlert = new HashMap<>();

    AntiStack(BedWars plugin) {
        this.plugin = plugin;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!plugin.getConfig().getBoolean("antistack.enabled", true)) return;
            for (Player p : Bukkit.getOnlinePlayers()) scan(p);
        }, 40L, 20L);
    }

    @EventHandler
    public void onCreative(InventoryCreativeEvent e) {
        if (e.getWhoClicked() instanceof Player p) Bukkit.getScheduler().runTask(plugin, () -> scan(p));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> scan(e.getPlayer()), 20L);
    }

    private void scan(Player p) {
        if (!p.isOnline() || p.hasPermission("antistack.bypass")) return;
        boolean delete = "delete".equalsIgnoreCase(plugin.getConfig().getString("antistack.mode", "trim"));
        StringBuilder found = new StringBuilder();
        check(p.getInventory(), delete, found);
        check(p.getEnderChest(), delete, found);
        Inventory top = p.getOpenInventory().getTopInventory();
        if (CONTAINERS.contains(top.getType()) && top != p.getEnderChest()) check(top, delete, found);
        ItemStack cursor = p.getItemOnCursor();
        if (cursor != null && !cursor.getType().isAir() && cursor.getAmount() > cursor.getMaxStackSize()) {
            found.append(cursor.getAmount()).append("x ").append(cursor.getType().name()).append(" (cursor) ");
            if (delete) {
                p.setItemOnCursor(null);
            } else {
                ItemStack fixed = cursor.clone();
                fixed.setAmount(cursor.getMaxStackSize());
                p.setItemOnCursor(fixed);
            }
        }
        if (found.length() > 0) alert(p, found.toString().trim(), delete);
    }

    private void check(Inventory inv, boolean delete, StringBuilder found) {
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir()) continue;
            int max = Math.max(1, item.getMaxStackSize());
            if (item.getAmount() <= max) continue;
            found.append(item.getAmount()).append("x ").append(item.getType().name()).append(" (max ").append(max).append(") ");
            if (delete) {
                inv.setItem(i, null);
            } else {
                ItemStack fixed = item.clone();
                fixed.setAmount(max);
                inv.setItem(i, fixed);
            }
        }
    }

    private void alert(Player p, String what, boolean delete) {
        long now = System.currentTimeMillis();
        Long last = lastAlert.get(p.getUniqueId());
        if (last != null && now - last < 5000) return;
        lastAlert.put(p.getUniqueId(), now);
        String msg = "[AntiStack] " + p.getName() + " had an oversized stack: " + what + " -> "
                + (delete ? "deleted" : "trimmed to the normal limit") + ".";
        plugin.getLogger().warning(msg);
        for (Player admin : Bukkit.getOnlinePlayers()) {
            if (admin.hasPermission("bedwars.admin")) admin.sendMessage(ChatColor.RED + msg);
        }
    }
}
