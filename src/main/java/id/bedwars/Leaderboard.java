package id.bedwars;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Vector;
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
        GAMES.put("kejar", "Tag");
        GAMES.put("pof", "Pillar of Fortune");
        GAMES.put("huruf", "Stand On The Letter");
        GAMES.put("boss", "Mud King");
        GAMES.put("fiery", "Fiery Footwork");
        GAMES.put("build", "Build Battle");
        GAMES.put("total", "All Games");
    }

    private final BedWars plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, Location> returns = new HashMap<>();

    Leaderboard(BedWars plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "leaderboard.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        // perbarui papan, dan pasang lagi kalau kehapus plugin lain
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 100L, 100L);
    }

    void win(String game, Collection<UUID> winners) {
        for (UUID id : winners) {
            String name = Bukkit.getOfflinePlayer(id).getName();
            if (name != null) data.set("names." + id, name);
            data.set("wins." + game + "." + id, data.getInt("wins." + game + "." + id) + 1);
        }
        save();
        refresh();
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save leaderboard: " + e.getMessage());
        }
    }

    // ---------- Ruang leaderboard (tulisan melayang) ----------

    private Location spot() {
        return data.getLocation("spot");
    }

    // 4 papan di baris atas, 3 di baris bawah dengan TOTAL di tengah
    private Location boardLocation(String game) {
        Location spot = spot();
        double yaw = Math.toRadians(Math.round(spot.getYaw() / 90f) * 90);
        Vector forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        Vector right = new Vector(-forward.getZ(), 0, forward.getX());
        double side = 0, height = 2.8;
        switch (game) {
            case "bw" -> side = -8;
            case "cpvp" -> side = -4;
            case "kejar" -> side = 0;
            case "huruf" -> side = 4;
            case "fiery" -> side = 8;
            case "pof" -> { side = -5; height = 0.8; }
            case "boss" -> { side = 5; height = 0.8; }
            case "build" -> { side = 10; height = 0.8; }
            default -> height = 0.8;
        }
        Location l = spot.clone().add(forward.multiply(6)).add(right.multiply(side)).add(0, height, 0);
        l.setYaw(0);
        l.setPitch(0);
        return l;
    }

    private String text(String game) {
        StringBuilder text = new StringBuilder(ChatColor.GOLD + "" + ChatColor.BOLD + "TOP "
                + GAMES.get(game).toUpperCase(Locale.ROOT));
        List<Map.Entry<String, Integer>> top = top(game, 5);
        if (top.isEmpty()) text.append('\n').append(ChatColor.GRAY).append("No winners yet");
        for (int i = 0; i < top.size(); i++) {
            ChatColor color = i == 0 ? ChatColor.YELLOW : i == 1 ? ChatColor.WHITE : i == 2 ? ChatColor.RED : ChatColor.GRAY;
            text.append('\n').append(color).append(i + 1).append(". ")
                    .append(data.getString("names." + top.get(i).getKey(), "?"))
                    .append(ChatColor.GREEN).append("  ").append(top.get(i).getValue());
        }
        return text.toString();
    }

    private void refresh() {
        Location spot = spot();
        if (spot == null || spot.getWorld() == null) return;
        World world = spot.getWorld();
        boolean changed = false;
        for (String game : GAMES.keySet()) {
            Location at = boardLocation(game);
            int cx = at.getBlockX() >> 4, cz = at.getBlockZ() >> 4;
            // tunggu sampai entity di chunk ini benar-benar termuat, biar gak dobel
            if (!world.isChunkLoaded(cx, cz) || !world.getChunkAt(cx, cz).isEntitiesLoaded()) continue;
            String id = data.getString("boards." + game);
            Entity entity = id == null ? null : Bukkit.getEntity(UUID.fromString(id));
            if (!(entity instanceof TextDisplay)) {
                entity = world.spawn(at, TextDisplay.class, d -> {
                    d.setBillboard(Display.Billboard.VERTICAL);
                    d.setPersistent(true);
                    d.setLineWidth(300);
                });
                data.set("boards." + game, entity.getUniqueId().toString());
                changed = true;
            }
            ((TextDisplay) entity).setText(text(game));
        }
        if (changed) save();
    }

    private void removeBoards() {
        for (String game : GAMES.keySet()) {
            String id = data.getString("boards." + game);
            if (id == null) continue;
            Location at = spot() == null ? null : boardLocation(game);
            if (at != null) at.getChunk().getEntities(); // muat dulu chunk-nya
            Entity entity = Bukkit.getEntity(UUID.fromString(id));
            if (entity != null) entity.remove();
        }
        data.set("boards", null);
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

    private List<Map.Entry<String, Integer>> top(String game, int limit) {
        return scores(game).entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(limit).toList();
    }

    private void room(Player p, String sub) {
        if (sub.equals("set") || sub.equals("hapus")) {
            if (!p.hasPermission("bedwars.admin")) {
                p.sendMessage(ChatColor.RED + "Admins only.");
                return;
            }
            removeBoards();
            data.set("spot", sub.equals("set") ? p.getLocation() : null);
            save();
            refresh();
            p.sendMessage(ChatColor.GREEN + (sub.equals("set") ? "Leaderboard board placed in front of you." : "Board removed."));
            return;
        }
        if (plugin.isBusy(p.getUniqueId())) {
            p.sendMessage(ChatColor.RED + "You are in a game.");
        } else if (sub.equals("balik")) {
            Location back = returns.remove(p.getUniqueId());
            if (back == null) p.sendMessage(ChatColor.RED + "There is nowhere to go back to.");
            else p.teleport(back);
        } else if (spot() == null) {
            p.sendMessage(ChatColor.YELLOW + "The leaderboard room is not set up yet. Type /lb <game>: "
                    + String.join(", ", GAMES.keySet()));
        } else {
            // do not overwrite the original location if already in the room
            Location spot = spot();
            if (!p.getWorld().equals(spot.getWorld()) || p.getLocation().distanceSquared(spot) > 100) {
                returns.put(p.getUniqueId(), p.getLocation());
            }
            p.teleport(spot);
            p.sendMessage(ChatColor.GOLD + "Type /lb back to return.");
        }
    }

    void command(CommandSender sender, String[] args) {
        String game = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (game.equals("delete") || game.equals("remove")) game = "hapus";
        else if (game.equals("back")) game = "balik";
        if (game.equals("delete") || game.equals("remove")) game = "hapus";
        else if (game.equals("back")) game = "balik";
        if (sender instanceof Player p && (game.isEmpty() || game.equals("set")
                || game.equals("hapus") || game.equals("balik"))) {
            room(p, game);
            return;
        }
        if (!GAMES.containsKey(game)) {
            sender.sendMessage(ChatColor.YELLOW + "Type /leaderboard <game>: " + String.join(", ", GAMES.keySet()));
            return;
        }
        sender.sendMessage(ChatColor.GOLD + "" + ChatColor.BOLD + "=== TOP " + GAMES.get(game).toUpperCase(Locale.ROOT) + " ===");
        List<Map.Entry<String, Integer>> top = top(game, 10);
        if (top.isEmpty()) {
            sender.sendMessage(ChatColor.GRAY + "No winners yet.");
            return;
        }
        for (int i = 0; i < top.size(); i++) {
            ChatColor color = i == 0 ? ChatColor.GOLD : i == 1 ? ChatColor.WHITE : i == 2 ? ChatColor.RED : ChatColor.GRAY;
            sender.sendMessage(color + "" + (i + 1) + ". " + data.getString("names." + top.get(i).getKey(), "?")
                    + ChatColor.GRAY + " - " + ChatColor.GREEN + top.get(i).getValue() + " wins");
        }
    }
}
