package id.bedwars;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Kepala pemain yang dibunuh pemain lain. Skin Bedrock (Floodgate) diambil dari API Geyser. */
class Heads implements Listener {

    private static final Pattern VALUE = Pattern.compile("\"value\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern SIGNATURE = Pattern.compile("\"signature\"\\s*:\\s*\"([^\"]+)\"");

    private final BedWars plugin;
    private final Map<UUID, String[]> bedrockSkins = new ConcurrentHashMap<>(); // uuid -> [value, signature]
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    Heads(BedWars plugin) {
        this.plugin = plugin;
    }

    void enable() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getOnlinePlayers().forEach(this::fetchBedrockSkin);
    }

    private boolean bedrock(Player p) {
        return p.getUniqueId().getMostSignificantBits() == 0; // UUID buatan Floodgate
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        fetchBedrockSkin(e.getPlayer());
    }

    // skin diambil saat login, jadi saat mati tinggal dipakai
    private void fetchBedrockSkin(Player p) {
        if (!bedrock(p)) return;
        UUID id = p.getUniqueId();
        long xuid = id.getLeastSignificantBits();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                HttpResponse<String> res = client.send(HttpRequest.newBuilder(URI.create("https://api.geysermc.org/v2/skin/" + Long.toUnsignedString(xuid)))
                        .timeout(Duration.ofSeconds(15)).build(), HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() != 200) return;
                Matcher value = VALUE.matcher(res.body()), signature = SIGNATURE.matcher(res.body());
                if (value.find() && signature.find()) bedrockSkins.put(id, new String[]{value.group(1), signature.group(1)});
            } catch (Exception ignored) {
                // gagal = kepala pakai skin bawaan
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity(), killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) return;
        if (plugin.isBusy(victim.getUniqueId()) || plugin.isBusy(killer.getUniqueId())) return;
        int chance = plugin.getConfig().getInt("kepala-peluang", 100);
        if (chance < 100 && Math.random() * 100 >= chance) return;
        victim.getWorld().dropItemNaturally(victim.getLocation(), head(victim, killer));
    }

    private ItemStack head(Player victim, Player killer) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        PlayerProfile profile = victim.getPlayerProfile();
        String[] skin = bedrockSkins.get(victim.getUniqueId());
        if (skin != null) {
            profile = Bukkit.createProfile(victim.getUniqueId(), victim.getName());
            profile.setProperty(new ProfileProperty("textures", skin[0], skin[1]));
        }
        meta.setPlayerProfile(profile);
        meta.setDisplayName(ChatColor.YELLOW + "Kepala " + victim.getName());
        int value = plugin.chip.headValue(victim.getUniqueId());
        List<String> lore = new ArrayList<>();
        lore.add(ChatColor.GRAY + "Dibunuh oleh " + killer.getName());
        lore.add(value > 0 ? ChatColor.GOLD + "Nilai: " + value + " Chip (/tukarkepala)" : ChatColor.DARK_GRAY + "Tidak bernilai (korban sama < 1 jam)");
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(plugin.chip.valueKey, PersistentDataType.INTEGER, value);
        meta.getPersistentDataContainer().set(plugin.chip.victimKey, PersistentDataType.STRING, victim.getUniqueId().toString());
        item.setItemMeta(meta);
        return item;
    }
}
