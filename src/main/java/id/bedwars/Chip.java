package id.bedwars;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Mata uang Chip: didapat dengan menukar kepala pemain yang dibunuh. Dipakai di /gacha. */
class Chip {

    private final BedWars plugin;
    private File file;
    private YamlConfiguration data;
    final NamespacedKey valueKey, victimKey;
    private final Map<UUID, Long> lastValued = new HashMap<>();

    Chip(BedWars plugin) {
        this.plugin = plugin;
        valueKey = new NamespacedKey(plugin, "head_value");
        victimKey = new NamespacedKey(plugin, "head_victim");
    }

    void enable() {
        plugin.getDataFolder().mkdirs();
        file = new File(plugin.getDataFolder(), "chip.yml");
        data = YamlConfiguration.loadConfiguration(file);
    }

    // ---------- Data ----------

    int get(UUID id) {
        return data.getInt("players." + id + ".chip");
    }

    void set(UUID id, int amount) {
        data.set("players." + id + ".chip", Math.max(0, amount));
        save();
    }

    void add(UUID id, int amount) {
        set(id, get(id) + amount);
    }

    boolean take(UUID id, int amount) {
        if (get(id) < amount) return false;
        set(id, get(id) - amount);
        return true;
    }

    int pity(UUID id) {
        return data.getInt("players." + id + ".pity");
    }

    void setPity(UUID id, int value) {
        data.set("players." + id + ".pity", value);
        save();
    }

    private void save() {
        try {
            data.save(file);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to save chip.yml: " + e.getMessage());
        }
    }

    // ---------- Nilai kepala ----------

    /** Nilai Chip kepala korban ini. Korban yang sama dalam 1 jam hanya bernilai sekali (anti-farming). */
    int headValue(UUID victim) {
        long now = System.currentTimeMillis();
        long cooldown = plugin.getConfig().getLong("kepala-jeda-menit", 60) * 60_000L;
        Long last = lastValued.get(victim);
        if (last != null && now - last < cooldown) return 0;
        lastValued.put(victim, now);
        return plugin.getConfig().getInt("kepala-chip", 10);
    }

    private int worth(ItemStack item, UUID me) {
        if (item == null || item.getType() != Material.PLAYER_HEAD || !item.hasItemMeta()) return 0;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        Integer value = pdc.get(valueKey, PersistentDataType.INTEGER);
        String victim = pdc.get(victimKey, PersistentDataType.STRING);
        if (value == null || value <= 0) return 0;
        if (victim != null && victim.equals(me.toString())) return 0; // kepala sendiri tidak laku
        return value;
    }

    // ---------- Command ----------

    void chipCommand(CommandSender sender, String[] args) {
        if (args.length > 0 && (args[0].equalsIgnoreCase("beri") || args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("give"))) {
            if (!sender.hasPermission("bedwars.admin")) {
                sender.sendMessage("§cYou are not an admin.");
                return;
            }
            if (args.length < 3) {
                sender.sendMessage("§eUsage: /chip give <player> <amount>");
                return;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage("§cThat player is not online.");
                return;
            }
            int amount;
            try {
                amount = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                sender.sendMessage("§cAmount must be a number.");
                return;
            }
            add(target.getUniqueId(), amount);
            sender.sendMessage("§a" + target.getName() + " now has " + get(target.getUniqueId()) + " Chip.");
            return;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return;
        }
        p.sendMessage("§6§lYour Chips: §e" + get(p.getUniqueId()));
        p.sendMessage("§7Trade in the heads of players you kill with §e/tukarkepala§7, then spend them at §e/gacha§7.");
    }

    void exchangeCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Players only.");
            return;
        }
        UUID id = p.getUniqueId();
        boolean all = args.length > 0 && (args[0].(args[0].equalsIgnoreCase("semua") || args[0].equalsIgnoreCase("all")) || args[0].equalsIgnoreCase("all"));
        int total = 0, heads = 0;
        if (all) {
            ItemStack[] contents = p.getInventory().getStorageContents();
            for (int i = 0; i < contents.length; i++) {
                int w = worth(contents[i], id);
                if (w <= 0) continue;
                total += w * contents[i].getAmount();
                heads += contents[i].getAmount();
                p.getInventory().setItem(i, null);
            }
        } else {
            ItemStack hand = p.getInventory().getItemInMainHand();
            int w = worth(hand, id);
            if (w > 0) {
                total = w * hand.getAmount();
                heads = hand.getAmount();
                p.getInventory().setItemInMainHand(null);
            }
        }
        if (total <= 0) {
            p.sendMessage("§cNo heads could be traded. Hold a head from a player you killed, or use §e/tukarkepala all§c.");
            p.sendMessage("§7Your own head, old heads, and heads of the same victim within 1 hour are worthless.");
            return;
        }
        add(id, total);
        p.sendMessage("§aTraded " + heads + " heads for §e" + total + " Chip§a. Total: §e" + get(id) + " Chip§a.");
        p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
    }
}
