package dev.unexpected.world;

import dev.unexpected.data.ModState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** Papan misterius, peti Mimic, dan reruntuhan khas biome. */
public final class Structures {
    private static final String[] SIGNS = {
            "I see you from far away.",
            "I've been watching you.",
            "You are not alone.",
            "Don't look behind you.",
            "You came back.",
            "Don't trust the trees.",
            "I was here before you.",
            "This place remembers you.",
            "Turn back.",
            "Why are you still here?",
            "Something is watching.",
            "It knows your name.",
            "You shouldn't have come here.",
            "Do not answer.",
            "Count the doors.",
            "The lights lie.",
            "It followed you home.",
            "Stay on the path.",
            "There is no path.",
            "Sleep is not safe.",
            "We waited for you.",
            "Who opened the door?",
            "Keep walking.",
            "Stop walking.",
            "Listen closely.",
            "It is behind the tall one.",
            "You already passed this.",
            "Your torch helps it see.",
            "Nobody left this place.",
            "The quiet is a warning.",
            "Look up.",
            "Do not look up.",
            "Room for one more.",
            "I can hear you read.",
            "This sign was not here.",
            "You forgot something.",
            "It is closer now.",
            "Do not run.",
            "The forest is counting.",
            "Go home while you can.",
    };

    public static boolean sign(ServerPlayer player) {
        BlockPos pos = Effects.surface(player, 24, 48);
        if (pos == null) {
            return false;
        }
        ServerLevel level = player.level();
        // teks menghadap pemain; batal bila sisi depannya tertutup blok
        float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - pos.getZ() - 0.5,
                player.getX() - pos.getX() - 0.5)) - 90f;
        if (!level.getBlockState(pos.relative(Direction.fromYRot(yaw))).isAir()) {
            return false;
        }
        level.setBlock(pos, Blocks.OAK_SIGN.defaultBlockState()
                .setValue(BlockStateProperties.ROTATION_16, RotationSegment.convertToSegment(yaw)), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            String[] words = SIGNS[player.getRandom().nextInt(SIGNS.length)].split(" ");
            StringBuilder[] lines = {new StringBuilder(), new StringBuilder(), new StringBuilder(), new StringBuilder()};
            int line = 0;
            for (String word : words) {
                if (lines[line].length() + word.length() > 13 && line < 3) {
                    line++;
                }
                lines[line].append(lines[line].isEmpty() ? "" : " ").append(word);
            }
            sign.updateText(text -> {
                for (int i = 0; i < 4; i++) {
                    text = text.setMessage(i, Component.literal(lines[i].toString()));
                }
                return text;
            }, true);
        }
        return true;
    }

    /** Papan penunjuk yang tulisannya berubah setelah 30 detik. */
    public static boolean wrongWay(ServerPlayer player) {
        BlockPos pos = Effects.surface(player, 12, 20);
        if (pos == null) {
            return false;
        }
        ServerLevel level = player.level();
        level.setBlock(pos, Blocks.OAK_SIGN.defaultBlockState(), Block.UPDATE_ALL);
        write(level, pos, "HOME ->");
        Scheduler.after(level.getServer(), 600, () -> write(level, pos, "<- NOT HOME"));
        return true;
    }

    private static void write(ServerLevel level, BlockPos pos, String line) {
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            sign.updateText(text -> text.setMessage(1, Component.literal(line)), true);
        }
    }

    /** Peti tampak normal; saat dibuka terdengar ketukan (lihat onOpen). Isinya bonus kecil. */
    public static boolean mimic(ServerPlayer player) {
        BlockPos pos = Effects.surface(player, 20, 36);
        if (pos == null) {
            return false;
        }
        ServerLevel level = player.level();
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            chest.setItem(13, new ItemStack(Items.BONE, 3));
        }
        ModState state = ModState.get(level.getServer());
        state.mimics.add(ModState.key(level, pos));
        state.setDirty();
        return true;
    }

    /** Membangun satu reruntuhan per petak 192x192 saat pemain mendekat. */
    public static void explore(ServerPlayer player) {
        String biome = Effects.biome(player);
        RandomSource random = player.getRandom();
        boolean structured = biome.contains("village") || biome.equals("nowhere") || biome.equals("forgotten_place")
                || biome.equals("lost_time") || biome.equals("empty_institution") || biome.equals("silent_garden")
                || biome.equals("broken_reality") || biome.equals("deadwood");
        if (!structured) {
            return;
        }
        ServerLevel level = player.level();
        ModState state = ModState.get(level.getServer());
        String cell = level.dimension().identifier() + " " + Math.floorDiv(player.getBlockX(), 192) + " "
                + Math.floorDiv(player.getBlockZ(), 192);
        if (state.cells.contains(cell)) {
            return;
        }
        BlockPos pos = Effects.surface(player, 32, 48);
        if (pos == null) {
            return;
        }
        state.cells.add(cell);
        state.setDirty();
        switch (biome) {
            case "silent_garden" -> {
                for (int i = 0; i < 5; i++) {
                    flower(level, pos.offset(random.nextInt(21) - 10, 0, random.nextInt(21) - 10), random);
                }
            }
            case "deadwood" -> {
                for (int i = 0; i < 14; i++) {
                    BlockPos p = pos.offset(random.nextInt(25) - 12, 0, random.nextInt(25) - 12);
                    int height = 4 + random.nextInt(5);
                    for (int y = 0; y < height; y++) {
                        put(level, p.above(y), Blocks.STRIPPED_DARK_OAK_WOOD);
                    }
                    put(level, p.above(height - 2).east(), Blocks.DARK_OAK_FENCE);
                }
            }
            case "broken_reality" -> {
                for (int i = 0; i < 4; i++) {
                    BlockPos p = pos.offset(random.nextInt(31) - 15, 8 + random.nextInt(20), random.nextInt(31) - 15);
                    int r = 2 + random.nextInt(4);
                    for (BlockPos q : BlockPos.betweenClosed(p.offset(-r, -r, -r), p.offset(r, 0, r))) {
                        if (q.distSqr(p) <= r * r) {
                            put(level, q, q.getY() == p.getY() ? Blocks.GRASS_BLOCK : Blocks.STONE);
                        }
                    }
                }
            }
            case "lost_time" -> {
                house(level, pos, random, Blocks.STONE_BRICKS, 9);
                // jam raksasa
                BlockPos c = pos.offset(0, 12, -5);
                for (int x = -4; x <= 4; x++) {
                    for (int y = -4; y <= 4; y++) {
                        int d = x * x + y * y;
                        if (d <= 18) {
                            boolean hand = (x == 0 && y >= 0 && y <= 3) || (y == 0 && x >= 0 && x <= 2);
                            put(level, c.offset(x, y, 0), d > 11 ? Blocks.GOLD_BLOCK
                                    : hand ? Blocks.BLACK_CONCRETE : Blocks.WHITE_CONCRETE);
                        }
                    }
                }
            }
            case "empty_institution" -> house(level, pos, random, Blocks.BRICKS, 17);
            case "forgotten_place" -> house(level, pos, random, Blocks.DEEPSLATE_TILES, 11);
            default -> {
                for (int i = -1; i <= 1; i++) {
                    house(level, pos.east(i * 12), random, biome.equals("nowhere") ? Blocks.SMOOTH_STONE
                            : Blocks.OAK_PLANKS, 7);
                }
                for (int x = -18; x <= 18; x++) {
                    for (int z = 6; z <= 8; z++) {
                        put(level, pos.offset(x, -1, z), random.nextInt(5) == 0 ? Blocks.COARSE_DIRT : Blocks.GRAVEL);
                    }
                }
            }
        }
    }

    private static void flower(ServerLevel level, BlockPos pos, RandomSource random) {
        Block[] petals = {Blocks.PINK_WOOL, Blocks.PURPLE_WOOL, Blocks.MAGENTA_WOOL, Blocks.WHITE_WOOL};
        Block petal = petals[random.nextInt(petals.length)];
        int height = 6 + random.nextInt(6);
        for (int y = 0; y < height; y++) {
            put(level, pos.above(y), Blocks.MANGROVE_ROOTS);
        }
        for (BlockPos q : BlockPos.betweenClosed(pos.offset(-2, height, -2), pos.offset(2, height, 2))) {
            put(level, q, petal);
        }
        put(level, pos.above(height + 1), Blocks.SHROOMLIGHT);
    }

    private static void house(ServerLevel level, BlockPos origin, RandomSource random, Block wall, int size) {
        int r = size / 2;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                for (int y = -1; y <= 5; y++) {
                    BlockPos p = origin.offset(x, y, z);
                    boolean edge = Math.abs(x) == r || Math.abs(z) == r;
                    boolean door = z == r && x == 0 && y <= 1;
                    boolean window = edge && y == 2 && (x + z) % 3 == 0;
                    if (y == -1) {
                        put(level, p, Blocks.SPRUCE_PLANKS);
                    } else if (y == 5 || (edge && !door && !window)) {
                        put(level, p, random.nextInt(9) == 0 ? Blocks.AIR : wall);
                    } else {
                        put(level, p, Blocks.AIR);
                    }
                }
            }
        }
        put(level, origin, Blocks.COBWEB);
    }

    /** Tidak pernah menimpa block entity (peti, dll.) milik pemain. */
    static void put(ServerLevel level, BlockPos pos, Block block) {
        if (level.getBlockEntity(pos) == null) {
            level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private Structures() {
    }
}
