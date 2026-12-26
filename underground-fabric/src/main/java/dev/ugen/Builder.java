package dev.ugen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Collections;
import java.util.Random;

/** Helper untuk membangun struktur dengan koordinat lokal (0,0,0 = pojok struktur). */
final class Builder {
    /** Kirim ke client, tanpa update tetangga/bentuk (setara setType(m, false)). */
    private static final int FLAGS = net.minecraft.world.level.block.Block.UPDATE_CLIENTS
        | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE
        | net.minecraft.world.level.block.Block.UPDATE_SUPPRESS_DROPS;

    final ServerLevel w;
    final int ox, oy, oz, sx, sy, sz;
    final Random r;

    Builder(ServerLevel w, int ox, int oy, int oz, int sx, int sy, int sz, Random r) {
        this.w = w; this.ox = ox; this.oy = oy; this.oz = oz; this.sx = sx; this.sy = sy; this.sz = sz; this.r = r;
        Loot.registries = w.registryAccess();
    }

    Builder sub(int dx, int dy, int dz, int nsx, int nsy, int nsz) {
        return new Builder(w, ox + dx, oy + dy, oz + dz, nsx, nsy, nsz, r);
    }

    private BlockPos pos(int x, int y, int z) { return new BlockPos(ox + x, oy + y, oz + z); }
    private BlockState get(int x, int y, int z) { return w.getBlockState(pos(x, y, z)); }
    private void put(int x, int y, int z, BlockState s) { w.setBlock(pos(x, y, z), s, FLAGS); }

    boolean isAir(int x, int y, int z) { return get(x, y, z).isAir(); }

    void set(int x, int y, int z, Material m) { put(x, y, z, m.block().defaultBlockState()); }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, m);
    }

    void shell(Material wall, Material floor, Material ceil) {
        for (int x = 0; x < sx; x++)
            for (int z = 0; z < sz; z++) { set(x, 0, z, floor); set(x, sy - 1, z, ceil); }
        for (int y = 1; y < sy - 1; y++) {
            for (int x = 0; x < sx; x++) { set(x, y, 0, wall); set(x, y, sz - 1, wall); }
            for (int z = 1; z < sz - 1; z++) { set(0, y, z, wall); set(sx - 1, y, z, wall); }
        }
        fill(1, 1, 1, sx - 2, sy - 2, sz - 2, Material.AIR);
    }

    void weather(Material from, Material to, double p) {
        for (int x = 0; x < sx; x++)
            for (int y = 0; y < sy; y++)
                for (int z = 0; z < sz; z++)
                    if (get(x, y, z).is(from.block()) && r.nextDouble() < p) set(x, y, z, to);
    }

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

    /** Pasang blok, lalu hadapkan ke 'face' kalau blok itu mendukung arah tersebut. */
    private void place(int x, int y, int z, Material m, BlockFace face) {
        BlockState s = m.block().defaultBlockState();
        if (face != null) {
            if (s.hasProperty(BlockStateProperties.FACING)) s = s.setValue(BlockStateProperties.FACING, face.dir);
            else if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && face.dir.getAxis().isHorizontal())
                s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, face.dir);
            else if (s.hasProperty(BlockStateProperties.FACING_HOPPER) && face != BlockFace.UP)
                s = s.setValue(BlockStateProperties.FACING_HOPPER, face.dir);
        }
        put(x, y, z, s);
    }

    private Container inv(int x, int y, int z) {
        return w.getBlockEntity(pos(x, y, z)) instanceof Container c ? c : null;
    }

    Container container(int x, int y, int z, Material m, BlockFace face, String table, int minRolls, int maxRolls) {
        place(x, y, z, m, face);
        Container c = inv(x, y, z);
        if (c != null) { Loot.fill(c, table, minRolls, maxRolls, r); c.setChanged(); }
        return c;
    }

    void frame(int x, int y, int z, BlockFace face, Material item) {
        ItemFrame f = new ItemFrame(w, pos(x, y, z), face.dir);
        f.setItem(new ItemStack(item.item()), false);
        w.addFreshEntity(f);
    }

    void armorStand(int x, int y, int z, float yaw, Material[] gear) {
        ArmorStand a = new ArmorStand(w, ox + x + 0.5, oy + y, oz + z + 0.5);
        a.snapTo(ox + x + 0.5, oy + y, oz + z + 0.5, yaw, 0f);
        a.setShowArms(true);
        a.setNoBasePlate(true);
        EquipmentSlot[] slots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND };
        for (int i = 0; i < slots.length; i++)
            if (gear[i] != null) a.setItemSlot(slots[i], Loot.makeItem(gear[i], 1, r, false));
        w.addFreshEntity(a);
    }

    void dir(int x, int y, int z, Material m, BlockFace face) { place(x, y, z, m, face); }

    Material stockContainer(int x, int y, int z, Material m, BlockFace face, String table) {
        place(x, y, z, m, face);
        Container c = inv(x, y, z);
        if (c == null) return null;
        Material item = Loot.fillUniform(c, table, r);
        c.setChanged();
        return item;
    }

    void stock(int x, int y, int z, Material m, BlockFace face, Material item) {
        place(x, y, z, m, face);
        Container c = inv(x, y, z);
        if (c != null) { Loot.fillWith(c, item, r); c.setChanged(); }
    }

    void button(int x, int y, int z) {
        put(x, y, z, Material.STONE_BUTTON.block().defaultBlockState()
            .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
    }

    void regear(int cx, int cz, String tier) {
        String[] parts = { "_HELMET", "_CHESTPLATE", "_LEGGINGS", "_BOOTS" };
        BlockFace[] faces = { BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST };
        int[][] off = { { 0, -1 }, { 1, 0 }, { 0, 1 }, { -1, 0 } };
        for (int i = 0; i < 4; i++) {
            int px = cx + off[i][0], pz = cz + off[i][1];
            place(px, 1, pz, Material.DISPENSER, faces[i]);
            Material piece = Material.valueOf(tier + parts[i]);
            Container c = inv(px, 1, pz);
            if (c != null) {
                for (int s = 0; s < 3; s++) c.setItem(s, Loot.makeItem(piece, 1, r, false));
                c.setChanged();
            }
            button(px, 2, pz);
        }
        set(cx, 1, cz, Material.LIGHT_BLUE_CARPET);
    }

    void dispenser(int x, int y, int z, BlockFace face, Material item, int n) {
        place(x, y, z, Material.DISPENSER, face);
        Container c = inv(x, y, z);
        if (c == null) return;
        for (int i = 0; i < n && i < c.getContainerSize(); i++) c.setItem(i, new ItemStack(item.item(), 1));
        c.setChanged();
    }

    void mobKey(int x, int y, int z, String key) {
        BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.withDefaultNamespace(key))
            .ifPresent(t -> spawn(x, y, z, t));
    }

    void bed(int x, int y, int z, BlockFace face, Material bedMat) {
        BlockState s = bedMat.block().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, face.dir);
        put(x, y, z, s.setValue(BedBlock.PART, BedPart.FOOT));
        put(x + face.getModX(), y, z + face.getModZ(), s.setValue(BedBlock.PART, BedPart.HEAD));
    }

    private static net.minecraft.world.entity.EntityType<?> type(EntityType t) {
        return BuiltInRegistries.ENTITY_TYPE.getValue(
            Identifier.withDefaultNamespace(t.name().toLowerCase(java.util.Locale.ROOT)));
    }

    void spawner(int x, int y, int z, EntityType t) {
        set(x, y, z, Material.SPAWNER);
        if (w.getBlockEntity(pos(x, y, z)) instanceof SpawnerBlockEntity s) {
            s.setEntityId(type(t), w.getRandom());
            s.setChanged();
        }
    }

    void crop(int x, int y, int z, Material m) {
        BlockState s = m.block().defaultBlockState();
        for (Property<?> p : s.getProperties())
            if (p instanceof IntegerProperty age && p.getName().equals("age"))
                s = s.setValue(age, Collections.max(age.getPossibleValues()));
        put(x, y, z, s);
    }

    void farmland(int x, int y, int z) {
        put(x, y, z, Material.FARMLAND.block().defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
    }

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

    void mob(int x, int y, int z, EntityType t) { spawn(x, y, z, type(t)); }

    private void spawn(int x, int y, int z, net.minecraft.world.entity.EntityType<?> t) {
        Entity e = t.create(w, EntitySpawnReason.COMMAND);
        if (e == null) return;
        e.snapTo(ox + x + 0.5, oy + y, oz + z + 0.5, 0f, 0f);
        if (e instanceof Mob m) m.setPersistenceRequired();
        if (e instanceof Villager v)
            v.setVillagerData(v.getVillagerData().withProfession(w.registryAccess(), VillagerProfession.FARMER));
        w.addFreshEntity(e);
    }
}
