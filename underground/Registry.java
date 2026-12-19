package dev.ugen;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Menyimpan lokasi struktur supaya jarak antar struktur terjaga dan bisa dicari. */
final class Registry {
    record P(String world, String type, int x, int y, int z) {}

    private final Map<String, Map<Long, List<P>>> grid = new HashMap<>();
    private final List<P> all = new ArrayList<>();
    private final File file;
    private boolean dirty;

    Registry(File file) { this.file = file; }

    private static long key(int cx, int cz) { return (((long) cx) << 32) ^ (cz & 0xffffffffL); }
    private static int cell(double v) { return (int) Math.floor(v / 128.0); }

    synchronized void add(P p) {
        all.add(p);
        grid.computeIfAbsent(p.world(), k -> new HashMap<>())
            .computeIfAbsent(key(cell(p.x()), cell(p.z())), k -> new ArrayList<>()).add(p);
        dirty = true;
    }

    synchronized void remove(P p) {
        if (!all.remove(p)) return;
        Map<Long, List<P>> g = grid.get(p.world());
        if (g != null) {
            List<P> l = g.get(key(cell(p.x()), cell(p.z())));
            if (l != null) l.remove(p);
        }
        dirty = true;
    }

    private static int rad(String key) {
        StructureType t = StructureType.byKey(key);
        return t == null ? 0 : Math.max(t.sx, t.sz) / 2;
    }

    /** Jarak dihitung dari tepi struktur (pusat dikurangi radius), supaya struktur raksasa tidak ketimpa. */
    synchronized boolean tooClose(String world, String type, double x, double z, double globalMin, double sameMin, int selfRad) {
        Map<Long, List<P>> g = grid.get(world);
        if (g == null) return false;
        int cr = (int) Math.ceil((Math.max(globalMin, sameMin) + selfRad + 60) / 128.0);
        int cx = cell(x), cz = cell(z);
        for (int dx = -cr; dx <= cr; dx++) {
            for (int dz = -cr; dz <= cr; dz++) {
                List<P> l = g.get(key(cx + dx, cz + dz));
                if (l == null) continue;
                for (P p : l) {
                    double d = Math.hypot(p.x() - x, p.z() - z);
                    double edge = selfRad + rad(p.type());
                    if (d < globalMin + edge) return true;
                    if (p.type().equals(type) && d < sameMin + edge) return true;
                }
            }
        }
        return false;
    }

    synchronized P nearest(String world, double x, double z) {
        P best = null; double bd = Double.MAX_VALUE;
        for (P p : all) {
            if (!p.world().equals(world)) continue;
            double d = Math.hypot(p.x() - x, p.z() - z);
            if (d < bd) { bd = d; best = p; }
        }
        return best;
    }

    synchronized Map<String, Integer> counts() {
        Map<String, Integer> m = new TreeMap<>();
        for (P p : all) m.merge(p.type(), 1, Integer::sum);
        return m;
    }

    synchronized void load() {
        if (!file.exists()) return;
        YamlConfiguration yc = YamlConfiguration.loadConfiguration(file);
        for (String s : yc.getStringList("structures")) {
            String[] a = s.split(",");
            if (a.length != 5) continue;
            try {
                P p = new P(a[0], a[1], Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]));
                all.add(p);
                grid.computeIfAbsent(p.world(), k -> new HashMap<>())
                    .computeIfAbsent(key(cell(p.x()), cell(p.z())), k -> new ArrayList<>()).add(p);
            } catch (NumberFormatException ignored) {}
        }
    }

    synchronized void save() {
        if (!dirty) return;
        YamlConfiguration yc = new YamlConfiguration();
        List<String> lines = new ArrayList<>();
        for (P p : all) lines.add(p.world() + "," + p.type() + "," + p.x() + "," + p.y() + "," + p.z());
        yc.set("structures", lines);
        try { file.getParentFile().mkdirs(); yc.save(file); dirty = false; } catch (IOException ignored) {}
    }
}
