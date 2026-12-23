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
import java.util.concurrent.CompletableFuture;

public final class UndergroundGen extends JavaPlugin implements Listener, TabExecutor {
    private static final StructureType[] ORDER = {
        StructureType.NEST, StructureType.BIG_BASE, StructureType.TNT_FARM, StructureType.IRON_FARM, StructureType.MEGA_CANE, StructureType.MEGA_CROP, StructureType.HALL, StructureType.ARMORY,
        StructureType.FARM_MEGA, StructureType.LIBRARY, StructureType.ARMORY_BASE, StructureType.LIBRARY_BASE,
        StructureType.FARM_BIG, StructureType.RAIDED,
        StructureType.BASE, StructureType.STASH, StructureType.FARM_BASIC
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
        for (StructureType t : ORDER) {
            if (rnd.nextDouble() * 100.0 >= chance.get(t)) continue;
            place(w, cx, cz, t, rnd);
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

    /** Semua blok di area (+1 blok margin) harus padat: tidak ada gua, air, atau lava. */
    private boolean solidBox(World w, int x1, int y1, int z1, int x2, int y2, int z2) {
        if (y1 < w.getMinHeight() || y2 >= w.getMaxHeight()) return false;
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++)
                    if (!w.getBlockAt(x, y, z).getType().isSolid()) return false;
        return true;
    }

    /** Struktur boleh melebar ke chunk lain: chunk yang dibutuhkan di-load dulu secara async. */
    private void place(World w, int cx, int cz, StructureType t, Random rnd) {
        int ox = t.sx <= 14 ? 1 + rnd.nextInt(15 - t.sx) : rnd.nextInt(16);
        int oz = t.sz <= 14 ? 1 + rnd.nextInt(15 - t.sz) : rnd.nextInt(16);
        int wx = cx * 16 + ox, wz = cz * 16 + oz;
        double mx = wx + t.sx / 2.0, mz = wz + t.sz / 2.0;
        if (reg.tooClose(w.getName(), t.key, mx, mz, globalMin, minDist.get(t), Math.max(t.sx, t.sz) / 2)) return;

        // booking lokasi dulu supaya struktur lain tidak numpuk saat chunk masih di-load
        final Registry.P res = new Registry.P(w.getName(), t.key, (int) mx, 0, (int) mz);
        reg.add(res);

        final int minCx = Math.floorDiv(wx - 1, 16), maxCx = Math.floorDiv(wx + t.sx, 16);
        final int minCz = Math.floorDiv(wz - 1, 16), maxCz = Math.floorDiv(wz + t.sz, 16);
        List<CompletableFuture<Chunk>> fs = new ArrayList<>();
        for (int i = minCx; i <= maxCx; i++)
            for (int j = minCz; j <= maxCz; j++) {
                w.addPluginChunkTicket(i, j, this);
                fs.add(w.getChunkAtAsync(i, j, true));
            }
        final long seed = rnd.nextLong();
        CompletableFuture.allOf(fs.toArray(new CompletableFuture[0])).whenComplete((ignored, ex) ->
            Bukkit.getScheduler().runTask(this, () -> {
                try {
                    reg.remove(res);
                    if (ex == null) buildAt(w, t, res, wx, wz, seed);
                } finally {
                    for (int i = minCx; i <= maxCx; i++)
                        for (int j = minCz; j <= maxCz; j++) w.removePluginChunkTicket(i, j, this);
                }
            }));
    }

    private void buildAt(World w, StructureType t, Registry.P res, int wx, int wz, long seed) {
        Random r = new Random(seed);
        for (int attempt = 0; attempt < (t.sx * t.sz > 1200 ? 25 : 12); attempt++) {
            int y = pickY(w, r, t.sy);
            if (!solidBox(w, wx - 1, y - 1, wz - 1, wx + t.sx, y + t.sy, wz + t.sz)) continue;
            int variant = r.nextInt(t.variants);
            Builder b = new Builder(w, wx, y, wz, t.sx, t.sy, t.sz, new Random(r.nextLong()));
            Structures.build(t, variant, b);
            reg.add(new Registry.P(w.getName(), t.key, res.x(), y, res.z()));
            return;
        }
    }

    // ---------- command ----------
    private static final String TYPES = String.join(", ", Arrays.stream(StructureType.values()).map(t -> t.key).toList());

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("ugen.admin")) { s.sendMessage("No permission."); return true; }
        if (a.length == 0) { s.sendMessage("/ugen <spawn <tipe> [varian]|near|list|reload>"); return true; }
        switch (a[0].toLowerCase()) {
            case "reload" -> { loadCfg(); s.sendMessage("Config reloaded."); }
            case "list" -> {
                s.sendMessage("Tipe: " + TYPES);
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
                if (t == null) { s.sendMessage("Tipe: " + TYPES); return true; }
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
