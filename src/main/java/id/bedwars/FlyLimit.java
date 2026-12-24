package id.bedwars;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Jatah terbang 30 menit seumur hidup buat yang punya permission fly.30menit. */
class FlyLimit implements Listener {

    private static final long QUOTA = 30L * 60 * 20; // tick

    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, Long> softLand = new HashMap<>();
    private boolean dirty;

    FlyLimit(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        file = new File(plugin.getDataFolder(), "fly.yml");
        data = YamlConfiguration.loadConfiguration(file);
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, 600L, 600L);
    }

    private boolean limited(Player p) {
        return p.hasPermission("fly.30menit") && !p.hasPermission("fly.bebas") && !p.isOp();
    }

    /** Dipanggil tiap beberapa tick untuk pemain yang boleh terbang. */
    void tick(Player p, int ticks) {
        GameMode mode = p.getGameMode();
        if (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) return;
        if (!limited(p)) return;

        String path = "used." + p.getUniqueId();
        long used = data.getLong(path);
        if (used >= QUOTA) {
            stop(p, "Your 30-minute flight allowance has run out.");
            return;
        }
        if (!p.isFlying()) return; // cuma kepotong pas lagi terbang

        used = Math.min(QUOTA, used + ticks);
        data.set(path, used);
        dirty = true;
        long seconds = (QUOTA - used + 19) / 20;
        p.sendActionBar((seconds <= 60 ? ChatColor.RED : ChatColor.AQUA) + "Flight time left: "
                + String.format("%d:%02d", seconds / 60, seconds % 60));
        if (used >= QUOTA) {
            stop(p, "Your flight time is up!");
            save();
        }
    }

    private void stop(Player p, String message) {
        if (p.isFlying()) softLand.put(p.getUniqueId(), System.currentTimeMillis() + 20_000);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setFallDistance(0f);
        p.sendMessage(ChatColor.RED + message);
    }

    // jatoh gara-gara waktunya abis gak bikin sakit
    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Long until = softLand.remove(e.getEntity().getUniqueId());
        if (until != null && System.currentTimeMillis() < until) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        save();
    }

    void save() {
        if (!dirty) return;
        try {
            data.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save fly.yml: " + ex.getMessage());
        }
    }
}
