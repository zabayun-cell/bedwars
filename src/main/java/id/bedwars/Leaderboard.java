package id.bedwars;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Jumlah menang tiap game, disimpan di leaderboard.yml. */
class Leaderboard {

    // kode yang diketik -> nama game
    private static final Map<String, String> GAMES = new LinkedHashMap<>();

    static {
        GAMES.put("bw", "Bed Wars");
        GAMES.put("cpvp", "Crystal PvP");
        GAMES.put("kejar", "Kucing-kucingan");
        GAMES.put("pof", "Pillar of Fortune");
        GAMES.put("huruf", "Stand On The Letter");
        GAMES.put("boss", "Raja Lumpur");
        GAMES.put("total", "Semua Game");
    }

    private final BedWars plugin;
    private final File file;
    private final YamlConfiguration data;

    Leaderboard(BedWars plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "leaderboard.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    void win(String game, Collection<UUID> winners) {
        for (UUID id : winners) {
            String name = Bukkit.getOfflinePlayer(id).getName();
            if (name != null) data.set("names." + id, name);
            data.set("wins." + game + "." + id, data.getInt("wins." + game + "." + id) + 1);
        }
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Gagal simpan leaderboard: " + e.getMessage());
        }
    }

    private Map<String, Integer> scores(String game) {
        Map<String, Integer> scores = new HashMap<>();
        for (String key : GAMES.keySet()) {
            if (!game.equals("total") && !game.equals(key)) continue;
            var section = data.getConfigurationSection("wins." + key);
            if (section == null) continue;
            for (String id : section.getKeys(false)) scores.merge(id, section.getInt(id), Integer::sum);
        }
        return scores;
    }

    void command(CommandSender sender, String[] args) {
        String game = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (!GAMES.containsKey(game)) {
            sender.sendMessage(ChatColor.YELLOW + "Ketik /leaderboard <game>: " + String.join(", ", GAMES.keySet()));
            return;
        }
        sender.sendMessage(ChatColor.GOLD + "" + ChatColor.BOLD + "=== TOP " + GAMES.get(game).toUpperCase(Locale.ROOT) + " ===");
        List<Map.Entry<String, Integer>> top = scores(game).entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(10).toList();
        if (top.isEmpty()) {
            sender.sendMessage(ChatColor.GRAY + "Belum ada yang menang.");
            return;
        }
        for (int i = 0; i < top.size(); i++) {
            ChatColor color = i == 0 ? ChatColor.GOLD : i == 1 ? ChatColor.WHITE : i == 2 ? ChatColor.RED : ChatColor.GRAY;
            sender.sendMessage(color + "" + (i + 1) + ". " + data.getString("names." + top.get(i).getKey(), "?")
                    + ChatColor.GRAY + " - " + ChatColor.GREEN + top.get(i).getValue() + " menang");
        }
    }
}
