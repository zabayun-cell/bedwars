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
        c.set("subjudul", "&eWelcome, {pemain}!");
        c.set("pesan-masuk", List.of(
                "&7&m                              ",
                "&6&lWelcome to Lapindo SMP, {pemain}!",
                "&e/minigames &7- play mini games",
                "&e/kit &7- claim a free kit",
                "&7&m                              "));
        c.set("jeda-tips-menit", 5);
        c.set("tips", List.of(
                "&6[Tip] &fType &e/kit &fto claim a free kit every day!",
                "&6[Tip] &fBored? Type &e/minigames &fto play with friends.",
                "&6[Tip] &fThe &bPindo+ &fand &6Pindo++ &franks get special kits and can fly.",
                "&6[Tip] &fSee the server champions at &e/leaderboard&f.",
                "&6[Tip] &fDon't forget to join the random SMP events, they can start any time!"));
        try {
            c.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to create sambutan.yml: " + e.getMessage());
        }
    }

    void reload() {
        config = YamlConfiguration.loadConfiguration(file);
    }

    private String fill(String text, Player p) {
        return text.replace("{pemain}", p.getName()).replace("{player}", p.getName());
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
            sender.sendMessage(ChatColor.RED + "Admins only.");
            return;
        }
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "tes", "test" -> {
                if (sender instanceof Player p) greet(p);
                else sender.sendMessage("Players only.");
            }
            case "tips" -> broadcastTip();
            case "reload" -> {
                reload();
                sender.sendMessage(ChatColor.GREEN + "sambutan.yml reloaded.");
            }
            default -> sender.sendMessage(ChatColor.YELLOW + "/sambutan test | tips | reload");
        }
    }
}
