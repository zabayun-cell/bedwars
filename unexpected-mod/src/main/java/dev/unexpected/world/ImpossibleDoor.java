package dev.unexpected.world;

import dev.unexpected.ModContent;
import dev.unexpected.data.ModState;
import dev.unexpected.data.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

public final class ImpossibleDoor {
    private static final int Y = 64;

    public static boolean appear(ServerPlayer player) {
        BlockPos pos = Effects.surface(player, 24, 40);
        if (pos == null || player.level().dimension() == ModContent.HOUSE) {
            return false;
        }
        door(player.level(), pos);
        ModState state = ModState.get(player.level().getServer());
        state.doors.add(ModState.key(player.level(), pos));
        state.setDirty();
        return true;
    }

    private static void door(ServerLevel level, BlockPos pos) {
        var lower = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        level.setBlock(pos, lower, Block.UPDATE_CLIENTS);
        level.setBlock(pos.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    /** @return true bila klik ini adalah pintu masuk atau keluar */
    public static boolean use(ServerPlayer player, BlockPos clicked) {
        ServerLevel level = player.level();
        if (!(level.getBlockState(clicked).getBlock() instanceof DoorBlock)) {
            return false;
        }
        BlockPos pos = level.getBlockState(clicked).getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER
                ? clicked.below() : clicked;
        MinecraftServer server = level.getServer();
        ModState state = ModState.get(server);
        PlayerData data = state.player(player.getUUID());
        if (state.doors.contains(ModState.key(level, pos))) {
            ServerLevel house = server.getLevel(ModContent.HOUSE);
            if (house == null) {
                return false;
            }
            if (data.house == 0) {
                data.house = ++state.houseCount;
            }
            data.remember(player);
            BlockPos origin = new BlockPos(data.house * 512, Y, 0);
            build(house, origin);
            state.setDirty();
            teleport(player, house, Vec3.atBottomCenterOf(origin.offset(0, 1, 2)), 0);
            return true;
        }
        if (level.dimension() == ModContent.HOUSE && pos.getZ() == 0 && pos.getX() % 512 == 0) {
            goBack(player);
            BlockPos outside = player.blockPosition();
            // Hutan di sekitar pintu berubah
            for (int i = 0; i < 40; i++) {
                BlockPos p = Effects.nearby(player, 10);
                if (p != null && !p.equals(outside)) {
                    Structures.put(player.level(), p, i % 3 == 0 ? Blocks.COBWEB : Blocks.DEAD_BUSH);
                }
            }
            return true;
        }
        return false;
    }

    public static void goBack(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ModState state = ModState.get(server);
        PlayerData data = state.player(player.getUUID());
        ServerLevel target = data.returnLevel(server);
        teleport(player, target, new Vec3(data.x, data.y, data.z), player.getYRot());
        data.away = false;
        state.setDirty();
    }

    public static void teleport(ServerPlayer player, ServerLevel level, Vec3 pos, float yaw) {
        player.teleport(new TeleportTransition(level, pos, Vec3.ZERO, yaw, 0f, TeleportTransition.DO_NOTHING));
    }

    /** Ruang tamu, lorong dengan pintu identik, kamar tidur. Lantai di y, pintu keluar di z=0. */
    private static void build(ServerLevel level, BlockPos o) {
        for (int x = -6; x <= 6; x++) {
            for (int z = 0; z <= 30; z++) {
                for (int y = 0; y <= 5; y++) {
                    boolean shell = y == 0 || y == 5 || Math.abs(x) == 6 || z == 0 || z == 30;
                    boolean wall = z == 10 || z == 22 || (z > 10 && z < 22 && Math.abs(x) == 2);
                    Block block = shell ? (y == 0 ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS)
                            : wall && !(x == 0 && y <= 2) ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.AIR;
                    level.setBlock(o.offset(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        door(level, o.above());
        for (int z = 13; z <= 19; z += 3) {
            door(level, o.offset(-2, 1, z));
            door(level, o.offset(2, 1, z));
        }
        level.setBlock(o.offset(-3, 1, 5), Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
        put(level, o.offset(-4, 1, 5), Blocks.BOOKSHELF);
        put(level, o.offset(3, 1, 4), Blocks.CRAFTING_TABLE);
        put(level, o.offset(5, 2, 4), Blocks.BROWN_GLAZED_TERRACOTTA); // lukisan
        put(level, o.offset(5, 3, 4), Blocks.BROWN_GLAZED_TERRACOTTA);
        put(level, o.offset(-5, 3, 8), Blocks.CHISELED_BOOKSHELF); // jam yang berhenti
        put(level, o.offset(0, 4, 5), Blocks.COBWEB);
        put(level, o.offset(4, 1, 27), Blocks.RED_WOOL);
        put(level, o.offset(4, 1, 28), Blocks.WHITE_WOOL);
        put(level, o.offset(3, 1, 27), Blocks.RED_WOOL);
        put(level, o.offset(3, 1, 28), Blocks.WHITE_WOOL);
        for (BlockPos p : new BlockPos[]{o.offset(-5, 1, 1), o.offset(5, 1, 9), o.offset(0, 1, 16), o.offset(-5, 1, 29)}) {
            put(level, p, Blocks.SOUL_LANTERN);
        }
    }

    private static void put(ServerLevel level, BlockPos pos, Block block) {
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
    }

    private static final java.util.Map<java.util.UUID, Integer> LOOPS = new java.util.HashMap<>();

    /** Lorong berulang 3 kali lalu membiarkan pemain lewat, jadi tidak pernah terjebak. */
    public static void corridor(ServerPlayer player) {
        int z = player.getBlockZ();
        if (z < 4) {
            LOOPS.remove(player.getUUID());
            return;
        }
        int count = LOOPS.getOrDefault(player.getUUID(), 0);
        if (z >= 20 && z < 22 && count < 3 && Math.abs(player.getX() - Math.round(player.getX() / 512) * 512) < 2) {
            LOOPS.put(player.getUUID(), count + 1);
            player.teleportTo(player.getX(), player.getY(), player.getZ() - 9);
            put(player.level(), new BlockPos(Math.round(player.getBlockX() / 512f) * 512 - 1, Y + 1, 12 + count * 3),
                    Blocks.SOUL_LANTERN);
            Effects.sound(player, "whisper", player.position(), 1f, 0.7f);
        }
    }

    /** Kejadian di dalam rumah, dipanggil tiap detik. */
    public static void haunt(ServerPlayer player) {
        ServerLevel level = player.level();
        var random = player.getRandom();
        BlockPos o = new BlockPos(Math.round(player.getBlockX() / 512f) * 512, Y, 0);
        if (random.nextInt(12) != 0) {
            return;
        }
        switch (random.nextInt(4)) {
            case 0 -> { // kursi berpindah
                for (BlockPos p : BlockPos.betweenClosed(o.offset(-5, 1, 1), o.offset(5, 1, 9))) {
                    if (level.getBlockState(p).is(Blocks.OAK_STAIRS)) {
                        level.removeBlock(p, false);
                        BlockPos to = o.offset(random.nextInt(9) - 4, 1, 2 + random.nextInt(7));
                        if (level.getBlockState(to).isAir()) {
                            level.setBlock(to, Blocks.OAK_STAIRS.defaultBlockState(), Block.UPDATE_ALL);
                        } else {
                            level.setBlock(p, Blocks.OAK_STAIRS.defaultBlockState(), Block.UPDATE_ALL);
                        }
                        break;
                    }
                }
            }
            case 1 -> put(level, o.offset(5, 3, 4), random.nextBoolean() ? Blocks.SKELETON_SKULL
                    : Blocks.BLACK_GLAZED_TERRACOTTA);
            case 2 -> Effects.sound(player, "footstep", player.position().add(0, 5, 0), 1f, 0.7f);
            default -> {
                BlockPos p = o.offset(random.nextBoolean() ? 2 : -2, 1, 13 + random.nextInt(3) * 3);
                var state = level.getBlockState(p);
                if (state.getBlock() instanceof DoorBlock door) {
                    door.setOpen(null, level, state, p, !state.getValue(DoorBlock.OPEN));
                }
            }
        }
    }

    private ImpossibleDoor() {
    }
}
