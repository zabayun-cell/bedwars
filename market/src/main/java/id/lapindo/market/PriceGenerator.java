package id.lapindo.market;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static java.util.Map.entry;

/** Membuat prices.yml berisi harga jual tiap item (beda-beda) berdasarkan nama item. */
final class PriceGenerator {
    static final int VERSION = 3;

    private static final Map<String, Double> EXACT = new HashMap<>();

    private static final Map<String, Double> TIER = Map.of(
            "WOODEN", 0.8, "STONE", 0.5, "COPPER", 5.0, "IRON", 15.0, "GOLDEN", 25.0,
            "DIAMOND", 150.0, "LEATHER", 3.0, "CHAINMAIL", 12.0);
    private static final Map<String, Integer> PIECE = Map.ofEntries(
            entry("PICKAXE", 3), entry("AXE", 3), entry("SWORD", 2), entry("SHOVEL", 1),
            entry("HOE", 2), entry("SPEAR", 2), entry("HELMET", 5), entry("CHESTPLATE", 8),
            entry("LEGGINGS", 7), entry("BOOTS", 4), entry("HORSE_ARMOR", 6));
    private static final Set<String> TOOLS = Set.of("PICKAXE", "AXE", "SWORD", "SHOVEL", "HOE", "SPEAR");

    private static final String[] WOODS = {"DARK_OAK", "PALE_OAK", "OAK", "SPRUCE", "BIRCH", "JUNGLE",
            "ACACIA", "MANGROVE", "CHERRY", "BAMBOO", "CRIMSON", "WARPED"};
    private static final LinkedHashMap<String, Double> WOOD_SUFFIX = new LinkedHashMap<>();

    private static final String[] COLORS = {"LIGHT_BLUE", "LIGHT_GRAY", "WHITE", "ORANGE", "MAGENTA", "YELLOW",
            "LIME", "PINK", "GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"};
    private static final LinkedHashMap<String, Double> COLOR_SUFFIX = new LinkedHashMap<>();

    private static final LinkedHashMap<String, Double> STONE = new LinkedHashMap<>();

    private PriceGenerator() {}

    private static void p(double v, String... names) {
        for (String n : names) EXACT.put(n, v);
    }

    private static void nine(String block, String base) {
        EXACT.put(block, Util.round2(EXACT.get(base) * 9));
    }

    static {
        // ---- kayu ----
        String[][] ws = {{"_HANGING_SIGN", "5"}, {"_SIGN", "2.5"}, {"_FENCE_GATE", "2.5"}, {"_FENCE", "1.2"},
                {"_CHEST_BOAT", "9"}, {"_CHEST_RAFT", "9"}, {"_BOAT", "6"}, {"_RAFT", "6"},
                {"_PRESSURE_PLATE", "1.6"}, {"_TRAPDOOR", "2.5"}, {"_DOOR", "2"}, {"_BUTTON", "0.8"},
                {"_SLAB", "0.4"}, {"_STAIRS", "1.2"}, {"_PLANKS", "0.8"}, {"_MOSAIC", "0.8"},
                {"_SAPLING", "2"}, {"_PROPAGULE", "2"}, {"_LEAVES", "0.3"}, {"_SHELF", "3"},
                {"_LOG", "3"}, {"_WOOD", "3"}, {"_STEM", "3"}, {"_HYPHAE", "3"}, {"_BLOCK", "3"}};
        for (String[] w : ws) WOOD_SUFFIX.put(w[0], Double.parseDouble(w[1]));

        // ---- warna ----
        String[][] cs = {{"_CONCRETE_POWDER", "1"}, {"_CONCRETE", "1.2"}, {"_GLAZED_TERRACOTTA", "2.5"},
                {"_TERRACOTTA", "1.5"}, {"_STAINED_GLASS_PANE", "0.4"}, {"_STAINED_GLASS", "1.2"},
                {"_WOOL", "3"}, {"_CARPET", "1.5"}, {"_BED", "12"}, {"_DYE", "1.5"}, {"_BANNER", "8"},
                {"_SHULKER_BOX", "420"}, {"_CANDLE", "3"}, {"_BUNDLE", "15"}, {"_HARNESS", "40"}};
        for (String[] c : cs) COLOR_SUFFIX.put(c[0], Double.parseDouble(c[1]));

        // ---- batu ----
        String[][] ss = {{"RED_NETHER_BRICK", "2.5"}, {"NETHER_BRICK", "2"}, {"MUD_BRICK", "1.5"},
                {"RESIN_BRICK", "3"}, {"PRISMARINE", "5"}, {"QUARTZ", "4"}, {"PURPUR", "3"},
                {"END_STONE", "1.2"}, {"BLACKSTONE", "1.2"}, {"DEEPSLATE", "0.8"}, {"TUFF", "0.7"},
                {"SANDSTONE", "1"}, {"COBBLESTONE", "0.5"}, {"ANDESITE", "0.6"}, {"DIORITE", "0.6"},
                {"GRANITE", "0.6"}, {"BASALT", "0.8"}, {"CALCITE", "1"}, {"DRIPSTONE", "1"},
                {"STONE", "0.6"}, {"BRICK", "2"}};
        for (String[] s : ss) STONE.put(s[0], Double.parseDouble(s[1]));

        // ---- mineral ----
        p(5, "COAL");
        p(4, "CHARCOAL");
        p(5, "COPPER_INGOT");
        p(3.5, "RAW_COPPER");
        p(15, "IRON_INGOT");
        p(10, "RAW_IRON");
        p(25, "GOLD_INGOT");
        p(18, "RAW_GOLD");
        p(150, "DIAMOND");
        p(80, "EMERALD");
        p(4, "LAPIS_LAZULI");
        p(3, "REDSTONE");
        p(3, "QUARTZ");
        p(6, "AMETHYST_SHARD");
        p(300, "NETHERITE_SCRAP");
        p(1500, "NETHERITE_INGOT");
        p(320, "ANCIENT_DEBRIS");
        p(1.7, "IRON_NUGGET");
        p(2.8, "GOLD_NUGGET");
        nine("COAL_BLOCK", "COAL");
        nine("COPPER_BLOCK", "COPPER_INGOT");
        nine("IRON_BLOCK", "IRON_INGOT");
        nine("GOLD_BLOCK", "GOLD_INGOT");
        nine("DIAMOND_BLOCK", "DIAMOND");
        nine("EMERALD_BLOCK", "EMERALD");
        nine("LAPIS_BLOCK", "LAPIS_LAZULI");
        nine("REDSTONE_BLOCK", "REDSTONE");
        nine("NETHERITE_BLOCK", "NETHERITE_INGOT");
        nine("RAW_COPPER_BLOCK", "RAW_COPPER");
        nine("RAW_IRON_BLOCK", "RAW_IRON");
        nine("RAW_GOLD_BLOCK", "RAW_GOLD");
        p(24, "AMETHYST_BLOCK");
        p(6, "COAL_ORE");
        p(7, "DEEPSLATE_COAL_ORE");
        p(4, "COPPER_ORE");
        p(5, "DEEPSLATE_COPPER_ORE");
        p(12, "IRON_ORE");
        p(13, "DEEPSLATE_IRON_ORE");
        p(20, "GOLD_ORE");
        p(21, "DEEPSLATE_GOLD_ORE");
        p(14, "REDSTONE_ORE");
        p(15, "DEEPSLATE_REDSTONE_ORE");
        p(25, "LAPIS_ORE");
        p(26, "DEEPSLATE_LAPIS_ORE");
        p(160, "DIAMOND_ORE");
        p(161, "DEEPSLATE_DIAMOND_ORE");
        p(90, "EMERALD_ORE");
        p(91, "DEEPSLATE_EMERALD_ORE");
        p(15, "NETHER_GOLD_ORE");
        p(10, "NETHER_QUARTZ_ORE");

        // ---- tanah & alam ----
        p(0.25, "DIRT");
        p(0.4, "COARSE_DIRT", "ROOTED_DIRT");
        p(0.5, "GRASS_BLOCK", "SAND", "MUD", "FARMLAND", "DIRT_PATH");
        p(0.6, "RED_SAND", "PODZOL", "SNOW_BLOCK");
        p(0.4, "GRAVEL", "CLAY_BALL");
        p(4, "CLAY", "MYCELIUM");
        p(1, "ICE", "PACKED_MUD", "SOUL_SAND", "SOUL_SOIL", "GLOW_LICHEN", "SHORT_GRASS", "TALL_GRASS",
                "FERN", "LARGE_FERN", "DEAD_BUSH", "MOSS_CARPET", "FLINT", "GLASS", "GLASS_BOTTLE", "PAPER",
                "SUGAR", "EGG", "SUGAR_CANE", "SNOW", "MOSS_BLOCK");
        p(3, "PACKED_ICE");
        p(25, "BLUE_ICE");
        p(0.2, "NETHERRACK", "SNOWBALL", "BAMBOO");
        p(0.3, "KELP", "SEAGRASS", "SPORE_BLOSSOM_FILLER");
        p(0.5, "VINE", "TWISTING_VINES", "WEEPING_VINES", "CAVE_VINES");
        p(1.5, "LILY_PAD", "BIG_DRIPLEAF", "SMALL_DRIPLEAF", "HANGING_ROOTS", "AZALEA", "FLOWERING_AZALEA");
        p(0.4, "AZALEA_LEAVES", "FLOWERING_AZALEA_LEAVES");
        p(0.6, "CACTUS");
        p(4, "MAGMA_BLOCK", "NETHER_WART");
        p(12, "COBWEB", "GLOWSTONE");
        p(3, "GLOWSTONE_DUST", "NETHER_WART_BLOCK", "WARPED_WART_BLOCK");
        p(3, "CRIMSON_FUNGUS", "WARPED_FUNGUS", "RED_MUSHROOM", "BROWN_MUSHROOM");
        p(1, "CRIMSON_ROOTS", "WARPED_ROOTS", "CRIMSON_NYLIUM", "WARPED_NYLIUM");
        p(1.5, "RED_MUSHROOM_BLOCK", "BROWN_MUSHROOM_BLOCK", "MUSHROOM_STEM");
        p(15, "SHROOMLIGHT", "OBSIDIAN");
        p(25, "CRYING_OBSIDIAN");
        p(40, "SPONGE", "WET_SPONGE");
        p(9, "HAY_BLOCK");
        p(55, "SLIME_BLOCK");
        p(30, "HONEY_BLOCK");
        p(12, "HONEYCOMB_BLOCK");
        p(3, "HONEYCOMB");
        p(15, "BEEHIVE");
        p(50, "BEE_NEST");
        p(8, "HONEY_BOTTLE", "MILK_BUCKET");
        p(1, "DANDELION", "POPPY", "BLUE_ORCHID", "ALLIUM", "AZURE_BLUET", "OXEYE_DAISY", "CORNFLOWER",
                "LILY_OF_THE_VALLEY", "SUNFLOWER", "LILAC", "ROSE_BUSH", "PEONY", "PINK_PETALS", "TORCHFLOWER",
                "PITCHER_PLANT", "OPEN_EYEBLOSSOM", "CLOSED_EYEBLOSSOM", "WILDFLOWERS", "LEAF_LITTER");
        p(80, "WITHER_ROSE");
        p(3, "RED_TULIP", "ORANGE_TULIP", "WHITE_TULIP", "PINK_TULIP");

        // ---- makanan ----
        p(3, "APPLE", "BEEF", "PORKCHOP", "TROPICAL_FISH");
        p(4, "BREAD", "COOKED_CHICKEN", "COOKED_COD", "PUFFERFISH", "CHORUS_FRUIT");
        p(6, "COOKED_BEEF", "COOKED_PORKCHOP");
        p(2, "CHICKEN", "COD", "SPIDER_EYE", "BAKED_POTATO");
        p(2.5, "MUTTON", "RABBIT", "SALMON");
        p(5, "COOKED_MUTTON", "COOKED_RABBIT", "COOKED_SALMON", "MUSHROOM_STEW", "BEETROOT_SOUP", "POPPED_CHORUS_FRUIT");
        p(1, "CARROT", "POTATO", "BEETROOT", "COOKIE", "WHEAT", "SWEET_BERRIES");
        p(0.5, "POISONOUS_POTATO", "MELON_SLICE", "DRIED_KELP");
        p(2, "GLOW_BERRIES");
        p(4.5, "MELON");
        p(4, "PUMPKIN");
        p(0.3, "ROTTEN_FLESH", "WHEAT_SEEDS", "BEETROOT_SEEDS", "PUMPKIN_SEEDS", "MELON_SEEDS");
        p(8, "PUMPKIN_PIE");
        p(12, "RABBIT_STEW");
        p(10, "SUSPICIOUS_STEW");
        p(25, "CAKE");
        p(220, "GOLDEN_APPLE");
        p(2500, "ENCHANTED_GOLDEN_APPLE");
        p(23, "GOLDEN_CARROT", "GLISTERING_MELON_SLICE");

        // ---- drop mob & langka ----
        p(2, "BONE", "INK_SAC");
        p(0.7, "BONE_MEAL");
        p(1.5, "STRING");
        p(1, "FEATHER", "RABBIT_HIDE");
        p(3, "LEATHER");
        p(8, "GUNPOWDER");
        p(6, "SLIME_BALL", "GLOW_INK_SAC");
        p(60, "ENDER_PEARL");
        p(70, "ENDER_EYE");
        p(30, "BLAZE_ROD");
        p(15, "BLAZE_POWDER", "MAGMA_CREAM", "ARMADILLO_SCUTE");
        p(120, "GHAST_TEAR");
        p(20, "PHANTOM_MEMBRANE", "SCUTE");
        p(200, "SHULKER_SHELL");
        p(80, "NAUTILUS_SHELL");
        p(600, "HEART_OF_THE_SEA");
        p(5, "PRISMARINE_SHARD");
        p(8, "PRISMARINE_CRYSTALS");
        p(50, "RABBIT_FOOT");
        p(100, "TURTLE_EGG", "DRAGON_BREATH", "DISC_FRAGMENT_5", "PLAYER_HEAD");
        p(150, "ECHO_SHARD", "ENCHANTED_BOOK");
        p(20000, "DRAGON_EGG");
        p(1500, "WITHER_SKELETON_SKULL", "TRIDENT");
        p(200, "SKELETON_SKULL", "ZOMBIE_HEAD");
        p(250, "CREEPER_HEAD", "PIGLIN_HEAD");
        p(5000, "DRAGON_HEAD", "ELYTRA");
        p(1000, "TOTEM_OF_UNDYING");
        p(2000, "NETHER_STAR");
        p(4000, "BEACON");
        p(3000, "CONDUIT");
        p(250, "LODESTONE");
        p(20, "GILDED_BLACKSTONE");
        p(800, "NETHERITE_UPGRADE_SMITHING_TEMPLATE");
        p(100, "NAME_TAG", "SADDLE");
        p(40, "EXPERIENCE_BOTTLE");
        p(10, "POTION", "SPLASH_POTION", "LINGERING_POTION", "TIPPED_ARROW");

        // ---- alat, redstone, blok fungsi ----
        p(0.4, "STICK");
        p(0.5, "BOWL");
        p(3, "CRAFTING_TABLE");
        p(7.5, "CHEST");
        p(10, "TRAPPED_CHEST");
        p(6, "BARREL", "COMPOSTER");
        p(4, "FURNACE");
        p(20, "SMOKER", "OBSERVER", "STONECUTTER", "REDSTONE_LAMP", "TARGET", "SPYGLASS", "SHIELD");
        p(90, "BLAST_FURNACE");
        p(1, "LADDER", "LEVER");
        p(2, "SCAFFOLDING", "ARROW", "BRICK");
        p(8, "SPECTRAL_ARROW", "LOOM", "FLETCHING_TABLE", "CARTOGRAPHY_TABLE", "WRITABLE_BOOK", "END_ROD");
        p(40, "BOOKSHELF", "BREWING_STAND", "SMITHING_TABLE");
        p(25, "LECTERN", "DAYLIGHT_DETECTOR", "COMPARATOR", "PISTON");
        p(31, "STICKY_PISTON");
        p(160, "JUKEBOX");
        p(15, "NOTE_BLOCK");
        p(12, "REPEATER", "DROPPER", "GRINDSTONE");
        p(16, "DISPENSER");
        p(80, "HOPPER");
        p(35, "TNT");
        p(45, "LIGHTNING_ROD", "MINECART");
        p(17, "TRIPWIRE_HOOK");
        p(4, "REDSTONE_TORCH");
        p(3.6, "RAIL");
        p(28, "POWERED_RAIL");
        p(18, "DETECTOR_RAIL", "ACTIVATOR_RAIL", "FLINT_AND_STEEL");
        p(150, "ANVIL");
        p(650, "ENCHANTING_TABLE");
        p(200, "ENDER_CHEST");
        p(105, "CAULDRON");
        p(45, "BUCKET");
        p(46, "WATER_BUCKET", "POWDER_SNOW_BUCKET");
        p(60, "LAVA_BUCKET");
        p(30, "SHEARS", "CROSSBOW");
        p(5, "FISHING_ROD", "LEAD", "BOOK");
        p(6, "BOW", "FIRE_CHARGE", "LANTERN");
        p(7, "SOUL_LANTERN");
        p(6, "CAMPFIRE");
        p(7, "SOUL_CAMPFIRE");
        p(40, "COMPASS");
        p(70, "CLOCK");
        p(10, "MAP", "FILLED_MAP");
        p(4, "FIREWORK_ROCKET", "FIREWORK_STAR");
        p(0.7, "TORCH");
        p(1.2, "SOUL_TORCH");
        p(20, "SEA_LANTERN");
        p(0.4, "GLASS_PANE");
        p(2.5, "IRON_BARS");
        p(30, "IRON_DOOR");
        p(60, "IRON_TRAPDOOR");
        p(50, "LIGHT_WEIGHTED_PRESSURE_PLATE", "HEAVY_WEIGHTED_PRESSURE_PLATE");
        p(20, "TURTLE_HELMET");
        p(3, "CANDLE", "TERRACOTTA");
        p(420, "SHULKER_BOX");
        p(15, "BUNDLE");
        p(12, "QUARTZ_BLOCK");

        // ---- item tambahan (versi baru Minecraft) ----
        p(10, "SCULK", "DECORATED_POT", "SPORE_BLOSSOM", "WARPED_FUNGUS_ON_A_STICK");
        p(5, "SCULK_VEIN", "CARVED_PUMPKIN", "WRITTEN_BOOK", "CHAIN", "DRIED_KELP_BLOCK", "CHORUS_FLOWER");
        p(50, "SCULK_SENSOR");
        p(120, "CALIBRATED_SCULK_SENSOR");
        p(80, "SCULK_CATALYST");
        p(60, "SCULK_SHRIEKER", "CRAFTER");
        p(25, "OCHRE_FROGLIGHT", "VERDANT_FROGLIGHT", "PEARLESCENT_FROGLIGHT", "AMETHYST_CLUSTER");
        p(20, "FROGSPAWN");
        p(100, "OMINOUS_BOTTLE", "TRIAL_KEY", "DRIED_GHAST");
        p(300, "OMINOUS_TRIAL_KEY", "SNIFFER_EGG", "RECOVERY_COMPASS");
        p(500, "HEAVY_CORE", "BUDDING_AMETHYST");
        p(3000, "MACE");
        p(15, "WIND_CHARGE");
        p(40, "BREEZE_ROD");
        p(45, "CHISELED_BOOKSHELF");
        p(6, "BRUSH", "PAINTING", "CARROT_ON_A_STICK");
        p(1, "PITCHER_POD", "BLUE_EGG", "BROWN_EGG", "NETHER_SPROUTS", "BUSH", "SHORT_DRY_GRASS", "TALL_DRY_GRASS",
                "PALE_MOSS_CARPET", "PALE_HANGING_MOSS");
        p(12, "ARMOR_STAND", "TINTED_GLASS");
        p(3, "ITEM_FRAME", "FIREFLY_BUSH", "RESIN_CLUMP");
        p(8, "GLOW_ITEM_FRAME", "SMALL_AMETHYST_BUD");
        p(2, "FLOWER_POT", "POINTED_DRIPSTONE", "SEA_PICKLE", "CACTUS_FLOWER", "CHORUS_PLANT");
        p(150, "BELL");
        p(400, "RESPAWN_ANCHOR");
        p(250, "END_CRYSTAL");
        p(200, "GOAT_HORN", "CREAKING_HEART");
        p(120, "CHIPPED_ANVIL");
        p(80, "DAMAGED_ANVIL");
        p(12, "MEDIUM_AMETHYST_BUD");
        p(16, "LARGE_AMETHYST_BUD");
        p(8, "JACK_O_LANTERN");
        p(1.5, "MANGROVE_ROOTS", "PALE_MOSS_BLOCK");
        p(2, "MUDDY_MANGROVE_ROOTS");
        p(0.6, "COPPER_NUGGET");

        // ---- item admin: tidak bisa dijual (0) ----
        p(0, "BEDROCK", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK",
                "COMMAND_BLOCK_MINECART", "STRUCTURE_BLOCK", "STRUCTURE_VOID", "JIGSAW", "BARRIER", "LIGHT",
                "DEBUG_STICK", "KNOWLEDGE_BOOK", "SPAWNER", "TRIAL_SPAWNER", "VAULT", "REINFORCED_DEEPSLATE",
                "END_PORTAL_FRAME", "PETRIFIED_OAK_SLAB", "TEST_BLOCK", "TEST_INSTANCE_BLOCK");
    }

    /** Harga dari tabel/aturan, atau null kalau item tidak dikenali. */
    static Double estimateKnown(String n) {
        Double v = EXACT.get(n);
        if (v == null) v = gear(n);
        if (v == null) v = wood(n);
        if (v == null) v = color(n);
        if (v == null) v = misc(n);
        if (v == null) v = stone(n);
        if (v == null) v = copper(n);
        if (v == null) return null;
        return Math.max(0, Util.round2(v));
    }

    /** Item yang tidak dikenali tetap dapat harga sendiri (1.0 - 6.0, beda tiap item). */
    static double hashed(String n) {
        return 1.0 + Math.floorMod(n.hashCode(), 11) * 0.5;
    }

    private static Double gear(String n) {
        int i = n.indexOf('_');
        if (i < 0) return null;
        String tier = n.substring(0, i);
        Integer count = PIECE.get(n.substring(i + 1));
        if (count == null) return null;
        boolean netherite = tier.equals("NETHERITE");
        Double unit = netherite ? TIER.get("DIAMOND") : TIER.get(tier);
        if (unit == null) return null;
        double v = unit * count;
        if (TOOLS.contains(n.substring(i + 1))) v += 1;
        if (netherite) v += 1500;
        return v;
    }

    private static Double wood(String n) {
        String b = n.startsWith("STRIPPED_") ? n.substring(9) : n;
        for (String w : WOODS) {
            if (!b.startsWith(w + "_")) continue;
            for (Map.Entry<String, Double> e : WOOD_SUFFIX.entrySet()) {
                if (b.endsWith(e.getKey())) return e.getValue();
            }
            return null;
        }
        return null;
    }

    private static Double color(String n) {
        for (String c : COLORS) {
            if (!n.startsWith(c + "_")) continue;
            for (Map.Entry<String, Double> e : COLOR_SUFFIX.entrySet()) {
                if (n.endsWith(e.getKey())) return e.getValue();
            }
            return null;
        }
        return null;
    }

    private static Double misc(String n) {
        if (n.endsWith("_SPAWN_EGG")) return 500.0;
        if (n.startsWith("MUSIC_DISC_")) return 300.0;
        if (n.endsWith("_POTTERY_SHERD")) return 40.0;
        if (n.endsWith("_SMITHING_TEMPLATE")) return 400.0;
        if (n.endsWith("_BANNER_PATTERN")) return 30.0;
        if (n.endsWith("_SEEDS")) return 0.3;
        if (n.endsWith("_MINECART")) return 60.0;
        if (n.contains("CORAL")) return n.contains("BLOCK") ? 3.0 : 2.0;
        if (n.endsWith("_HEAD") || n.endsWith("_SKULL")) return 200.0;
        if (n.endsWith("_BUCKET")) return 50.0;
        if (n.endsWith("_PETALS") || n.endsWith("_TULIP")) return 1.0;
        if (n.endsWith("_ORE")) return 15.0;
        return null;
    }

    private static Double stone(String n) {
        if (n.contains("REDSTONE") || n.contains("GLOWSTONE")) return null;
        for (Map.Entry<String, Double> e : STONE.entrySet()) {
            if (!n.contains(e.getKey())) continue;
            double v = e.getValue();
            if (n.contains("BRICK") && !e.getKey().contains("BRICK")) v *= 1.5;
            if (n.startsWith("POLISHED_")) v *= 1.3;
            if (n.contains("CHISELED_")) v *= 1.8;
            if (n.startsWith("SMOOTH_")) v *= 1.3;
            if (n.contains("CRACKED_")) v *= 1.1;
            if (n.contains("MOSSY_")) v *= 1.2;
            if (n.endsWith("_SLAB")) v *= 0.5;
            return v;
        }
        return null;
    }

    private static Double copper(String n) {
        String b = n;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String pre : new String[]{"WAXED_", "EXPOSED_", "WEATHERED_", "OXIDIZED_"}) {
                if (b.startsWith(pre)) {
                    b = b.substring(pre.length());
                    changed = true;
                }
            }
        }
        if (!b.contains("COPPER")) return null;
        Double e = EXACT.get(b);
        if (e != null) return e;
        if (b.endsWith("_SLAB")) return 6.0;
        if (b.endsWith("_STAIRS") || b.contains("CUT_COPPER") || b.contains("CHISELED_COPPER")
                || b.contains("COPPER_GRATE")) return 11.0;
        if (b.contains("COPPER_BULB")) return 30.0;
        return 12.0;
    }

    /** Tulis prices.yml berisi SEMUA item. */
    static List<String> write(File file) throws IOException {
        YamlConfiguration y = new YamlConfiguration();
        y.options().setHeader(List.of(
                "Sell price per 1 item for /sell. Edit the numbers, then run /shop reload.",
                "A value of 0 = the item cannot be sold.",
                "Items with only estimated prices are listed in prices-estimated.txt. Review and adjust them."));
        y.set("version", VERSION);
        TreeMap<String, Double> all = new TreeMap<>();
        List<String> guessed = new ArrayList<>();
        for (Material m : Material.values()) {
            String n = m.name();
            if (n.startsWith("LEGACY_") || m.isAir() || !m.isItem()) continue;
            Double known = estimateKnown(n);
            if (known == null) {
                guessed.add(n);
                known = hashed(n);
            }
            all.put(n, known);
        }
        for (Map.Entry<String, Double> e : all.entrySet()) {
            y.set("prices." + e.getKey(), e.getValue());
        }
        y.save(file);
        return guessed;
    }
}
