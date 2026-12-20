package id.sb;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.lang.reflect.Method;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class ScoreboardPindo extends JavaPlugin implements Listener {

    private static final ZoneId WIB = ZoneId.of("Asia/Jakarta");
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private static class Board {
        final Scoreboard scoreboard;
        final Objective objective;
        final List<String> last = new ArrayList<>();

        Board(Scoreboard scoreboard, Objective objective) {
            this.scoreboard = scoreboard;
            this.objective = objective;
        }
    }

    private final Map<UUID, Board> boards = new HashMap<>();
    private final Set<UUID> off = new HashSet<>();
    private File offFile;

    private File dailyFile;
    private YamlConfiguration dailyData;
    private long dailyStamp = -1;

    private File chipFile;
    private YamlConfiguration chipData;
    private long chipStamp = -1;

    private Object economy;
    private Method balance;
    private boolean ecoTried;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getDataFolder().mkdirs();
        offFile = new File(getDataFolder(), "mati.yml");
        for (String s : YamlConfiguration.loadConfiguration(offFile).getStringList("mati")) {
            try {
                off.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
            }
        }
        getServer().getPluginManager().registerEvents(this, this);
        long every = Math.max(1, getConfig().getLong("update-detik", 2)) * 20L;
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 40L, every);
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) hide(p);
        boards.clear();
    }

    // ---------- Command ----------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("scoreboard.admin")) {
                sender.sendMessage("§cKamu bukan admin.");
                return true;
            }
            reloadConfig();
            for (Player p : Bukkit.getOnlinePlayers()) hide(p);
            boards.clear();
            sender.sendMessage("§aScoreboard di-reload.");
            return true;
        }
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Hanya untuk pemain.");
            return true;
        }
        if (off.remove(p.getUniqueId())) {
            p.sendMessage("§aScoreboard dihidupkan.");
        } else {
            off.add(p.getUniqueId());
            hide(p);
            p.sendMessage("§eScoreboard dimatikan. Ketik /sb lagi buat menghidupkan.");
        }
        saveOff();
        return true;
    }

    private void saveOff() {
        YamlConfiguration y = new YamlConfiguration();
        List<String> list = new ArrayList<>();
        for (UUID u : off) list.add(u.toString());
        y.set("mati", list);
        try {
            y.save(offFile);
        } catch (Exception e) {
            getLogger().warning("Gagal simpan mati.yml: " + e.getMessage());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        boards.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (e.getPlayer().isOnline()) update(e.getPlayer());
        }, 20L);
    }

    // ---------- Tampilan ----------

    private void hide(Player p) {
        boards.remove(p.getUniqueId());
        if (p.isOnline()) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (off.contains(p.getUniqueId())) continue;
            try {
                update(p);
            } catch (Exception e) {
                getLogger().warning("Scoreboard error untuk " + p.getName() + ": " + e);
            }
        }
    }

    private void update(Player p) {
        List<String> template = getConfig().getStringList("baris");
        if (template.size() > 15) template = template.subList(0, 15);
        int n = template.size();

        Board b = boards.get(p.getUniqueId());
        if (b == null || b.last.size() != n) {
            Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = sb.registerNewObjective("pindo", Criteria.DUMMY, Component.text("x"));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            for (int i = 0; i < n; i++) {
                String entry = "§" + Integer.toHexString(i);
                Team t = sb.registerNewTeam("l" + i);
                t.addEntry(entry);
                o.getScore(entry).setScore(n - i);
            }
            b = new Board(sb, o);
            for (int i = 0; i < n; i++) b.last.add("");
            boards.put(p.getUniqueId(), b);
            p.setScoreboard(sb);
        }
        if (p.getScoreboard() != b.scoreboard) p.setScoreboard(b.scoreboard);

        b.objective.displayName(LEGACY.deserialize(getConfig().getString("judul", "&6&lSMP")));

        Map<String, String> vars = values(p);
        for (int i = 0; i < n; i++) {
            String text = template.get(i);
            for (Map.Entry<String, String> en : vars.entrySet()) text = text.replace("{" + en.getKey() + "}", en.getValue());
            if (text.equals(b.last.get(i))) continue;
            b.last.set(i, text);
            Team t = b.scoreboard.getTeam("l" + i);
            if (t != null) t.prefix(LEGACY.deserialize(text));
        }
    }

    // ---------- Data ----------

    private Map<String, String> values(Player p) {
        Map<String, String> m = new HashMap<>();
        m.put("pemain", p.getName());
        m.put("rank", rank(p));
        m.put("uang", money(p));
        m.put("chip", String.valueOf(chip(p)));
        m.put("kill", String.valueOf(p.getStatistic(Statistic.PLAYER_KILLS)));
        m.put("mati", String.valueOf(p.getStatistic(Statistic.DEATHS)));
        m.put("online", String.valueOf(Bukkit.getOnlinePlayers().size()));
        m.put("jam", LocalTime.now(WIB).format(DateTimeFormatter.ofPattern("HH:mm")));
        String today = LocalDate.now(WIB).toString();
        YamlConfiguration d = daily();
        String base = "players." + p.getUniqueId();
        boolean claimed = d != null && today.equals(d.getString(base + ".terakhir"));
        m.put("daily", d == null ? "&7-" : claimed ? "&aSudah diambil" : "&cBelum diambil");
        int sec = 0;
        if (d != null && today.equals(d.getString(base + ".main.tanggal"))) sec = d.getInt(base + ".main.detik");
        m.put("main", sec / 3600 + "j " + sec % 3600 / 60 + "m");
        return m;
    }

    private String rank(Player p) {
        List<Map<?, ?>> list = getConfig().getMapList("rank");
        for (Map<?, ?> r : list) {
            Object izin = r.get("izin"), nama = r.get("nama");
            if (izin == null || nama == null) continue;
            String key = izin.toString();
            boolean ok = key.equalsIgnoreCase("op") ? p.isOp() : p.hasPermission(key);
            if (ok) return nama.toString();
        }
        return getConfig().getString("rank-default", "MEMBER");
    }

    private int chip(Player p) {
        if (chipFile == null) chipFile = new File(getDataFolder().getParentFile(), "BedWarsSimple/chip.yml");
        if (!chipFile.exists()) return 0;
        long stamp = chipFile.lastModified();
        if (chipData == null || stamp != chipStamp) {
            chipData = YamlConfiguration.loadConfiguration(chipFile);
            chipStamp = stamp;
        }
        return chipData.getInt("players." + p.getUniqueId() + ".chip");
    }

    private YamlConfiguration daily() {
        if (dailyFile == null) dailyFile = new File(getDataFolder().getParentFile(), "DailyReward/data.yml");
        if (!dailyFile.exists()) return null;
        long stamp = dailyFile.lastModified();
        if (dailyData == null || stamp != dailyStamp) {
            dailyData = YamlConfiguration.loadConfiguration(dailyFile);
            dailyStamp = stamp;
        }
        return dailyData;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private String money(Player p) {
        try {
            if (!ecoTried) {
                ecoTried = true;
                Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
                if (vault != null) {
                    Class<?> cls = vault.getClass().getClassLoader().loadClass("net.milkbowl.vault.economy.Economy");
                    RegisteredServiceProvider rsp = getServer().getServicesManager().getRegistration((Class) cls);
                    if (rsp != null) {
                        economy = rsp.getProvider();
                        balance = cls.getMethod("getBalance", OfflinePlayer.class);
                    }
                }
            }
            if (economy == null) {
                ecoTried = false;
                return "-";
            }
            double v = (double) balance.invoke(economy, p);
            NumberFormat nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("id-ID"));
            nf.setMaximumFractionDigits(2);
            nf.setMinimumFractionDigits(0);
            return nf.format(v);
        } catch (Throwable t) {
            return "-";
        }
    }
}
