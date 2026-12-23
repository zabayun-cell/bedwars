package dev.ugen;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

import java.util.*;

import static org.bukkit.Material.*;

/** Loot berbobot. Gear yang keluar sudah terpakai (durability berkurang) dan ber-enchant seperti punya pemain. */
final class Loot {
    private record E(Material m, int min, int max, int w) {}

    private static final Map<String, List<E>> POOLS = new HashMap<>();
    private static final Map<String, Map<String, Integer>> TABLES = new HashMap<>();
    private static final Map<String, Enchantment> ENC = new HashMap<>();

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
        pool("GEAR_NETH", e(NETHERITE_INGOT, 1, 2, 4), e(NETHERITE_SWORD, 1, 1, 2), e(NETHERITE_PICKAXE, 1, 1, 2),
            e(NETHERITE_AXE, 1, 1, 1), e(NETHERITE_HELMET, 1, 1, 2), e(NETHERITE_CHESTPLATE, 1, 1, 2),
            e(NETHERITE_LEGGINGS, 1, 1, 2), e(NETHERITE_BOOTS, 1, 1, 2), e(ELYTRA, 1, 1, 1),
            e(TOTEM_OF_UNDYING, 1, 1, 3), e(ENCHANTED_GOLDEN_APPLE, 1, 1, 1));
        pool("BOOKS", e(ENCHANTED_BOOK, 1, 1, 1));
        pool("LIB", e(PAPER, 8, 24, 8), e(BOOK, 4, 16, 8), e(LAPIS_LAZULI, 8, 32, 8), e(EXPERIENCE_BOTTLE, 8, 32, 7),
            e(BOOKSHELF, 2, 8, 5), e(GLASS_BOTTLE, 4, 12, 4), e(INK_SAC, 4, 12, 4), e(FEATHER, 4, 12, 3),
            e(NAME_TAG, 1, 1, 2), e(WRITABLE_BOOK, 1, 1, 2));
        pool("JUNK", e(ROTTEN_FLESH, 2, 8, 8), e(BONE, 2, 6, 6), e(STRING, 2, 6, 6), e(COBBLESTONE, 4, 16, 8),
            e(TORCH, 2, 8, 6), e(STICK, 4, 12, 6), e(BREAD, 1, 3, 4), e(COAL, 2, 6, 5), e(IRON_NUGGET, 3, 9, 5),
            e(ARROW, 2, 8, 4), e(STONE_PICKAXE, 1, 1, 3), e(LEATHER_BOOTS, 1, 1, 2), e(LEATHER_HELMET, 1, 1, 2));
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
        table("stash_gear", "GEAR_IRON", 40, "GEAR_DIA", 16, "GEAR_NETH", 2, "BOOKS", 6, "FOOD", 10, "UTIL", 20, "ORE", 6);
        table("stash_ore", "ORE", 80, "BUILD", 5, "UTIL", 10, "REDSTONE", 5);
        table("stash_supply", "FOOD", 30, "BUILD", 25, "UTIL", 20, "REDSTONE", 15, "FARMTOOL", 10);
        table("stash_rare", "GEAR_NETH", 12, "GEAR_DIA", 25, "BOOKS", 10, "ORE", 33, "UTIL", 20);
        table("base_living", "FOOD", 25, "BUILD", 25, "CROP", 15, "UTIL", 15, "ORE", 10, "GEAR_IRON", 10);
        table("base_military", "GEAR_IRON", 40, "GEAR_DIA", 12, "BOOKS", 5, "MOB", 14, "UTIL", 19, "FOOD", 10);
        table("base_vault", "ORE", 45, "GEAR_DIA", 14, "GEAR_NETH", 4, "BOOKS", 6, "UTIL", 26, "REDSTONE", 5);
        table("base_miner", "ORE", 55, "BUILD", 15, "GEAR_IRON", 15, "UTIL", 10, "REDSTONE", 5);
        table("raided", "JUNK", 75, "FOOD", 10, "GEAR_IRON", 10, "UTIL", 5);
        table("library", "BOOKS", 50, "LIB", 40, "UTIL", 10);
        table("armory", "GEAR_IRON", 32, "GEAR_DIA", 28, "GEAR_NETH", 3, "BOOKS", 8, "UTIL", 19, "ORE", 10);
    }

    // ---------- enchant & durability ----------
    private static Enchantment enc(String key) {
        return ENC.computeIfAbsent(key, k -> org.bukkit.Registry.ENCHANTMENT.get(NamespacedKey.minecraft(k)));
    }

    private static void add(ItemStack it, String key, int lvl) {
        Enchantment en = enc(key);
        if (en != null) it.addUnsafeEnchantment(en, lvl);
    }

    private static int lv(Random r, int max, boolean hi) {
        int top = hi ? max : Math.max(1, max - 1);
        return 1 + r.nextInt(top);
    }

    private static boolean isGear(Material m) {
        String n = m.name();
        return n.endsWith("_SWORD") || n.endsWith("_PICKAXE") || n.endsWith("_AXE") || n.endsWith("_SHOVEL")
            || n.endsWith("_HOE") || n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS")
            || n.endsWith("_BOOTS") || m == BOW || m == CROSSBOW || m == SHIELD || m == ELYTRA || m == SHEARS;
    }

    private static void enchant(ItemStack it, Material m, Random r) {
        String n = m.name();
        boolean hi = n.startsWith("NETHERITE") || n.startsWith("DIAMOND");
        if (n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")) {
            double d = r.nextDouble();
            add(it, d < 0.70 ? "protection" : d < 0.80 ? "blast_protection" : d < 0.90 ? "projectile_protection" : "fire_protection", lv(r, 4, hi));
            if (r.nextDouble() < 0.60) add(it, "unbreaking", lv(r, 3, hi));
            if (r.nextDouble() < 0.20) add(it, "mending", 1);
            if (n.endsWith("_HELMET")) {
                if (r.nextDouble() < 0.25) add(it, "respiration", lv(r, 3, hi));
                if (r.nextDouble() < 0.20) add(it, "aqua_affinity", 1);
            }
            if (n.endsWith("_BOOTS")) {
                if (r.nextDouble() < 0.35) add(it, "feather_falling", lv(r, 4, hi));
                if (r.nextDouble() < 0.15) add(it, "depth_strider", lv(r, 3, hi));
            }
            if (r.nextDouble() < 0.04) add(it, "thorns", lv(r, 3, false));
        } else if (n.endsWith("_SWORD")) {
            add(it, r.nextDouble() < 0.85 ? "sharpness" : (r.nextBoolean() ? "smite" : "bane_of_arthropods"), lv(r, 5, hi));
            if (r.nextDouble() < 0.55) add(it, "unbreaking", lv(r, 3, hi));
            if (r.nextDouble() < 0.20) add(it, "mending", 1);
            if (r.nextDouble() < 0.20) add(it, "looting", lv(r, 3, hi));
            if (r.nextDouble() < 0.15) add(it, "fire_aspect", lv(r, 2, hi));
            if (r.nextDouble() < 0.25) add(it, "sweeping_edge", lv(r, 3, hi));
            if (r.nextDouble() < 0.08) add(it, "knockback", lv(r, 2, false));
        } else if (n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") || n.endsWith("_AXE") || n.endsWith("_HOE")) {
            add(it, "efficiency", lv(r, 5, hi));
            if (r.nextDouble() < 0.55) add(it, "unbreaking", lv(r, 3, hi));
            if (r.nextDouble() < 0.20) add(it, "mending", 1);
            double d = r.nextDouble();
            if (d < 0.25) add(it, "fortune", lv(r, 3, hi)); else if (d < 0.35) add(it, "silk_touch", 1);
        } else if (m == BOW) {
            add(it, "power", lv(r, 5, hi));
            if (r.nextDouble() < 0.50) add(it, "unbreaking", lv(r, 3, hi));
            if (r.nextDouble() < 0.15) add(it, "infinity", 1); else if (r.nextDouble() < 0.20) add(it, "mending", 1);
            if (r.nextDouble() < 0.12) add(it, "flame", 1);
            if (r.nextDouble() < 0.12) add(it, "punch", 1 + r.nextInt(2));
        } else if (m == CROSSBOW) {
            add(it, "quick_charge", lv(r, 3, hi));
            if (r.nextDouble() < 0.15) add(it, "multishot", 1); else if (r.nextDouble() < 0.25) add(it, "piercing", lv(r, 4, hi));
            if (r.nextDouble() < 0.50) add(it, "unbreaking", lv(r, 3, hi));
            if (r.nextDouble() < 0.20) add(it, "mending", 1);
        } else {
            if (r.nextDouble() < 0.60) add(it, "unbreaking", lv(r, 3, false));
            if (r.nextDouble() < 0.20) add(it, "mending", 1);
        }
    }

    private static final String[][] BOOK_ENCH = {
        {"mending", "1"}, {"unbreaking", "3"}, {"protection", "4"}, {"sharpness", "5"}, {"efficiency", "5"},
        {"fortune", "3"}, {"looting", "3"}, {"feather_falling", "4"}, {"power", "5"}, {"depth_strider", "3"},
        {"respiration", "3"}, {"sweeping_edge", "3"}, {"fire_aspect", "2"}, {"silk_touch", "1"},
        {"infinity", "1"}, {"blast_protection", "4"}, {"thorns", "3"}
    };

    private static ItemStack book(Random r) {
        ItemStack b = new ItemStack(Material.ENCHANTED_BOOK);
        if (b.getItemMeta() instanceof EnchantmentStorageMeta meta) {
            int n = 1 + (r.nextDouble() < 0.25 ? 1 : 0);
            for (int i = 0; i < n; i++) {
                String[] be = BOOK_ENCH[r.nextInt(BOOK_ENCH.length)];
                if (be[0].equals("mending") && r.nextDouble() < 0.75) be = BOOK_ENCH[1 + r.nextInt(BOOK_ENCH.length - 1)];
                Enchantment en = enc(be[0]);
                if (en == null) continue;
                int max = Integer.parseInt(be[1]);
                meta.addStoredEnchant(en, 1 + r.nextInt(max), true);
            }
            b.setItemMeta(meta);
        }
        return b;
    }

    /** Bikin item; gear dibuat "bekas pakai": durability berkurang + enchant realistis. */
    static ItemStack makeItem(Material m, int amt, Random r, boolean worn) {
        if (m == Material.ENCHANTED_BOOK) return book(r);
        ItemStack it = new ItemStack(m, amt);
        if (!isGear(m)) return it;
        int max = m.getMaxDurability();
        if (max > 0 && it.getItemMeta() instanceof Damageable d) {
            double frac = worn ? 0.55 + 0.42 * r.nextDouble()
                : m == ELYTRA ? 0.40 + 0.55 * r.nextDouble() : 0.25 + 0.70 * r.nextDouble();
            d.setDamage(Math.min(max - 1, (int) (max * frac)));
            it.setItemMeta(d);
        }
        String n = m.name();
        double chance = n.startsWith("NETHERITE") ? 0.65 : n.startsWith("DIAMOND") ? 0.50
            : (n.startsWith("IRON") || n.startsWith("CHAINMAIL")) ? 0.25 : (m == ELYTRA || m == BOW || m == CROSSBOW) ? 0.35 : 0.12;
        if (worn) chance *= 0.15;
        if (r.nextDouble() < chance) enchant(it, m, r);
        return it;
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

    /** Batas jumlah per container untuk item langka/kuat. */
    private static int capFor(Material m, Random r) {
        String n = m.name();
        if (n.startsWith("NETHERITE_") && !n.equals("NETHERITE_INGOT") && !n.equals("NETHERITE_SCRAP")) return 1 + r.nextInt(2);
        switch (n) {
            case "ELYTRA": return 1 + r.nextInt(2);
            case "ENCHANTED_GOLDEN_APPLE":
            case "TOTEM_OF_UNDYING": return 2 + r.nextInt(3);
            case "NETHERITE_INGOT": return 2 + r.nextInt(3);
            case "NETHERITE_SCRAP":
            case "ANCIENT_DEBRIS": return 3 + r.nextInt(4);
            case "DIAMOND_BLOCK": return 2 + r.nextInt(3);
            case "DIAMOND": return 8 + r.nextInt(12);
            case "EMERALD": return 8 + r.nextInt(16);
            case "GOLD_BLOCK": return 4 + r.nextInt(6);
            case "IRON_BLOCK": return 6 + r.nextInt(8);
            case "ENCHANTED_BOOK": return 3 + r.nextInt(5);
            case "GOLDEN_APPLE": return 6 + r.nextInt(10);
            case "ENDER_PEARL": return 8 + r.nextInt(9);
            case "EXPERIENCE_BOTTLE":
            case "FIREWORK_ROCKET": return 16 + r.nextInt(24);
            case "TNT": return 16 + r.nextInt(17);
            case "ENDER_CHEST": return 1 + r.nextInt(2);
            default: break;
        }
        if (n.startsWith("DIAMOND_") && isGear(m)) return 3 + r.nextInt(4);
        if (isGear(m)) return 5 + r.nextInt(6);
        return Integer.MAX_VALUE;
    }

    /** Isi container dengan SATU jenis item saja (stack penuh berjejer / gear sejenis). Mengembalikan jenis item. */
    static Material fillWith(Inventory inv, Material m, Random r) {
        int size = inv.getSize();
        int max = m.getMaxStackSize();
        int slots = max > 1
            ? Math.max(3, (int) (size * (0.5 + 0.5 * r.nextDouble())))
            : Math.max(4, 6 + r.nextInt(Math.max(1, size - 5)));
        slots = Math.min(slots, size);
        int want = max > 1 ? (slots - 1) * max + 1 + r.nextInt(max) : slots;
        int total = Math.min(want, capFor(m, r));
        for (int i = 0; i < size && total > 0; i++) {
            int amt = Math.min(max, total);
            inv.setItem(i, makeItem(m, amt, r, false));
            total -= amt;
        }
        return m;
    }

    /** Pilih satu item dari tabel, lalu isi seluruh container dengan item itu. */
    static Material fillUniform(Inventory inv, String table, Random r) {
        Map<String, Integer> t = TABLES.get(table);
        if (t == null) return null;
        E ent = pickEntry(POOLS.get(pickPool(t, r)), r);
        return fillWith(inv, ent.m(), r);
    }

    static void fill(Inventory inv, String table, int minRolls, int maxRolls, Random r) {
        Map<String, Integer> t = TABLES.get(table);
        if (t == null) return;
        boolean worn = table.equals("raided");
        int rolls = minRolls + r.nextInt(maxRolls - minRolls + 1);
        int size = inv.getSize();
        for (int i = 0; i < rolls; i++) {
            E ent = pickEntry(POOLS.get(pickPool(t, r)), r);
            int amt = Math.min(ent.min() + r.nextInt(ent.max() - ent.min() + 1), ent.m().getMaxStackSize());
            int slot = r.nextInt(size);
            for (int k = 0; k < size && inv.getItem(slot) != null; k++) slot = (slot + 1) % size;
            if (inv.getItem(slot) == null) inv.setItem(slot, makeItem(ent.m(), amt, r, worn));
        }
    }
}
