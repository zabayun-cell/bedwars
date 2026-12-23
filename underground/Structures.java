package dev.ugen;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;

import java.util.*;

import static org.bukkit.Material.*;

/** Semua varian struktur. Tiap tipe punya beberapa varian + palet blok acak. */
final class Structures {
    private record Pal(Material wall, Material floor, Material ceil, Material moss, Material crack) {}

    private static final Pal[] PALS = {
        new Pal(STONE_BRICKS, STONE_BRICKS, STONE_BRICKS, MOSSY_STONE_BRICKS, CRACKED_STONE_BRICKS),
        new Pal(DEEPSLATE_BRICKS, DEEPSLATE_TILES, DEEPSLATE_BRICKS, COBBLED_DEEPSLATE, CRACKED_DEEPSLATE_BRICKS),
        new Pal(COBBLESTONE, STONE, COBBLESTONE, MOSSY_COBBLESTONE, ANDESITE),
        new Pal(POLISHED_BLACKSTONE_BRICKS, POLISHED_BLACKSTONE, POLISHED_BLACKSTONE_BRICKS, BLACKSTONE, CRACKED_POLISHED_BLACKSTONE_BRICKS),
        new Pal(BRICKS, SMOOTH_STONE, BRICKS, STONE_BRICKS, COBBLESTONE),
        new Pal(SPRUCE_PLANKS, DARK_OAK_PLANKS, SPRUCE_PLANKS, OAK_PLANKS, STRIPPED_SPRUCE_LOG)
    };

    // tema kotak-kotak ala base Donut: {dindingA, dindingB, lantaiA, lantaiB, plafonA, plafonB}
    private static final Material[][] THEMES = {
        { POLISHED_BLACKSTONE_BRICKS, GILDED_BLACKSTONE, GILDED_BLACKSTONE, POLISHED_BLACKSTONE, POLISHED_BLACKSTONE_BRICKS, GOLD_BLOCK },
        { PURPLE_CONCRETE, PURPLE_GLAZED_TERRACOTTA, WHITE_CONCRETE, PURPLE_CONCRETE, PURPLE_CONCRETE, WHITE_CONCRETE },
        { NETHER_BRICKS, RED_NETHER_BRICKS, BLACKSTONE, POLISHED_BLACKSTONE, NETHER_BRICKS, SHROOMLIGHT }
    };

    static void build(StructureType t, int v, Builder b) {
        switch (t) {
            case HALL -> { hall(b, v); return; }
            case ARMORY -> { armory(b, v); return; }
            case RAIDED -> { raided(b, v); return; }
            case NEST -> { antNest(b, v); return; }
            case MEGA_CANE -> { megaCane(b, v); return; }
            case MEGA_CROP -> { megaCrop(b, v); return; }
            default -> { }
        }
        Pal p = PALS[b.r.nextInt(PALS.length)];
        b.shell(p.wall(), p.floor(), p.ceil());
        b.weather(p.wall(), p.moss(), 0.12);
        b.weather(p.wall(), p.crack(), 0.10);
        b.glow(Math.max(2, b.sx / 3));
        switch (t) {
            case FARM_BASIC -> basic(b, v);
            case FARM_BIG -> big(b, v);
            case FARM_MEGA -> mega(b, v, p);
            case STASH -> stash(b, v);
            case BASE -> base(b, v, p);
            case LIBRARY -> library(b, v);
            case ARMORY_BASE -> armoryBase(b, v);
            case LIBRARY_BASE -> libraryBase(b, v);
            case BIG_BASE -> bigBase(b, v);
            case TNT_FARM -> tntRoom(b);
            case IRON_FARM -> ironRoom(b);
            default -> { }
        }
    }

    // ---------- helpers ----------
    private static void cane(Builder b, int x1, int x2, int z1, int z2, int maxH) {
        for (int z = z1; z <= z2; z++) {
            boolean water = (z - z1) % 3 == 2;
            for (int x = x1; x <= x2; x++) {
                if (water) { b.set(x, 0, z, WATER); continue; }
                b.set(x, 0, z, SAND);
                if (b.r.nextDouble() < 0.85) {
                    int h = 1 + b.r.nextInt(maxH);
                    for (int i = 1; i <= h; i++) b.set(x, i, z, SUGAR_CANE);
                }
            }
        }
    }

    private static void cage(Builder b, int cx, int cz, EntityType type) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) { b.set(cx + dx, 1, cz + dz, IRON_BARS); b.set(cx + dx, 2, cz + dz, IRON_BARS); }
                b.set(cx + dx, 3, cz + dz, IRON_BARS);
            }
        b.spawner(cx, 1, cz, type);
    }

    private static EntityType randMob(Random r) {
        EntityType[] m = { EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.CREEPER };
        return m[r.nextInt(m.length)];
    }

    // ---------- FARM BASIC (9x5x9) ----------
    private static void basic(Builder b, int v) {
        Random r = b.r;
        switch (v) {
            case 0 -> b.cropLayer(0, 1, 6, 1, 7, WHEAT, CARROTS, POTATOES, BEETROOTS);
            case 1 -> {
                for (int x = 1; x <= 6; x++)
                    for (int z = 1; z <= 7; z++) {
                        b.set(x, 0, z, GRASS_BLOCK);
                        double d = r.nextDouble();
                        if (d < 0.30) b.set(x, 1, z, MELON); else if (d < 0.55) b.set(x, 1, z, PUMPKIN);
                    }
            }
            case 2 -> cane(b, 1, 6, 1, 7, 3);
            default -> {
                for (int x = 1; x <= 6; x++) {
                    for (int z = 1; z <= 3; z++) { b.set(x, 0, z, SOUL_SAND); b.crop(x, 1, z, NETHER_WART); }
                    for (int z = 5; z <= 7; z++) { b.set(x, 0, z, MYCELIUM); b.set(x, 1, z, r.nextBoolean() ? BROWN_MUSHROOM : RED_MUSHROOM); }
                }
            }
        }
        b.container(7, 1, 2, CHEST, BlockFace.WEST, "farm_basic", 4, 8);
        b.container(7, 1, 6, BARREL, BlockFace.UP, "farm_basic", 3, 7);
    }

    // ---------- FARM BIG (13x6x13) ----------
    private static void big(Builder b, int v) {
        Random r = b.r;
        switch (v) {
            case 0 -> {
                b.cropLayer(0, 2, 10, 1, 11, WHEAT, CARROTS, POTATOES, BEETROOTS);
                for (int z : new int[] { 3, 7, 10 }) {
                    b.container(1, 1, z, CHEST, BlockFace.EAST, "farm_big", 5, 9);
                    b.container(11, 1, z, BARREL, BlockFace.UP, "farm_big", 4, 8);
                }
            }
            case 1 -> {
                b.fill(1, 0, 1, 11, 0, 11, GRASS_BLOCK);
                for (int x = 1; x <= 11; x++) if (x != 6) b.set(x, 1, 6, OAK_FENCE);
                for (int[] h : new int[][] { { 2, 1 }, { 10, 1 }, { 2, 11 }, { 10, 11 } }) b.set(h[0], 1, h[1], HAY_BLOCK);
                for (int i = 0; i < 3; i++) {
                    b.mob(2 + r.nextInt(9), 1, 2 + r.nextInt(3), EntityType.COW);
                    b.mob(2 + r.nextInt(9), 1, 2 + r.nextInt(3), EntityType.SHEEP);
                    b.mob(2 + r.nextInt(9), 1, 8 + r.nextInt(3), EntityType.PIG);
                }
                for (int i = 0; i < 4; i++) b.mob(2 + r.nextInt(9), 1, 8 + r.nextInt(3), EntityType.CHICKEN);
                b.container(11, 1, 3, CHEST, BlockFace.WEST, "farm_big", 5, 9);
                b.container(11, 1, 9, CHEST, BlockFace.WEST, "farm_big", 5, 9);
                b.container(1, 1, 3, BARREL, BlockFace.UP, "farm_big", 4, 8);
                b.container(1, 1, 9, BARREL, BlockFace.UP, "farm_big", 4, 8);
            }
            case 2 -> {
                cage(b, 6, 6, randMob(r));
                int[][] corners = { { 1, 1 }, { 11, 1 }, { 1, 11 }, { 11, 11 } };
                for (int[] c : corners) b.container(c[0], 1, c[1], CHEST, c[0] == 1 ? BlockFace.EAST : BlockFace.WEST, "farm_big", 5, 9);
                b.container(6, 1, 1, BARREL, BlockFace.UP, "farm_big", 4, 8);
                b.container(6, 1, 11, BARREL, BlockFace.UP, "farm_big", 4, 8);
            }
            default -> {
                cane(b, 2, 10, 1, 11, 4);
                for (int z : new int[] { 2, 6, 10 }) b.container(1, 1, z, CHEST, BlockFace.EAST, "farm_big", 5, 9);
            }
        }
    }

    // ---------- FARM MEGA (14x10x14) ----------
    private static void mega(Builder b, int v, Pal p) {
        Random r = b.r;
        switch (v) {
            case 0 -> {
                b.fill(1, 4, 1, 12, 4, 12, p.wall());
                b.cropLayer(0, 2, 11, 1, 12, WHEAT, CARROTS, POTATOES, BEETROOTS);
                b.cropLayer(5, 2, 11, 1, 12, WHEAT, CARROTS, POTATOES, BEETROOTS);
                for (int z : new int[] { 2, 6, 10 }) {
                    b.container(1, 1, z, CHEST, BlockFace.EAST, "farm_mega", 6, 10);
                    b.container(12, 1, z, BARREL, BlockFace.UP, "farm_mega", 5, 9);
                    b.container(1, 5, z, CHEST, BlockFace.EAST, "farm_mega", 6, 10);
                    b.container(12, 5, z, BARREL, BlockFace.UP, "farm_mega", 5, 9);
                }
                for (int z : new int[] { 4, 8 }) { b.set(1, 4, z, GLOWSTONE); b.set(12, 4, z, GLOWSTONE); }
            }
            case 1 -> {
                cage(b, 3, 3, randMob(r));
                cage(b, 10, 3, randMob(r));
                cage(b, 3, 10, randMob(r));
                cage(b, 10, 10, randMob(r));
                b.container(6, 1, 2, CHEST, BlockFace.SOUTH, "farm_mega", 6, 10);
                b.container(7, 1, 11, CHEST, BlockFace.NORTH, "farm_mega", 6, 10);
                b.container(2, 1, 7, CHEST, BlockFace.EAST, "farm_mega", 6, 10);
                b.container(11, 1, 6, CHEST, BlockFace.WEST, "farm_mega", 6, 10);
                b.container(6, 1, 6, BARREL, BlockFace.UP, "farm_mega", 5, 9);
                b.container(7, 1, 7, BARREL, BlockFace.UP, "farm_mega", 5, 9);
            }
            default -> {
                b.cropLayer(0, 1, 12, 1, 6, WHEAT, CARROTS, POTATOES, BEETROOTS);
                for (int x : new int[] { 2, 5, 8, 11 }) b.set(x, 1, 8, COMPOSTER);
                b.set(6, 1, 10, LECTERN);
                b.set(7, 1, 10, HAY_BLOCK);
                for (int x : new int[] { 3, 6, 9 }) {
                    b.container(x, 1, 12, CHEST, BlockFace.NORTH, "farm_mega", 6, 10);
                    b.container(x + 1, 1, 12, BARREL, BlockFace.UP, "farm_mega", 5, 9);
                }
                for (int i = 0; i < 5; i++) b.mob(3 + r.nextInt(8), 1, 9 + r.nextInt(2), EntityType.VILLAGER);
            }
        }
    }

    // ---------- STASH (7x4x7): tiap container berisi satu jenis item ----------
    private static void cf(Builder b, int x, int y, int z, BlockFace f, String table) {
        Material m = b.stockContainer(x, y, z, CHEST, f, table);
        if (m != null) b.frame(x + f.getModX(), y, z + f.getModZ(), f, m);
    }

    private static void stash(Builder b, int v) {
        switch (v) {
            case 0 -> {
                cf(b, 1, 1, 2, BlockFace.EAST, "stash_gear");
                cf(b, 1, 1, 4, BlockFace.EAST, "stash_gear");
                cf(b, 5, 1, 2, BlockFace.WEST, "stash_gear");
                cf(b, 5, 1, 4, BlockFace.WEST, "stash_gear");
                b.set(3, 1, 3, ANVIL);
                b.set(3, 1, 1, ENCHANTING_TABLE);
            }
            case 1 -> {
                for (int z : new int[] { 1, 3, 5 }) b.stockContainer(1, 1, z, BARREL, BlockFace.UP, "stash_ore");
                cf(b, 3, 1, 1, BlockFace.SOUTH, "stash_ore");
                b.set(5, 1, 1, IRON_BLOCK); b.set(5, 2, 1, IRON_BLOCK); b.set(5, 1, 2, IRON_BLOCK);
                b.set(5, 1, 4, GOLD_BLOCK);
                b.set(5, 1, 5, DIAMOND_BLOCK);
            }
            case 2 -> {
                b.stockContainer(1, 1, 1, PURPLE_SHULKER_BOX, BlockFace.UP, "stash_supply");
                b.stockContainer(1, 1, 3, PURPLE_SHULKER_BOX, BlockFace.UP, "stash_supply");
                cf(b, 5, 1, 2, BlockFace.WEST, "stash_supply");
                cf(b, 5, 1, 4, BlockFace.WEST, "stash_supply");
                b.stockContainer(3, 1, 5, BARREL, BlockFace.UP, "stash_supply");
            }
            case 3 -> {
                b.fill(2, 1, 2, 4, 2, 4, OBSIDIAN);
                b.stockContainer(3, 1, 3, CHEST, BlockFace.NORTH, "stash_rare");
                b.stockContainer(1, 1, 1, BARREL, BlockFace.UP, "stash_supply");
                b.stockContainer(5, 1, 5, BARREL, BlockFace.UP, "stash_supply");
            }
            default -> {
                b.stockContainer(3, 1, 5, CHEST, BlockFace.NORTH, "stash_gear");
                for (int x = 2; x <= 4; x++) {
                    b.set(x, 0, 3, TNT);
                    b.set(x, 0, 4, TNT);
                    b.set(x, 1, 4, STONE_PRESSURE_PLATE);
                }
            }
        }
    }

    // ---------- BASE (11x5x11) ----------
    private static void base(Builder b, int v, Pal p) {
        switch (v) {
            case 0 -> {
                b.set(1, 1, 1, CRAFTING_TABLE); b.set(2, 1, 1, FURNACE); b.set(3, 1, 1, SMOKER);
                b.set(4, 1, 1, BLAST_FURNACE); b.set(5, 1, 1, SMITHING_TABLE); b.set(6, 1, 1, ANVIL);
                for (int z : new int[] { 2, 4, 6, 8 }) b.container(9, 1, z, CHEST, BlockFace.WEST, "base_living", 5, 9);
                for (int x : new int[] { 1, 2, 3 }) b.container(x, 1, 9, BARREL, BlockFace.UP, "base_living", 4, 8);
                for (int z = 4; z <= 6; z++) { b.set(1, 1, z, BOOKSHELF); b.set(1, 2, z, BOOKSHELF); }
                for (int x = 4; x <= 6; x++) for (int z = 4; z <= 6; z++) b.set(x, 1, z, RED_CARPET);
            }
            case 1 -> {
                b.fill(5, 1, 1, 5, 3, 9, p.wall());
                b.fill(5, 1, 5, 5, 2, 5, AIR);
                for (int z : new int[] { 2, 4, 6, 8 }) b.container(1, 1, z, CHEST, BlockFace.EAST, "base_military", 5, 9);
                for (int z : new int[] { 2, 5, 8 }) b.container(9, 1, z, BARREL, BlockFace.UP, "base_military", 4, 8);
                b.set(8, 1, 9, TNT); b.set(7, 1, 9, TNT); b.set(8, 2, 9, TNT);
            }
            case 2 -> {
                b.fill(3, 1, 3, 7, 3, 7, DEEPSLATE_TILES);
                b.fill(4, 1, 4, 6, 3, 6, AIR);
                b.container(4, 1, 5, CHEST, BlockFace.EAST, "base_vault", 6, 10);
                b.container(6, 1, 5, CHEST, BlockFace.WEST, "base_vault", 6, 10);
                b.container(5, 1, 6, CHEST, BlockFace.NORTH, "base_vault", 6, 10);
                b.set(5, 1, 4, GOLD_BLOCK); b.set(4, 1, 4, EMERALD_BLOCK); b.set(6, 1, 4, EMERALD_BLOCK);
                b.set(1, 1, 1, GOLD_BLOCK); b.set(9, 1, 9, GOLD_BLOCK);
                b.container(1, 1, 9, CHEST, BlockFace.EAST, "base_living", 4, 8);
            }
            default -> {
                for (int z = 1; z <= 9; z++) b.set(3, 1, z, RAIL);
                b.mob(3, 1, 5, EntityType.MINECART);
                for (int x : new int[] { 7, 8, 9 }) b.set(x, 1, 1, FURNACE);
                for (int z : new int[] { 3, 5 }) b.container(9, 1, z, BARREL, BlockFace.UP, "base_miner", 6, 10);
                for (int z : new int[] { 2, 5, 8 }) b.container(1, 1, z, CHEST, BlockFace.EAST, "base_miner", 6, 10);
                b.set(8, 1, 8, COAL_BLOCK); b.set(9, 1, 8, COAL_BLOCK); b.set(9, 1, 9, COAL_BLOCK); b.set(9, 2, 9, COAL_BLOCK);
                b.set(8, 1, 9, RAW_IRON_BLOCK); b.set(7, 1, 9, RAW_IRON_BLOCK); b.set(7, 1, 8, RAW_COPPER_BLOCK);
            }
        }
    }

    // ---------- kerangka kotak-kotak untuk hall / armory ----------
    private static void checker(Builder b, Material[] m) {
        Material wallA = m[0], wallB = m[1], floorA = m[2], floorB = m[3], ceilA = m[4], ceilB = m[5];
        int L = b.sx, W = b.sz, H = b.sy;
        b.fill(1, 1, 1, L - 2, H - 2, W - 2, AIR);
        for (int x = 0; x < L; x++)
            for (int z = 0; z < W; z++) {
                b.set(x, 0, z, (x + z) % 2 == 0 ? floorA : floorB);
                b.set(x, H - 1, z, (x + z) % 2 == 0 ? ceilA : ceilB);
            }
        for (int y = 1; y < H - 1; y++) {
            for (int z = 0; z < W; z++) {
                Material mm = (y + z) % 2 == 0 ? wallA : wallB;
                b.set(0, y, z, mm); b.set(L - 1, y, z, mm);
            }
            for (int x = 1; x < L - 1; x++) {
                Material mm = (x + y) % 2 == 0 ? wallA : wallB;
                b.set(x, y, 0, mm); b.set(x, y, W - 1, mm);
            }
        }
    }

    /** Baris chest berlapis di kiri-kanan + item frame di depannya; loot dikelompokkan per segmen. */
    private static void chestRows(Builder b, String[] tables, int tiers) {
        int L = b.sx, W = b.sz;
        for (int x = 1; x <= L - 2; x++)
            for (int y = 1; y <= tiers; y++)
                for (int side = 0; side < 2; side++) {
                    int cz = side == 0 ? 1 : W - 2;
                    int fz = side == 0 ? 2 : W - 3;
                    BlockFace face = side == 0 ? BlockFace.SOUTH : BlockFace.NORTH;
                    String tbl = tables[Math.floorMod(x / 5 + side * 3 + (y > 2 ? 1 : 0), tables.length)];
                    Material shown = b.stockContainer(x, y, cz, CHEST, face, tbl);
                    if (shown != null) b.frame(x, y, fz, face, shown);
                }
    }

    // ---------- HALL: stash besar (lintas chunk) ----------
    private static final String[] HALL_TABLES = {
        "stash_ore", "stash_gear", "base_vault", "stash_supply", "base_military",
        "base_living", "farm_mega", "stash_rare", "base_miner"
    };

    private static void hall(Builder b, int v) {
        checker(b, THEMES[v % THEMES.length]);
        int zl = b.sz / 2 - 1, zr = b.sz / 2 + 1;
        for (int x = 1; x <= b.sx - 2; x++)
            for (int z = zl; z <= zr; z++) { b.set(x, 0, z, LAVA); b.set(x, 1, z, GLASS); }
        chestRows(b, HALL_TABLES, 3);
    }

    // ---------- ARMORY: armor stand + gear bekas pakai ----------
    private static final String[] ARMORY_TABLES = { "armory", "stash_gear", "base_military", "stash_rare", "base_vault" };

    private static void armory(Builder b, int v) {
        checker(b, THEMES[v % THEMES.length]);
        chestRows(b, ARMORY_TABLES, 2);
        String[] tiers = { "IRON", "IRON", "IRON", "DIAMOND", "DIAMOND", "DIAMOND", "DIAMOND", "NETHERITE" };
        String[] tools = { "_SWORD", "_PICKAXE", "_AXE" };
        for (int x = 2; x <= b.sx - 3; x += 3)
            for (int side = 0; side < 2; side++) {
                String t = tiers[b.r.nextInt(tiers.length)];
                Material[] g = {
                    Material.valueOf(t + "_HELMET"), Material.valueOf(t + "_CHESTPLATE"),
                    Material.valueOf(t + "_LEGGINGS"), Material.valueOf(t + "_BOOTS"),
                    Material.valueOf(t + tools[b.r.nextInt(tools.length)])
                };
                b.armorStand(x, 1, side == 0 ? 3 : b.sz - 4, side == 0 ? 0f : 180f, g);
            }
        b.glow(14);
    }

    // ---------- LIBRARY: buku enchant ----------
    private static void library(Builder b, int v) {
        Random r = b.r;
        for (int x = 1; x <= 19; x++)
            for (int y = 1; y <= 4; y++) { b.set(x, y, 1, BOOKSHELF); b.set(x, y, 13, BOOKSHELF); }
        for (int x = 2; x <= 18; x++) {
            if (x % 6 == 0) continue;
            for (int y = 1; y <= 3; y++) { b.set(x, y, 4, BOOKSHELF); b.set(x, y, 10, BOOKSHELF); }
        }
        for (int x : new int[] { 3, 6, 9, 12, 15, 18 }) {
            cf(b, x, 1, 2, BlockFace.SOUTH, "library");
            b.stockContainer(x, 1, 12, BARREL, BlockFace.UP, "library");
        }
        for (int x : new int[] { 4, 10, 16 }) b.set(x, 1, 7, LECTERN);
        b.set(7, 1, 7, ENCHANTING_TABLE);
        b.set(13, 1, 7, ENCHANTING_TABLE);
        for (int i = 0; i < 8; i++) {
            int x = 1 + r.nextInt(19), y = 1 + r.nextInt(3), z = 5 + r.nextInt(5);
            if (b.at(x, y, z).getType().isAir()) b.set(x, y, z, COBWEB);
        }
    }

    // ---------- RAIDED: base bekas di-raid + terowongan raider ----------
    private static void raided(Builder b, int v) {
        Random r = b.r;
        Pal p = PALS[r.nextInt(PALS.length)];
        Builder rm = b.sub(10, 0, 0, 13, 6, 13);
        rm.shell(p.wall(), p.floor(), p.ceil());
        rm.weather(p.wall(), p.crack(), 0.35);
        rm.weather(p.wall(), p.moss(), 0.15);

        switch (v) {
            case 0 -> {
                for (int x = 1; x <= 11; x++)
                    for (int side = 0; side < 2; side++) {
                        int z = side == 0 ? 1 : 11;
                        double d = r.nextDouble();
                        if (d < 0.45) rm.container(x, 1, z, CHEST, side == 0 ? BlockFace.SOUTH : BlockFace.NORTH, "raided", 0, 3);
                        else if (d < 0.55) rm.set(x, 1, z, COBWEB);
                    }
                for (int i = 0; i < 4; i++) rm.container(2 + r.nextInt(9), 1, 5 + r.nextInt(3), BARREL, BlockFace.UP, "raided", 0, 2);
            }
            case 1 -> {
                for (int x = 1; x <= 11; x++) {
                    double d = r.nextDouble();
                    if (d < 0.25) rm.set(x, 1, 1, CRAFTING_TABLE);
                    else if (d < 0.45) rm.set(x, 1, 1, FURNACE);
                    else if (d < 0.60) rm.set(x, 1, 1, BOOKSHELF);
                }
                for (int i = 0; i < 10; i++) rm.set(1 + r.nextInt(11), 1, 3 + r.nextInt(7), RED_CARPET);
                rm.set(10, 1, 10, TNT);
                rm.set(11, 1, 10, TNT);
                for (int z : new int[] { 3, 6, 9 })
                    if (r.nextDouble() < 0.6) rm.container(11, 1, z, CHEST, BlockFace.WEST, "raided", 0, 3);
            }
            default -> {
                rm.fill(4, 1, 4, 8, 3, 8, DEEPSLATE_TILES);
                rm.fill(5, 1, 5, 7, 3, 7, AIR);
                rm.container(5, 1, 6, CHEST, BlockFace.EAST, "raided", 0, 2);
                rm.container(7, 1, 6, CHEST, BlockFace.WEST, "raided", 0, 2);
                if (r.nextDouble() < 0.5) rm.container(6, 1, 7, CHEST, BlockFace.NORTH, "base_vault", 3, 5); // sisa yang lolos dari raid
                if (r.nextDouble() < 0.3) rm.set(6, 1, 5, GOLD_BLOCK);
                rm.fill(4, 1, 6, 4, 2, 6, AIR); // dinding vault dijebol
            }
        }

        // dinding bolong-bolong
        for (int y = 1; y <= 4; y++) {
            for (int i = 0; i < 13; i++) {
                if (r.nextDouble() < 0.05) rm.set(i, y, 0, AIR);
                if (r.nextDouble() < 0.05) rm.set(i, y, 12, AIR);
                if (i > 0 && i < 12 && r.nextDouble() < 0.05) rm.set(12, y, i, AIR);
            }
        }
        // terowongan raider menuju dinding + ledakan
        for (int x = 0; x <= 10; x++)
            for (int y = 1; y <= 2; y++)
                for (int z = 5; z <= 6; z++) b.set(x, y, z, AIR);
        b.carve(10, 2, 6, 3);
        // kawah di lantai
        rm.carve(3 + r.nextInt(7), 1, 3 + r.nextInt(7), 2);
        // puing dan sarang laba-laba
        for (int i = 0; i < 12; i++) {
            int x = 1 + r.nextInt(11), z = 1 + r.nextInt(11);
            if (rm.at(x, 1, z).getType().isAir()) rm.set(x, 1, z, r.nextBoolean() ? COBBLESTONE : GRAVEL);
        }
        for (int i = 0; i < 12; i++) {
            int x = 1 + r.nextInt(11), y = 1 + r.nextInt(3), z = 1 + r.nextInt(11);
            if (rm.at(x, y, z).getType().isAir()) rm.set(x, y, z, COBWEB);
        }
    }

    // ---------- MEGA_CANE: kebun tebu/bambu piston-observer raksasa (seolah buatan pemain) ----------
    private static void megaCane(Builder b, int v) {
        Random r = b.r;
        Pal p = PALS[r.nextInt(PALS.length)];
        b.shell(GLASS, p.floor(), p.ceil());
        for (int z = 1; z <= b.sz - 2; z++) {
            int k = (z - 1) % 5;
            for (int x = 2; x <= b.sx - 3; x++) {
                switch (k) {
                    case 0, 2 -> {
                        if (v == 0) {
                            b.set(x, 0, z, SAND);
                            if (r.nextDouble() < 0.95) for (int y = 1; y <= 3; y++) b.set(x, y, z, SUGAR_CANE);
                        } else {
                            b.set(x, 0, z, GRASS_BLOCK);
                            if (r.nextDouble() < 0.85) { int h = 2 + r.nextInt(3); for (int y = 1; y <= h; y++) b.set(x, y, z, BAMBOO); }
                        }
                    }
                    case 1, 3 -> {
                        b.set(x, 0, z, STONE_BRICKS);
                        b.set(x, 1, z, STONE_BRICKS);
                        b.dir(x, 2, z, x % 2 == 0 ? OBSERVER : STICKY_PISTON, BlockFace.NORTH);
                    }
                    default -> b.dir(x, 0, z, HOPPER, BlockFace.EAST);
                }
            }
            if (k == 4) b.stock(b.sx - 2, 0, z, CHEST, BlockFace.WEST, v == 0 ? SUGAR_CANE : BAMBOO);
        }
        for (int x = 4; x <= b.sx - 5; x += 8)
            for (int z = 4; z <= b.sz - 5; z += 8) b.set(x, b.sy - 1, z, GLOWSTONE);
    }

    // ---------- MEGA_CROP: kebun melon/labu piston-observer raksasa ----------
    private static void megaCrop(Builder b, int v) {
        Random r = b.r;
        Pal p = PALS[r.nextInt(PALS.length)];
        b.shell(p.wall(), p.floor(), p.ceil());
        for (int z = 1; z <= b.sz - 2; z++) {
            int mod = (z - 1) / 6, k = (z - 1) % 6;
            boolean mel = v == 0 || mod % 2 == 0;
            Material stem = mel ? MELON_STEM : PUMPKIN_STEM;
            Material fruit = mel ? MELON : PUMPKIN;
            for (int x = 2; x <= b.sx - 3; x++) {
                switch (k) {
                    case 0 -> { b.farmland(x, 0, z); b.crop(x, 1, z, stem); }
                    case 1 -> { b.set(x, 0, z, GRASS_BLOCK); if (r.nextDouble() < 0.7) b.set(x, 1, z, fruit); }
                    case 2 -> { b.set(x, 0, z, STONE_BRICKS); b.dir(x, 1, z, x % 2 == 0 ? OBSERVER : STICKY_PISTON, BlockFace.NORTH); }
                    case 3 -> { b.set(x, 0, z, STONE_BRICKS); b.set(x, 1, z, REDSTONE_WIRE); }
                    case 4 -> b.dir(x, 0, z, HOPPER, BlockFace.EAST);
                    default -> b.set(x, 0, z, STONE_BRICKS);
                }
            }
            if (k == 4) b.stock(b.sx - 2, 0, z, CHEST, BlockFace.WEST, mel ? MELON_SLICE : PUMPKIN);
        }
        for (int x = 3; x <= b.sx - 4; x += 6)
            for (int z = 3; z <= b.sz - 4; z += 6) b.set(x, b.sy - 1, z, GLOWSTONE);
    }

    // ---------- stasis chamber: deretan sel air + soul sand + pearl di bawah trapdoor ----------
    private static void stasisRow(Builder b, int x0, int n, int z, boolean south) {
        int dz = south ? 1 : -1;
        for (int x = x0; x <= x0 + 2 * n; x++)
            for (int y = 0; y <= 4; y++) { b.set(x, y, z, STONE_BRICKS); b.set(x, y, z - dz, STONE_BRICKS); }
        for (int i = 0; i < n; i++) {
            int cx = x0 + 1 + 2 * i;
            b.set(cx, 0, z, SOUL_SAND);
            for (int y = 1; y <= 3; y++) { b.set(cx, y, z, WATER); b.set(cx, y, z + dz, GLASS); }
            b.set(cx, 4, z, OAK_TRAPDOOR);
            b.mob(cx, 3, z, EntityType.ENDER_PEARL);
        }
    }

    private static Material[] gearSet(String tier, String weapon) {
        return new Material[] {
            Material.valueOf(tier + "_HELMET"), Material.valueOf(tier + "_CHESTPLATE"),
            Material.valueOf(tier + "_LEGGINGS"), Material.valueOf(tier + "_BOOTS"),
            weapon == null ? null : Material.valueOf(tier + weapon)
        };
    }

    // ---------- ARMORY_BASE: base armory kecil, chest sedikit, ada mesin regear ----------
    private static void armoryBase(Builder b, int v) {
        Random r = b.r;
        String[] tiers = { "IRON", "IRON", "IRON", "DIAMOND", "DIAMOND", "DIAMOND", "DIAMOND", "NETHERITE" };
        for (int x : new int[] { 3, 6, 9, 12 })
            b.armorStand(x, 1, 2, 0f, gearSet(tiers[r.nextInt(tiers.length)], "_SWORD"));
        for (int z : new int[] { 4, 7, 10 }) cf(b, 19, 1, z, BlockFace.WEST, "armory");
        b.regear(6, 9, v == 0 ? "DIAMOND" : "IRON");
        b.set(10, 1, 9, ANVIL);
        b.set(12, 1, 9, ENCHANTING_TABLE);
        b.set(14, 1, 9, SMITHING_TABLE);
        b.stock(15, 1, 12, PURPLE_SHULKER_BOX, BlockFace.UP, TOTEM_OF_UNDYING);
        b.stock(16, 1, 12, RED_SHULKER_BOX, BlockFace.UP, GOLDEN_APPLE);
        b.stock(17, 1, 12, BLUE_SHULKER_BOX, BlockFace.UP, EXPERIENCE_BOTTLE);
    }

    // ---------- LIBRARY_BASE: base library kecil, chest sedikit, ada mesin regear ----------
    private static void libraryBase(Builder b, int v) {
        for (int x = 1; x <= 17; x++) for (int y = 1; y <= 4; y++) b.set(x, y, 1, BOOKSHELF);
        for (int z = 2; z <= 10; z++) for (int y = 1; y <= 3; y++) b.set(1, y, z, BOOKSHELF);
        b.set(4, 1, 5, ENCHANTING_TABLE);
        b.set(6, 1, 5, ENCHANTING_TABLE);
        b.set(5, 1, 8, LECTERN);
        for (int z : new int[] { 3, 6, 9 }) cf(b, 17, 1, z, BlockFace.WEST, "library");
        b.regear(11, 7, v == 0 ? "IRON" : "DIAMOND");
        b.stock(14, 1, 10, LIME_SHULKER_BOX, BlockFace.UP, EXPERIENCE_BOTTLE);
        b.stock(15, 1, 10, CYAN_SHULKER_BOX, BlockFace.UP, ENCHANTED_BOOK);
    }

    // ---------- BIG_BASE (45x8x33): stasis chamber, farm gede, regear, shulker, elytra ----------
    private static void bigBase(Builder b, int v) {
        // sekat antar ruangan + pintu
        for (int x : new int[] { 14, 29 }) {
            for (int y = 1; y <= 6; y++) for (int z = 1; z <= 31; z++) b.set(x, y, z, STONE_BRICKS);
            for (int y = 1; y <= 2; y++) for (int z = 15; z <= 16; z++) b.set(x, y, z, AIR);
        }
        // ruang 1: stasis chamber
        stasisRow(b, 2, 5, 3, true);
        stasisRow(b, 2, 5, 29, false);
        for (int z = 15; z <= 17; z++) b.set(2, 1, z, ENDER_CHEST);
        b.set(5, 1, 16, CRAFTING_TABLE);

        // ruang 2: regear, shulker, elytra
        Material[] boxes = { RED_SHULKER_BOX, BLUE_SHULKER_BOX, PURPLE_SHULKER_BOX, LIME_SHULKER_BOX, ORANGE_SHULKER_BOX, WHITE_SHULKER_BOX };
        Material[] kit = { TOTEM_OF_UNDYING, ENDER_PEARL, COOKED_BEEF, EXPERIENCE_BOTTLE, FIREWORK_ROCKET, GOLDEN_APPLE };
        for (int i = 0; i < 6; i++) b.stock(16 + 2 * i, 1, 2, boxes[i], BlockFace.UP, kit[i]);
        b.regear(19, 8, "DIAMOND");
        b.regear(25, 8, v == 0 ? "IRON" : "DIAMOND");
        b.set(21, 1, 12, ENCHANTING_TABLE);
        b.set(22, 1, 12, ANVIL);
        b.set(23, 1, 12, SMITHING_TABLE);
        for (int x = 16; x <= 26; x += 5) b.armorStand(x, 1, 20, 0f, new Material[] { null, ELYTRA, null, null, null });
        for (int z : new int[] { 24, 26 }) {
            b.stock(27, 1, z, CHEST, BlockFace.WEST, ELYTRA);
            b.frame(26, 1, z, BlockFace.WEST, ELYTRA);
        }

        // ruang 3: farm gede
        b.cropLayer(0, 31, 42, 2, 28, WHEAT, CARROTS, POTATOES, BEETROOTS);
        for (int z = 3; z <= 27; z += 6) b.stockContainer(30, 1, z, CHEST, BlockFace.EAST, "farm_mega");
    }

    // ======================================================================
    // FARM REDSTONE: TNT minecart + iron golem
    // ======================================================================
    private static void tntRoom(Builder b) {
        int L = b.sx, W = b.sz;
        for (int z = 2; z <= W - 3; z += 2) {
            b.dispenser(1, 1, z, BlockFace.EAST, TNT_MINECART, 5);
            for (int x = 2; x <= L - 4; x++) b.set(x, 1, z, x % 4 == 0 ? POWERED_RAIL : RAIL);
            b.set(L - 3, 1, z, ACTIVATOR_RAIL);
            b.set(L - 2, 1, z, TNT);
            b.set(L - 2, 2, z, TNT);
            for (int x : new int[] { 4, 9 }) if (x <= L - 5) b.mobKey(x, 1, z, "tnt_minecart");
            if (z % 4 == 0) b.dir(3, 2, z, OBSERVER, BlockFace.EAST);
        }
        for (int x = 3; x <= L - 4; x += 4) b.stock(x, 1, 1, CHEST, BlockFace.SOUTH, TNT);
    }

    private static void ironRoom(Builder b) {
        int L = b.sx, W = b.sz, cx = L / 2, cz = W / 2;
        int[][] pods = { { 1, 1 }, { L - 4, 1 }, { 1, W - 4 }, { L - 4, W - 4 } };
        for (int[] pd : pods) {
            b.fill(pd[0], 1, pd[1], pd[0] + 2, 3, pd[1] + 2, GLASS);
            b.fill(pd[0] + 1, 1, pd[1] + 1, pd[0] + 1, 2, pd[1] + 1, AIR);
            b.mob(pd[0] + 1, 1, pd[1] + 1, EntityType.VILLAGER);
        }
        int rad = (L >= 14 && W >= 14) ? 1 : 0;
        for (int dx = -rad; dx <= rad; dx++)
            for (int dz = -rad; dz <= rad; dz++) { b.set(cx + dx, 0, cz + dz, LAVA); b.set(cx + dx, 1, cz + dz, GLASS); }
        b.stock(cx - 1, 1, W - 2, CHEST, BlockFace.NORTH, IRON_INGOT);
        b.stock(cx + 1, 1, W - 2, CHEST, BlockFace.NORTH, POPPY);
        b.frame(cx - 1, 1, W - 3, BlockFace.NORTH, IRON_INGOT);
        b.frame(cx + 1, 1, W - 3, BlockFace.NORTH, POPPY);
    }

    // ======================================================================
    // NEST: sarang semut raksasa (16 ruangan + terowongan + lorong buntu)
    // ======================================================================
    private static final String[] NEST_ROOMS = {
        "hub", "stasis", "farm", "regear", "armory", "library", "enchant", "vault",
        "shulker", "elytra", "tnt", "iron", "grinder", "barracks", "kitchen", "storage"
    };

    private static String randTier(Random r) {
        int d = r.nextInt(8);
        return d < 3 ? "IRON" : d < 7 ? "DIAMOND" : "NETHERITE";
    }

    private static void antNest(Builder b, int v) {
        Random r = b.r;
        List<String> types = new ArrayList<>(Arrays.asList(NEST_ROOMS));
        Collections.shuffle(types, r);
        Builder[] rms = new Builder[16];
        int[][] ctr = new int[16][];

        // 1) dinding tiap ruangan
        for (int gi = 0; gi < 4; gi++)
            for (int gj = 0; gj < 4; gj++) {
                int idx = gi * 4 + gj;
                int rw = 10 + r.nextInt(7), rd = 10 + r.nextInt(7);
                int rx = gi * 20 + 1 + r.nextInt(20 - rw - 1);
                int rz = gj * 20 + 1 + r.nextInt(20 - rd - 1);
                Pal p = PALS[r.nextInt(PALS.length)];
                Builder rm = b.sub(rx, 1, rz, rw, 9, rd);
                rm.shell(p.wall(), p.floor(), p.ceil());
                rm.weather(p.wall(), p.moss(), 0.10);
                rm.weather(p.wall(), p.crack(), 0.08);
                rm.glow(3);
                rms[idx] = rm;
                ctr[idx] = new int[] { rx + rw / 2, rz + rd / 2 };
            }

        // 2) terowongan antar ruangan + lorong buntu
        for (int gi = 0; gi < 4; gi++)
            for (int gj = 0; gj < 4; gj++) {
                int[] a = ctr[gi * 4 + gj];
                if (gi < 3) { int[] c = ctr[(gi + 1) * 4 + gj]; tunnel(b, a[0], a[1], c[0], c[1]); }
                if (gj < 3) { int[] c = ctr[gi * 4 + gj + 1]; tunnel(b, a[0], a[1], c[0], c[1]); }
            }
        for (int i = 0; i < 10; i++) {
            int[] a = ctr[r.nextInt(16)];
            int dir = r.nextInt(4), len = 6 + r.nextInt(6);
            int dx = dir == 0 ? 1 : dir == 1 ? -1 : 0, dz = dir == 2 ? 1 : dir == 3 ? -1 : 0;
            int ex = a[0] + dx * len, ez = a[1] + dz * len;
            if (ex < 3 || ex > b.sx - 4 || ez < 3 || ez > b.sz - 4) continue;
            tunnel(b, a[0], a[1], ex, ez);
        }

        // 3) isi ruangan
        for (int i = 0; i < 16; i++) room(rms[i], types.get(i), v);
    }

    private static void tunnel(Builder b, int x1, int z1, int x2, int z2) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int dz = -1; dz <= 1; dz++) for (int y = 2; y <= 4; y++) b.set(x, y, z1 + dz, AIR);
            if (x % 8 == 0) b.set(x, 5, z1, GLOWSTONE);
        }
        for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
            for (int dx = -1; dx <= 1; dx++) for (int y = 2; y <= 4; y++) b.set(x2 + dx, y, z, AIR);
            if (z % 8 == 0) b.set(x2, 5, z, GLOWSTONE);
        }
    }

    private static void room(Builder rm, String type, int v) {
        Random r = rm.r;
        int L = rm.sx, W = rm.sz, cx = L / 2, cz = W / 2;
        switch (type) {
            case "hub" -> {
                for (int z = 2; z <= 4; z++) rm.set(1, 1, z, ENDER_CHEST);
                rm.set(3, 1, 1, CRAFTING_TABLE); rm.set(4, 1, 1, FURNACE); rm.set(5, 1, 1, ANVIL);
                rm.set(6, 1, 1, SMITHING_TABLE); rm.set(7, 1, 1, ENCHANTING_TABLE);
                rm.container(L - 2, 1, 2, CHEST, BlockFace.WEST, "base_living", 5, 9);
                rm.container(L - 2, 1, W - 3, CHEST, BlockFace.WEST, "base_living", 5, 9);
                for (int x = 3; x <= L - 4; x++) rm.set(x, 1, W - 2, RED_CARPET);
            }
            case "stasis" -> {
                int n = Math.max(2, (L - 5) / 2);
                stasisRow(rm, 2, n, 3, true);
                stasisRow(rm, 2, n, W - 4, false);
                rm.set(1, 1, cz, ENDER_CHEST);
            }
            case "farm" -> {
                rm.cropLayer(0, 2, L - 3, 2, W - 3, WHEAT, CARROTS, POTATOES, BEETROOTS);
                for (int z = 3; z <= W - 4; z += 3) rm.stockContainer(1, 1, z, CHEST, BlockFace.EAST, "farm_mega");
            }
            case "regear" -> {
                rm.regear(3, 4, randTier(r));
                rm.regear(L - 4, 4, randTier(r));
                for (int x = 3; x <= L - 4; x += 3) rm.armorStand(x, 1, W - 3, 180f, gearSet(randTier(r), "_SWORD"));
                rm.stock(2, 1, W - 2, PURPLE_SHULKER_BOX, BlockFace.UP, TOTEM_OF_UNDYING);
                rm.stock(3, 1, W - 2, RED_SHULKER_BOX, BlockFace.UP, GOLDEN_APPLE);
            }
            case "armory" -> {
                for (int x = 3; x <= L - 4; x += 3) rm.armorStand(x, 1, 2, 0f, gearSet(randTier(r), "_SWORD"));
                cf(rm, L - 2, 1, 4, BlockFace.WEST, "armory");
                cf(rm, L - 2, 1, 6, BlockFace.WEST, "armory");
                rm.set(2, 1, W - 2, ANVIL);
                rm.set(3, 1, W - 2, SMITHING_TABLE);
            }
            case "library" -> {
                for (int x = 1; x <= L - 2; x++) for (int y = 1; y <= 4; y++) rm.set(x, y, 1, BOOKSHELF);
                rm.set(3, 1, 4, ENCHANTING_TABLE);
                rm.set(5, 1, 4, ENCHANTING_TABLE);
                rm.set(4, 1, 6, LECTERN);
                cf(rm, L - 2, 1, 4, BlockFace.WEST, "library");
                cf(rm, L - 2, 1, 6, BlockFace.WEST, "library");
            }
            case "enchant" -> {
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != 2) continue;
                        if (dx == 0 && dz == -2) continue;
                        rm.set(cx + dx, 1, cz + dz, BOOKSHELF);
                        rm.set(cx + dx, 2, cz + dz, BOOKSHELF);
                    }
                rm.set(cx, 1, cz, ENCHANTING_TABLE);
                rm.set(1, 1, 1, GRINDSTONE);
                rm.stock(2, 1, 1, CHEST, BlockFace.SOUTH, LAPIS_LAZULI);
                rm.stock(L - 2, 1, 1, LIME_SHULKER_BOX, BlockFace.UP, EXPERIENCE_BOTTLE);
            }
            case "vault" -> {
                rm.fill(cx - 2, 1, cz - 2, cx + 2, 3, cz + 2, DEEPSLATE_TILES);
                rm.fill(cx - 1, 1, cz - 1, cx + 1, 3, cz + 1, AIR);
                rm.stockContainer(cx - 1, 1, cz, CHEST, BlockFace.EAST, "base_vault");
                rm.stockContainer(cx + 1, 1, cz, CHEST, BlockFace.WEST, "base_vault");
                rm.stockContainer(cx, 1, cz + 1, CHEST, BlockFace.NORTH, "base_vault");
                rm.set(cx, 1, cz - 1, GOLD_BLOCK);
                rm.set(cx - 1, 1, cz - 1, EMERALD_BLOCK);
            }
            case "shulker" -> {
                Material[] boxes = { RED_SHULKER_BOX, BLUE_SHULKER_BOX, PURPLE_SHULKER_BOX, LIME_SHULKER_BOX,
                    ORANGE_SHULKER_BOX, WHITE_SHULKER_BOX, CYAN_SHULKER_BOX, YELLOW_SHULKER_BOX };
                Material[] kit = { TOTEM_OF_UNDYING, ENDER_PEARL, GOLDEN_APPLE, EXPERIENCE_BOTTLE,
                    FIREWORK_ROCKET, COOKED_BEEF, ARROW, OBSIDIAN };
                int i = 0;
                for (int x = 2; x <= L - 3; x += 2) {
                    rm.stock(x, 1, 1, boxes[i % 8], BlockFace.UP, kit[i % 8]);
                    rm.stock(x, 1, W - 2, boxes[(i + 3) % 8], BlockFace.UP, kit[(i + 3) % 8]);
                    i++;
                }
            }
            case "elytra" -> {
                for (int x = 3; x <= L - 4; x += 4) rm.armorStand(x, 1, 2, 0f, new Material[] { null, ELYTRA, null, null, null });
                for (int z : new int[] { 4, 6 }) { rm.stock(L - 2, 1, z, CHEST, BlockFace.WEST, ELYTRA); rm.frame(L - 3, 1, z, BlockFace.WEST, ELYTRA); }
                rm.stock(L - 2, 1, 8, CHEST, BlockFace.WEST, FIREWORK_ROCKET);
                rm.frame(L - 3, 1, 8, BlockFace.WEST, FIREWORK_ROCKET);
            }
            case "tnt" -> tntRoom(rm);
            case "iron" -> ironRoom(rm);
            case "grinder" -> {
                cage(rm, cx, cz, randMob(r));
                Material[] drops = { BONE, GUNPOWDER, STRING, ARROW };
                int[][] cs = { { 1, 1 }, { L - 2, 1 }, { 1, W - 2 }, { L - 2, W - 2 } };
                for (int i = 0; i < 4; i++) rm.stock(cs[i][0], 1, cs[i][1], CHEST, cs[i][0] == 1 ? BlockFace.EAST : BlockFace.WEST, drops[i]);
            }
            case "barracks" -> {
                Material[] beds = { RED_BED, BLUE_BED, WHITE_BED, GREEN_BED };
                int i = 0;
                for (int x = 2; x <= L - 3; x += 3) {
                    rm.bed(x, 1, 1, BlockFace.SOUTH, beds[i % 4]);
                    rm.bed(x, 1, W - 2, BlockFace.NORTH, beds[(i + 1) % 4]);
                    i++;
                }
                rm.container(1, 1, cz, CHEST, BlockFace.EAST, "base_living", 4, 8);
            }
            case "kitchen" -> {
                for (int x = 2; x <= L - 3; x++) rm.set(x, 1, 1, x % 3 == 0 ? SMOKER : x % 3 == 1 ? FURNACE : BLAST_FURNACE);
                rm.set(cx, 1, cz, CAMPFIRE);
                rm.set(2, 1, 3, COMPOSTER);
                Material[] food = { COOKED_BEEF, BREAD, COOKED_PORKCHOP, BAKED_POTATO, GOLDEN_CARROT, COOKED_SALMON };
                for (int i = 0; i < 6; i++) {
                    int x = 2 + 2 * i;
                    if (x <= L - 3) rm.stock(x, 1, W - 2, BARREL, BlockFace.UP, food[i]);
                }
            }
            case "storage" -> chestRows(rm, HALL_TABLES, 2);
            default -> { }
        }
    }
}
