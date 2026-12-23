package dev.ugen;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Villager;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Random;

/** Helper untuk membangun struktur dengan koordinat lokal (0,0,0 = pojok struktur). */
final class Builder {
    final World w;
    final int ox, oy, oz, sx, sy, sz;
    final Random r;

    Builder(World w, int ox, int oy, int oz, int sx, int sy, int sz, Random r) {
        this.w = w; this.ox = ox; this.oy = oy; this.oz = oz; this.sx = sx; this.sy = sy; this.sz = sz; this.r = r;
    }

    /** Builder untuk sub-area di dalam area ini. */
    Builder sub(int dx, int dy, int dz, int nsx, int nsy, int nsz) {
        return new Builder(w, ox + dx, oy + dy, oz + dz, nsx, nsy, nsz, r);
    }

    Block at(int x, int y, int z) { return w.getBlockAt(ox + x, oy + y, oz + z); }

    void set(int x, int y, int z, Material m) { at(x, y, z).setType(m, false); }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, m);
    }

    /** Kotak berongga: tiap blok hanya ditulis sekali (hemat untuk struktur besar). */
    void shell(Material wall, Material floor, Material ceil) {
        for (int x = 0; x < sx; x++)
            for (int z = 0; z < sz; z++) { set(x, 0, z, floor); set(x, sy - 1, z, ceil); }
        for (int y = 1; y < sy - 1; y++) {
            for (int x = 0; x < sx; x++) { set(x, y, 0, wall); set(x, y, sz - 1, wall); }
            for (int z = 1; z < sz - 1; z++) { set(0, y, z, wall); set(sx - 1, y, z, wall); }
        }
        fill(1, 1, 1, sx - 2, sy - 2, sz - 2, Material.AIR);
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

    /** Lubang bulat (bekas ledakan), tidak keluar dari kotak ini. */
    void carve(int cx, int cy, int cz, double rad) {
        int r0 = (int) Math.ceil(rad);
        for (int x = -r0; x <= r0; x++)
            for (int y = -r0; y <= r0; y++)
                for (int z = -r0; z <= r0; z++) {
                    if (x * x + y * y + z * z > rad * rad) continue;
                    int px = cx + x, py = cy + y, pz = cz + z;
                    if (px < 0 || py < 0 || pz < 0 || px >= sx || py >= sy || pz >= sz) continue;
                    set(px, py, pz, Material.AIR);
                }
    }

    void glow(int n) {
        for (int i = 0; i < n; i++) set(1 + r.nextInt(sx - 2), sy - 1, 1 + r.nextInt(sz - 2), Material.GLOWSTONE);
    }

    Inventory container(int x, int y, int z, Material m, BlockFace face, String table, int minRolls, int maxRolls) {
        Block b = at(x, y, z);
        b.setType(m, false);
        BlockData d = b.getBlockData();
        if (d instanceof Directional dir && dir.getFaces().contains(face)) {
            dir.setFacing(face);
            b.setBlockData(dir, false);
        }
        if (b.getState() instanceof Container c) {
            Loot.fill(c.getInventory(), table, minRolls, maxRolls, r);
            return c.getInventory();
        }
        return null;
    }

    /** Item frame di blok (x,y,z), menempel ke blok di belakang arah 'face'. */
    void frame(int x, int y, int z, BlockFace face, Material item) {
        Location l = new Location(w, ox + x, oy + y, oz + z);
        w.spawn(l, ItemFrame.class, f -> {
            f.setFacingDirection(face, true);
            f.setItem(new ItemStack(item));
            f.setPersistent(true);
        });
    }

    /** Armor stand memakai gear bekas pakai: gear = {helm, chest, legs, boots, tangan}. */
    void armorStand(int x, int y, int z, float yaw, Material[] gear) {
        Location l = new Location(w, ox + x + 0.5, oy + y, oz + z + 0.5, yaw, 0f);
        w.spawn(l, ArmorStand.class, a -> {
            a.setArms(true);
            a.setBasePlate(false);
            a.setPersistent(true);
            EntityEquipment eq = a.getEquipment();
            if (eq == null) return;
            if (gear[0] != null) eq.setHelmet(Loot.makeItem(gear[0], 1, r, false));
            if (gear[1] != null) eq.setChestplate(Loot.makeItem(gear[1], 1, r, false));
            if (gear[2] != null) eq.setLeggings(Loot.makeItem(gear[2], 1, r, false));
            if (gear[3] != null) eq.setBoots(Loot.makeItem(gear[3], 1, r, false));
            if (gear[4] != null) eq.setItemInMainHand(Loot.makeItem(gear[4], 1, r, false));
        });
    }

    private Block put(int x, int y, int z, Material m, BlockFace face) {
        Block b = at(x, y, z);
        b.setType(m, false);
        if (face != null && b.getBlockData() instanceof Directional d && d.getFaces().contains(face)) {
            d.setFacing(face);
            b.setBlockData(d, false);
        }
        return b;
    }

    /** Blok berarah (piston, observer, hopper, dispenser). */
    void dir(int x, int y, int z, Material m, BlockFace face) { put(x, y, z, m, face); }

    /** Container berisi satu jenis item saja; mengembalikan jenis item (untuk item frame). */
    Material stockContainer(int x, int y, int z, Material m, BlockFace face, String table) {
        Block b = put(x, y, z, m, face);
        if (b.getState() instanceof Container c) return Loot.fillUniform(c.getInventory(), table, r);
        return null;
    }

    /** Container berisi item tertentu saja. */
    void stock(int x, int y, int z, Material m, BlockFace face, Material item) {
        Block b = put(x, y, z, m, face);
        if (b.getState() instanceof Container c) Loot.fillWith(c.getInventory(), item, r);
    }

    void button(int x, int y, int z) {
        Block b = at(x, y, z);
        b.setType(Material.STONE_BUTTON, false);
        if (b.getBlockData() instanceof Switch s) {
            s.setFace(Switch.Face.FLOOR);
            b.setBlockData(s, false);
        }
    }

    /** Mesin regear: 4 dispenser berisi armor menghadap satu titik berdiri, masing-masing dengan tombol. */
    void regear(int cx, int cz, String tier) {
        String[] parts = { "_HELMET", "_CHESTPLATE", "_LEGGINGS", "_BOOTS" };
        BlockFace[] faces = { BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST };
        int[][] off = { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } };
        for (int i = 0; i < 4; i++) {
            int px = cx + off[i][0], pz = cz + off[i][1];
            Block d = put(px, 1, pz, Material.DISPENSER, faces[i]);
            Material piece = Material.valueOf(tier + parts[i]);
            if (d.getState() instanceof Container c)
                for (int s = 0; s < 3; s++) c.getInventory().setItem(s, Loot.makeItem(piece, 1, r, false));
            button(px, 2, pz);
        }
        set(cx, 1, cz, Material.LIGHT_BLUE_CARPET);
    }

    /** Dispenser berisi n item (mis. TNT minecart). */
    void dispenser(int x, int y, int z, BlockFace face, Material item, int n) {
        Block d = put(x, y, z, Material.DISPENSER, face);
        if (d.getState() instanceof Container c)
            for (int i = 0; i < n && i < c.getInventory().getSize(); i++) c.getInventory().setItem(i, new ItemStack(item, 1));
    }

    /** Spawn entity lewat nama registry (mis. "tnt_minecart"); dilewati bila tidak ada. */
    void mobKey(int x, int y, int z, String key) {
        EntityType t = org.bukkit.Registry.ENTITY_TYPE.get(NamespacedKey.minecraft(key));
        if (t != null) mob(x, y, z, t);
    }

    /** Kasur dua blok: kaki di (x,z), kepala satu blok ke arah 'face'. */
    void bed(int x, int y, int z, BlockFace face, Material bedMat) {
        Block foot = at(x, y, z), head = at(x + face.getModX(), y, z + face.getModZ());
        foot.setType(bedMat, false);
        head.setType(bedMat, false);
        if (foot.getBlockData() instanceof Bed f) { f.setPart(Bed.Part.FOOT); f.setFacing(face); foot.setBlockData(f, false); }
        if (head.getBlockData() instanceof Bed h) { h.setPart(Bed.Part.HEAD); h.setFacing(face); head.setBlockData(h, false); }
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
