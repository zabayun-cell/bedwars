package id.jumpscare;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;

public class Jumpscare extends JavaPlugin implements Listener {

    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("lapindo-jumpscare-pack".getBytes());

    private final Set<UUID> loaded = new HashSet<>();   // players who have the pack loaded
    private final Map<UUID, Long> lastScare = new HashMap<>();
    private File file;
    private YamlConfiguration data;
    private volatile byte[] packHash;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getDataFolder().mkdirs();
        file = new File(getDataFolder(), "jumpscare.yml");
        data = YamlConfiguration.loadConfiguration(file);
        getServer().getPluginManager().registerEvents(this, this);
        fetchPackHash();

        if (getConfig().getBoolean("acak.aktif", false)) {
            long ticks = Math.max(1, getConfig().getLong("acak.jeda-menit", 60)) * 60 * 20;
            Bukkit.getScheduler().runTaskTimer(this, this::randomScare, ticks, ticks);
        }
    }

    // the pack is downloaded once to compute its SHA-1, so if the file on GitHub changes, just restart
    private void fetchPackHash() {
        String url = getConfig().getString("pack-url", "");
        if (url.isBlank()) return;
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                        .connectTimeout(Duration.ofSeconds(15)).build();
                HttpResponse<byte[]> res = client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
                packHash = MessageDigest.getInstance("SHA-1").digest(res.body());
                getLogger().info("Jumpscare pack ready (" + res.body().length / 1024 + " KB).");
                Bukkit.getScheduler().runTask(this, () -> {
                    for (Player p : Bukkit.getOnlinePlayers()) sendPack(p);
                });
            } catch (Exception e) {
                getLogger().warning("Failed to fetch pack from " + url + ": " + e.getMessage()
                        + ". Jumpscare still works, but without the custom image and sound.");
            }
        });
    }

    private void sendPack(Player p) {
        byte[] hash = packHash;
        if (hash == null || isOff(p)) return;
        p.setResourcePack(PACK_ID, getConfig().getString("pack-url"), hash,
                Component.text("Lapindo SMP image and sound pack"), false);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (e.getPlayer().isOnline()) sendPack(e.getPlayer());
        }, 40L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        loaded.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent e) {
        if (!PACK_ID.equals(e.getID())) return;
        UUID id = e.getPlayer().getUniqueId();
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> loaded.add(id);
            case DECLINED, FAILED_DOWNLOAD, FAILED_RELOAD, INVALID_URL, DISCARDED -> loaded.remove(id);
            default -> { }
        }
    }

    // ---------- Jumpscare ----------

    private boolean isOff(Player p) {
        return data.getStringList("off").contains(p.getUniqueId().toString());
    }

    private void setOff(Player p, boolean off) {
        List<String> list = new ArrayList<>(data.getStringList("off"));
        list.remove(p.getUniqueId().toString());
        if (off) list.add(p.getUniqueId().toString());
        data.set("off", list);
        try {
            data.save(file);
        } catch (IOException e) {
            getLogger().severe("Failed to save jumpscare.yml: " + e.getMessage());
        }
    }

    private void scare(Player p) {
        lastScare.put(p.getUniqueId(), System.currentTimeMillis());
        int stay = Math.max(5, getConfig().getInt("tahan-tick", 50));
        if (loaded.contains(p.getUniqueId())) {
            Component image = Component.text("", NamedTextColor.WHITE).font(Key.key("jumpscare", "main"));
            p.showTitle(Title.title(image, Component.empty(),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(stay * 50L), Duration.ofMillis(300))));
            p.playSound(p.getLocation(), "jumpscare:scream", SoundCategory.MASTER, 4f, 1f);
        } else {
            // pack not loaded: simple version
            p.showTitle(Title.title(Component.text("BOO!", NamedTextColor.DARK_RED), Component.empty(),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(stay * 50L), Duration.ofMillis(300))));
            p.playSound(p.getLocation(), Sound.ENTITY_GHAST_SCREAM, SoundCategory.MASTER, 4f, 0.7f);
        }
        p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 60, 0, false, false, false));
    }

    private void randomScare() {
        List<Player> candidates = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isOff(p) && !p.isDead()) candidates.add(p);
        }
        if (candidates.isEmpty()) return;
        scare(candidates.get(new Random().nextInt(candidates.size())));
    }

    // ---------- Command ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (sub.equals("on") || sub.equals("off")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Players only.");
                return true;
            }
            setOff(p, sub.equals("off"));
            p.sendMessage(sub.equals("off")
                    ? ChatColor.GREEN + "Jumpscare turned off for you."
                    : ChatColor.YELLOW + "Jumpscare turned back on for you.");
            if (sub.equals("on")) sendPack(p);
            return true;
        }
        if (!sender.hasPermission("jumpscare.admin")) {
            sender.sendMessage(ChatColor.RED + "Type /jumpscare off to turn jumpscares off for yourself.");
            return true;
        }
        if (sub.isEmpty()) {
            sender.sendMessage(ChatColor.YELLOW + "/jumpscare <player> | test | pack | reload | on | off");
            return true;
        }
        if (sub.equals("reload")) {
            reloadConfig();
            fetchPackHash();
            sender.sendMessage(ChatColor.GREEN + "Config reloaded, pack re-checked.");
            return true;
        }
        if (sub.equals("pack")) {
            if (sender instanceof Player p) {
                if (packHash == null) p.sendMessage(ChatColor.RED + "Pack is not ready yet, check the console.");
                else sendPack(p);
            }
            return true;
        }
        Player target = (sub.equals("tes") || sub.equals("test")) && sender instanceof Player p ? p : Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "That player is not online.");
            return true;
        }
        if (isOff(target) && target != sender) {
            sender.sendMessage(ChatColor.RED + target.getName() + " has turned jumpscares off.");
            return true;
        }
        long wait = lastScare.getOrDefault(target.getUniqueId(), 0L) + 15_000 - System.currentTimeMillis();
        if (wait > 0 && target != sender) {
            sender.sendMessage(ChatColor.RED + "Please wait " + (wait / 1000 + 1) + " more second(s).");
            return true;
        }
        scare(target);
        if (target != sender) {
            sender.sendMessage(ChatColor.GREEN + target.getName() + " got jump-scared."
                    + (loaded.contains(target.getUniqueId()) ? "" : ChatColor.GRAY + " (their pack is not loaded, so they got the basic version)"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        List<String> out = new ArrayList<>(List.of("on", "off"));
        if (sender.hasPermission("jumpscare.admin")) {
            out.addAll(List.of("test", "pack", "reload"));
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(typed));
        return out;
    }
}
