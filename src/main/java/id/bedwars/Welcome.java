package id.bedwars;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

/** Judul sambutan pas masuk + pesan tips otomatis. Teks bisa diubah di plugins/BedWarsSimple/sambutan.yml. */
class Welcome implements Listener {

    private static final LegacyComponentSerializer TEXT = LegacyComponentSerializer.legacyAmpersand();

    private final BedWars plugin;
    private final File file;
    private YamlConfiguration config;
    private int next;

    Welcome(BedWars plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "sambutan.yml");
    }

    void enable() {
        plugin.getDataFolder().mkdirs();
        if (!file.exists()) writeDefaults();
        reload();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tip, 20L * 60, 20L * 60);
    }

    private void writeDefaults() {
        YamlConfiguration c = new YamlConfiguration();
        c.set("judul", "&6&lLAPINDO SMP");
        c.set("subjudul", "&eSelamat datang, {pemain}!");
        c.set("pesan-masuk", List.of(
                "&7&m                              ",
                "&6&lSelamat datang di Lapindo SMP, {pemain}!",
                "&e/minigames &7- main mini game",
                "&e/kit &7- ambil kit gratis",
                "&7&m                              "));
        c.set("jeda-tips-menit", 5);
        c.set("tips", List.of(
                "&6[Tips] &fKetik &e/kit &fbuat ambil kit gratis tiap hari!",
                "&6[Tips] &fBosen? Ketik &e/minigames &fbuat main bareng temen.",
                "&6[Tips] &fRank &bPindo+ &fdan &6Pindo++ &fdapet kit spesial dan bisa terbang.",
                "&6[Tips] &fLiat juara server di &e/leaderboard&f.",
                "&6[Tips] &fJangan lupa ikut event acak SMP, bisa muncul kapan aja!"));
        try {
            c.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Gagal bikin sambutan.yml: " + e.getMessage());
        }
    }

    void reload() {
        config = YamlConfiguration.loadConfiguration(file);
    }

    private String fill(String text, Player p) {
        return text.replace("{pemain}", p.getName());
    }

    private void greet(Player p) {
        Component title = TEXT.deserialize(fill(config.getString("judul", "&6&lLAPINDO SMP"), p));
        Component sub = TEXT.deserialize(fill(config.getString("subjudul", ""), p));
        p.showTitle(Title.title(title, sub, Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofSeconds(1))));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        for (String line : config.getStringList("pesan-masuk")) p.sendMessage(TEXT.deserialize(fill(line, p)));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) greet(p);
        }, 40L);
    }

    private int minutes;

    private void tip() {
        int every = Math.max(1, config.getInt("jeda-tips-menit", 5));
        if (++minutes < every) return;
        minutes = 0;
        broadcastTip();
    }

    private void broadcastTip() {
        List<String> tips = config.getStringList("tips");
        if (tips.isEmpty() || Bukkit.getOnlinePlayers().isEmpty()) return;
        String line = tips.get(next++ % tips.size());
        for (Player p : Bukkit.getOnlinePlayers()) p.sendMessage(TEXT.deserialize(line));
    }

    void command(CommandSender sender, String[] args) {
        if (!sender.hasPermission("bedwars.admin")) {
            sender.sendMessage(ChatColor.RED + "Khusus admin.");
            return;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "tes" -> {
                if (sender instanceof Player p) greet(p);
                else sender.sendMessage("Cuma buat player.");
            }
            case "tips" -> broadcastTip();
            case "reload" -> {
                reload();
                sender.sendMessage(ChatColor.GREEN + "sambutan.yml dimuat ulang.");
            }
            default -> sender.sendMessage(ChatColor.YELLOW + "/sambutan tes | tips | reload");
        }
    }
}
