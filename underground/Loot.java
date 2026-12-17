package dev.ugen;

import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.*;

import static org.bukkit.Material.*;

/** Loot berbobot: tiap tabel = campuran beberapa pool, jadi isi chest selalu beda-beda. */
final class Loot {
    private record E(Material m, int min, int max, int w) {}

    private static final Map<String, List<E>> POOLS = new HashMap<>();
    private static final Map<String, Map<String, Integer>> TABLES = new HashMap<>();

    private static E e(Material m, int min, int max, int w) { return new E(m, min, max, w); }
    private static void pool(String n, E... es) { POOLS.put(n, List.of(es)); }
    private static void table(String n, Object... kv) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], (Integer) kv[i + 1]);
        TABLES.put(n, m);
    }

    static {
        pool("FOOD", e(BREAD, 2, 8, 10), e(COOKED_BEEF, 4, 16, 10), e(COOKED_PORKCHOP, 4, 16, 10),
            e(COOKED_CHICKEN, 4, 12, 8), e(BAKED_POTATO, 6, 20, 8), e(GOLDEN_CARROT, 2, 8, 6),
            e(APPLE, 2, 8, 6), e(PUMPKIN_PIE, 2, 8, 5), e(COOKED_SALMON, 3, 10, 5), e(GOLDEN_APPLE, 1, 2, 2));
        pool("CROP", e(WHEAT, 8, 32, 10), e(WHEAT_SEEDS, 8, 24, 8), e(CARROT, 8, 32, 9), e(POTATO, 8, 32, 9),
            e(BEETROOT, 6, 20, 6), e(MELON_SLICE, 8, 24, 6), e(PUMPKIN, 2, 8, 5), e(SUGAR_CANE, 8, 24, 6),
            e(BAMBOO, 8, 24, 5), e(COCOA_BEANS, 4, 12, 4), e(NETHER_WART, 4, 16, 4), e(HAY_BLOCK, 2, 8, 4),
            e(BONE_MEAL, 8, 32, 7));
        pool("FARMTOOL", e(IRON_HOE, 1, 1, 6), e(DIAMOND_HOE, 1, 1, 2), e(WATER_BUCKET, 1, 1, 4), e(BUCKET, 1, 1, 4),
            e(SHEARS, 1, 1, 4), e(COMPOSTER, 1, 2, 4), e(HOPPER, 2, 8, 5), e(LEAD, 1, 3, 3), e(NAME_TAG, 1, 1, 2),
            e(SADDLE, 1, 1, 2));
        pool("MOB", e(ROTTEN_FLESH, 8, 32, 8), e(BONE, 6, 24, 8), e(STRING, 6, 20, 8), e(GUNPOWDER, 4, 16, 7),
            e(ARROW, 8, 32, 7), e(SPIDER_EYE, 3, 10, 5), e(ENDER_PEARL, 1, 4, 2), e(SLIME_BALL, 2, 8, 3),
            e(LEATHER, 4, 12, 5), e(FEATHER, 6, 20, 5), e(WHITE_WOOL, 4, 16, 4));
        pool("ORE", e(COAL, 8, 32, 10), e(RAW_IRON, 6, 24, 9), e(RAW_COPPER, 8, 32, 8), e(RAW_GOLD, 4, 16, 6),
            e(IRON_INGOT, 4, 20, 8), e(GOLD_INGOT, 3, 12, 6), e(COPPER_INGOT, 8, 24, 6), e(REDSTONE, 8, 32, 7),
            e(LAPIS_LAZULI, 6, 24, 6), e(DIAMOND, 1, 6, 3), e(EMERALD, 1, 6, 3), e(IRON_BLOCK, 1, 3, 2),
            e(GOLD_BLOCK, 1, 2, 2), e(DIAMOND_BLOCK, 1, 1, 1), e(NETHERITE_SCRAP, 1, 2, 1), e(ANCIENT_DEBRIS, 1, 1, 1));
        pool("GEAR_IRON", e(IRON_SWORD, 1, 1, 6), e(IRON_PICKAXE, 1, 1, 6), e(IRON_AXE, 1, 1, 5), e(IRON_SHOVEL, 1, 1, 4),
            e(IRON_HELMET, 1, 1, 5), e(IRON_CHESTPLATE, 1, 1, 5), e(IRON_LEGGINGS, 1, 1, 5), e(IRON_BOOTS, 1, 1, 5),
            e(SHIELD, 1, 1, 4), e(BOW, 1, 1, 4), e(CROSSBOW, 1, 1, 3));
        pool("GEAR_DIA", e(DIAMOND_SWORD, 1, 1, 4), e(DIAMOND_PICKAXE, 1, 1, 4), e(DIAMOND_AXE, 1, 1, 3),
            e(DIAMOND_SHOVEL, 1, 1, 3), e(DIAMOND_HELMET, 1, 1, 3), e(DIAMOND_CHESTPLATE, 1, 1, 3),
            e(DIAMOND_LEGGINGS, 1, 1, 3), e(DIAMOND_BOOTS, 1, 1, 3));
        pool("GEAR_NETH", e(NETHERITE_INGOT, 1, 2, 4), e(NETHERITE_SWORD, 1, 1, 1), e(NETHERITE_PICKAXE, 1, 1, 1),
            e(NETHERITE_HELMET, 1, 1, 1), e(NETHERITE_CHESTPLATE, 1, 1, 1), e(ELYTRA, 1, 1, 1),
            e(TOTEM_OF_UNDYING, 1, 1, 3), e(ENCHANTED_GOLDEN_APPLE, 1, 1, 1));
        pool("UTIL", e(ENDER_PEARL, 2, 8, 6), e(EXPERIENCE_BOTTLE, 8, 32, 8), e(TNT, 4, 16, 5), e(OBSIDIAN, 4, 16, 5),
            e(FLINT_AND_STEEL, 1, 1, 3), e(COMPASS, 1, 1, 3), e(CLOCK, 1, 1, 3), e(ENDER_EYE, 1, 4, 3),
            e(FIREWORK_ROCKET, 8, 32, 4), e(LAVA_BUCKET, 1, 1, 2), e(WATER_BUCKET, 1, 1, 3), e(COBWEB, 4, 12, 3),
            e(ENDER_CHEST, 1, 1, 1));
        pool("BUILD", e(STONE_BRICKS, 16, 64, 8), e(DEEPSLATE_BRICKS, 16, 64, 6), e(COBBLESTONE, 32, 64, 8),
            e(COBBLED_DEEPSLATE, 32, 64, 6), e(OAK_PLANKS, 16, 64, 6), e(SPRUCE_LOG, 8, 32, 5), e(GLASS, 8, 32, 4),
            e(TORCH, 16, 64, 8), e(LANTERN, 4, 12, 4), e(IRON_BARS, 8, 24, 4), e(SCAFFOLDING, 8, 24, 3), e(RAIL, 8, 32, 4));
        pool("REDSTONE", e(REDSTONE, 8, 32, 8), e(REPEATER, 2, 6, 5), e(COMPARATOR, 1, 4, 4), e(OBSERVER, 2, 8, 5),
            e(PISTON, 2, 8, 5), e(STICKY_PISTON, 1, 4, 3), e(HOPPER, 2, 8, 5), e(DISPENSER, 1, 4, 3),
            e(DROPPER, 1, 4, 3), e(REDSTONE_BLOCK, 1, 4, 3), e(SLIME_BLOCK, 1, 4, 3));

        table("farm_basic", "CROP", 60, "FOOD", 20, "FARMTOOL", 15, "MOB", 5);
        table("farm_big", "CROP", 45, "FOOD", 20, "FARMTOOL", 12, "MOB", 15, "UTIL", 5, "ORE", 3);
        table("farm_mega", "CROP", 30, "FOOD", 15, "MOB", 20, "FARMTOOL", 8, "UTIL", 10, "ORE", 10, "REDSTONE", 5,
            "GEAR_IRON", 3, "GEAR_DIA", 2);
        table("stash_gear", "GEAR_IRON", 40, "GEAR_DIA", 25, "GEAR_NETH", 5, "FOOD", 10, "UTIL", 15, "ORE", 5);
        table("stash_ore", "ORE", 80, "BUILD", 5, "UTIL", 10, "REDSTONE", 5);
        table("stash_supply", "FOOD", 30, "BUILD", 25, "UTIL", 20, "REDSTONE", 15, "FARMTOOL", 10);
        table("stash_rare", "GEAR_NETH", 40, "GEAR_DIA", 25, "ORE", 25, "UTIL", 10);
        table("base_living", "FOOD", 25, "BUILD", 25, "CROP", 15, "UTIL", 15, "ORE", 10, "GEAR_IRON", 10);
        table("base_military", "GEAR_IRON", 35, "GEAR_DIA", 20, "MOB", 15, "UTIL", 20, "FOOD", 10);
        table("base_vault", "ORE", 45, "GEAR_DIA", 20, "GEAR_NETH", 12, "UTIL", 18, "REDSTONE", 5);
        table("base_miner", "ORE", 55, "BUILD", 15, "GEAR_IRON", 15, "UTIL", 10, "REDSTONE", 5);
    }

    private static String pickPool(Map<String, Integer> m, Random r) {
        int tot = 0;
        for (int v : m.values()) tot += v;
        int x = r.nextInt(tot);
        for (Map.Entry<String, Integer> en : m.entrySet()) { x -= en.getValue(); if (x < 0) return en.getKey(); }
        return m.keySet().iterator().next();
    }

    private static E pickEntry(List<E> l, Random r) {
        int tot = 0;
        for (E e : l) tot += e.w();
        int x = r.nextInt(tot);
        for (E e : l) { x -= e.w(); if (x < 0) return e; }
        return l.get(0);
    }

    static void fill(Inventory inv, String table, int minRolls, int maxRolls, Random r) {
        Map<String, Integer> t = TABLES.get(table);
        if (t == null) return;
        int rolls = minRolls + r.nextInt(maxRolls - minRolls + 1);
        int size = inv.getSize();
        for (int i = 0; i < rolls; i++) {
            E ent = pickEntry(POOLS.get(pickPool(t, r)), r);
            int amt = Math.min(ent.min() + r.nextInt(ent.max() - ent.min() + 1), ent.m().getMaxStackSize());
            int slot = r.nextInt(size);
            for (int k = 0; k < size && inv.getItem(slot) != null; k++) slot = (slot + 1) % size;
            if (inv.getItem(slot) == null) inv.setItem(slot, new ItemStack(ent.m(), amt));
        }
    }
}
