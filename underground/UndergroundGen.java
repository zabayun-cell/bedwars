package dev.ugen;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.*;

public final class UndergroundGen extends JavaPlugin implements Listener, TabExecutor {
    private static final StructureType[] ORDER = {
        StructureType.FARM_MEGA, StructureType.FARM_BIG, StructureType.BASE, StructureType.STASH, StructureType.FARM_BASIC
    };

    private Registry reg;
    private Set<String> worlds = new HashSet<>();
    private final Map<StructureType, Double> chance = new EnumMap<>(StructureType.class);
    private final Map<StructureType, Double> minDist = new EnumMap<>(StructureType.class);
    private double globalMin, randomChance;
    private int centerY, spread, margin, maxY;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadCfg();
        reg = new Registry(new File(getDataFolder(), "structures.yml"));
        reg.load();
        getServer().getPluginManager().registerEvents(this, this);
        PluginCommand pc = getCommand("ugen");
        if (pc != null) { pc.setExecutor(this); pc.setTabCompleter(this); }
        Bukkit.getScheduler().runTaskTimer(this, () -> reg.save(), 6000L, 6000L);
    }

    @Override
    public void onDisable() { if (reg != null) reg.save(); }

    private void loadCfg() {
        reloadConfig();
        FileConfiguration c = getConfig();
        worlds = new HashSet<>(c.getStringList("enabled-worlds"));
        globalMin = c.getDouble("global-min-distance", 40);
        centerY = c.getInt("depth.center-y", -40);
        spread = c.getInt("depth.spread", 14);
        randomChance = c.getDouble("depth.random-chance", 0.35);
        margin = c.getInt("depth.min-above-bedrock", 6);
        maxY = c.getInt("depth.max-y", 40);
        for (StructureType t : StructureType.values()) {
            chance.put(t, c.getDouble("structures." + t.key + ".chance", 1.0));
            minDist.put(t, c.getDouble("structures." + t.key + ".min-distance", 64));
        }
    }

    // ---------- auto-generate ----------
    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        if (!e.isNewChunk()) return;
        World w = e.getWorld();
        if (!worlds.contains(w.getName()) || w.getEnvironment() != World.Environment.NORMAL) return;
        int cx = e.getChunk().getX(), cz = e.getChunk().getZ();
        Bukkit.getScheduler().runTask(this, () -> tryGenerate(w, cx, cz));
    }

    private void tryGenerate(World w, int cx, int cz) {
        Random rnd = new Random(w.getSeed() * 31L + cx * 341873128712L + cz * 132897987541L);
        Chunk chunk = null;
        for (StructureType t : ORDER) {
            if (rnd.nextDouble() * 100.0 >= chance.get(t)) continue;
            if (chunk == null) chunk = w.getChunkAt(cx, cz);
            place(w, chunk, t, rnd);
        }
    }

    private int pickY(World w, Random r, int h) {
        int lo = w.getMinHeight() + margin;
        int hi = Math.min(maxY, w.getMaxHeight() - 10) - h;
        if (hi < lo) return lo;
        int y = r.nextDouble() < randomChance
            ? lo + r.nextInt(hi - lo + 1)
            : (int) Math.round(centerY + r.nextGaussian() * spread);
        return Math.max(lo, Math.min(hi, y));
    }

    /** Semua blok di area struktur (+1 blok margin) harus padat: tidak ada gua, air, atau lava. */
    private boolean solidBox(World w, ChunkSnapshot s, int x1, int y1, int z1, int x2, int y2, int z2) {
        if (y1 < w.getMinHeight() || y2 >= w.getMaxHeight()) return false;
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++)
                    if (!s.getBlockType(x, y, z).isSolid()) return false;
        return true;
    }

    private boolean place(World w, Chunk chunk, StructureType t, Random rnd) {
        int cx = chunk.getX(), cz = chunk.getZ();
        int ox = 1 + rnd.nextInt(15 - t.sx), oz = 1 + rnd.nextInt(15 - t.sz);
        int wx = cx * 16 + ox, wz = cz * 16 + oz;
        double mx = wx + t.sx / 2.0, mz = wz + t.sz / 2.0;
        if (reg.tooClose(w.getName(), t.key, mx, mz, globalMin, minDist.get(t))) return false;

        ChunkSnapshot snap = chunk.getChunkSnapshot(false, false, false);
        for (int attempt = 0; attempt < 8; attempt++) {
            int y = pickY(w, rnd, t.sy);
            if (!solidBox(w, snap, ox - 1, y - 1, oz - 1, ox + t.sx, y + t.sy, oz + t.sz)) continue;
            int variant = rnd.nextInt(t.variants);
            Builder b = new Builder(w, wx, y, wz, t.sx, t.sy, t.sz, new Random(rnd.nextLong()));
            Structures.build(t, variant, b);
            reg.add(new Registry.P(w.getName(), t.key, (int) mx, y, (int) mz));
            return true;
        }
        return false;
    }

    // ---------- command ----------
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("ugen.admin")) { s.sendMessage("No permission."); return true; }
        if (a.length == 0) { s.sendMessage("/ugen <spawn <tipe> [varian]|near|list|reload>"); return true; }
        switch (a[0].toLowerCase()) {
            case "reload" -> { loadCfg(); s.sendMessage("Config reloaded."); }
            case "list" -> {
                s.sendMessage("Tipe: farm_basic, farm_big, farm_mega, stash, base");
                s.sendMessage("Total struktur: " + reg.counts());
            }
            case "near" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Player only."); return true; }
                Registry.P n = reg.nearest(p.getWorld().getName(), p.getX(), p.getZ());
                s.sendMessage(n == null ? "Belum ada struktur." : "Terdekat: " + n.type() + " di " + n.x() + ", " + n.y() + ", " + n.z());
            }
            case "spawn" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Player only."); return true; }
                StructureType t = a.length > 1 ? StructureType.byKey(a[1]) : null;
                if (t == null) { s.sendMessage("Tipe: farm_basic, farm_big, farm_mega, stash, base"); return true; }
                int v = new Random().nextInt(t.variants);
                if (a.length > 2) {
                    try { v = Math.max(1, Math.min(t.variants, Integer.parseInt(a[2]))) - 1; }
                    catch (NumberFormatException ex) { s.sendMessage("Varian harus angka 1-" + t.variants); return true; }
                }
                Location l = p.getLocation();
                World w = p.getWorld();
                int y = Math.max(w.getMinHeight() + 2, l.getBlockY() - t.sy - 2);
                Builder b = new Builder(w, l.getBlockX() - t.sx / 2, y, l.getBlockZ() - t.sz / 2, t.sx, t.sy, t.sz, new Random());
                Structures.build(t, v, b);
                reg.add(new Registry.P(w.getName(), t.key, l.getBlockX(), y, l.getBlockZ()));
                s.sendMessage(t.key + " varian " + (v + 1) + " dibuat di bawah kamu (Y " + y + ").");
            }
            default -> s.sendMessage("/ugen <spawn|near|list|reload>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.addAll(List.of("spawn", "near", "list", "reload"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("spawn"))
            for (StructureType t : StructureType.values()) out.add(t.key);
        out.removeIf(x -> !x.startsWith(a[a.length - 1].toLowerCase()));
        return out;
    }
}
