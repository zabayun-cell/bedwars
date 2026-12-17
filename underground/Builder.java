package dev.ugen;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Villager;

import java.util.Random;

/** Helper untuk membangun struktur dengan koordinat lokal (0,0,0 = pojok struktur). */
final class Builder {
    final World w;
    final int ox, oy, oz, sx, sy, sz;
    final Random r;

    Builder(World w, int ox, int oy, int oz, int sx, int sy, int sz, Random r) {
        this.w = w; this.ox = ox; this.oy = oy; this.oz = oz; this.sx = sx; this.sy = sy; this.sz = sz; this.r = r;
    }

    Block at(int x, int y, int z) { return w.getBlockAt(ox + x, oy + y, oz + z); }

    void set(int x, int y, int z, Material m) { at(x, y, z).setType(m, false); }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, m);
    }

    void shell(Material wall, Material floor, Material ceil) {
        fill(0, 0, 0, sx - 1, sy - 1, sz - 1, wall);
        fill(1, 1, 1, sx - 2, sy - 2, sz - 2, Material.AIR);
        fill(0, 0, 0, sx - 1, 0, sz - 1, floor);
        fill(0, sy - 1, 0, sx - 1, sy - 1, sz - 1, ceil);
    }

    /** Ganti sebagian blok 'from' jadi 'to' secara acak (lumut / retak). */
    void weather(Material from, Material to, double p) {
        for (int x = 0; x < sx; x++)
            for (int y = 0; y < sy; y++)
                for (int z = 0; z < sz; z++) {
                    Block b = at(x, y, z);
                    if (b.getType() == from && r.nextDouble() < p) b.setType(to, false);
                }
    }

    void glow(int n) {
        for (int i = 0; i < n; i++) set(1 + r.nextInt(sx - 2), sy - 1, 1 + r.nextInt(sz - 2), Material.GLOWSTONE);
    }

    void container(int x, int y, int z, Material m, BlockFace face, String table, int minRolls, int maxRolls) {
        Block b = at(x, y, z);
        b.setType(m, false);
        BlockData d = b.getBlockData();
        if (d instanceof Directional dir && dir.getFaces().contains(face)) {
            dir.setFacing(face);
            b.setBlockData(dir, false);
        }
        if (b.getState() instanceof Container c) Loot.fill(c.getInventory(), table, minRolls, maxRolls, r);
    }

    void spawner(int x, int y, int z, EntityType t) {
        Block b = at(x, y, z);
        b.setType(Material.SPAWNER, false);
        if (b.getState() instanceof CreatureSpawner cs) {
            cs.setSpawnedType(t);
            cs.update(true, false);
        }
    }

    void crop(int x, int y, int z, Material m) {
        Block b = at(x, y, z);
        b.setType(m, false);
        if (b.getBlockData() instanceof Ageable a) {
            a.setAge(a.getMaximumAge());
            b.setBlockData(a, false);
        }
    }

    void farmland(int x, int y, int z) {
        Block b = at(x, y, z);
        b.setType(Material.FARMLAND, false);
        if (b.getBlockData() instanceof Farmland f) {
            f.setMoisture(f.getMaximumMoisture());
            b.setBlockData(f, false);
        }
    }

    /** Lapisan kebun: tiap 3 baris z, 2 baris tanaman + 1 baris air. fy = Y farmland. */
    void cropLayer(int fy, int x1, int x2, int z1, int z2, Material... crops) {
        for (int z = z1; z <= z2; z++) {
            boolean water = (z - z1) % 3 == 2;
            Material crop = crops[r.nextInt(crops.length)];
            for (int x = x1; x <= x2; x++) {
                if (water) set(x, fy, z, Material.WATER);
                else { farmland(x, fy, z); crop(x, fy + 1, z, crop); }
            }
        }
    }

    void mob(int x, int y, int z, EntityType t) {
        Entity e = w.spawnEntity(new Location(w, ox + x + 0.5, oy + y, oz + z + 0.5), t);
        e.setPersistent(true);
        if (e instanceof LivingEntity l) l.setRemoveWhenFarAway(false);
        if (e instanceof Villager v) v.setProfession(Villager.Profession.FARMER);
    }
}
