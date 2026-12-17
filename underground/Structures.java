package dev.ugen;

import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;

import java.util.Random;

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

    static void build(StructureType t, int v, Builder b) {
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

    // ---------- STASH (7x4x7) ----------
    private static void stash(Builder b, int v) {
        switch (v) {
            case 0 -> {
                b.container(1, 1, 2, CHEST, BlockFace.EAST, "stash_gear", 4, 8);
                b.container(1, 1, 4, CHEST, BlockFace.EAST, "stash_gear", 4, 8);
                b.container(5, 1, 2, CHEST, BlockFace.WEST, "stash_gear", 4, 8);
                b.container(5, 1, 4, CHEST, BlockFace.WEST, "stash_gear", 4, 8);
                b.set(3, 1, 3, ANVIL);
                b.set(3, 1, 1, ENCHANTING_TABLE);
            }
            case 1 -> {
                for (int z : new int[] { 1, 3, 5 }) b.container(1, 1, z, BARREL, BlockFace.UP, "stash_ore", 6, 10);
                b.container(3, 1, 1, CHEST, BlockFace.SOUTH, "stash_ore", 6, 10);
                b.set(5, 1, 1, IRON_BLOCK); b.set(5, 2, 1, IRON_BLOCK); b.set(5, 1, 2, IRON_BLOCK);
                b.set(5, 1, 4, GOLD_BLOCK);
                b.set(5, 1, 5, DIAMOND_BLOCK);
            }
            case 2 -> {
                b.container(1, 1, 1, PURPLE_SHULKER_BOX, BlockFace.UP, "stash_supply", 6, 10);
                b.container(1, 1, 3, PURPLE_SHULKER_BOX, BlockFace.UP, "stash_supply", 6, 10);
                b.container(5, 1, 2, CHEST, BlockFace.WEST, "stash_supply", 6, 10);
                b.container(5, 1, 4, CHEST, BlockFace.WEST, "stash_supply", 6, 10);
                b.container(3, 1, 5, BARREL, BlockFace.UP, "stash_supply", 5, 9);
            }
            case 3 -> {
                b.fill(2, 1, 2, 4, 2, 4, OBSIDIAN);
                b.container(3, 1, 3, CHEST, BlockFace.NORTH, "stash_rare", 8, 12);
                b.container(1, 1, 1, BARREL, BlockFace.UP, "stash_supply", 4, 8);
                b.container(5, 1, 5, BARREL, BlockFace.UP, "stash_supply", 4, 8);
            }
            default -> {
                b.container(3, 1, 5, CHEST, BlockFace.NORTH, "stash_gear", 8, 12);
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
}
