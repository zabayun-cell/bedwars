package dev.unexpected.world;

import dev.unexpected.ModBlocks;
import dev.unexpected.ModContent;
import dev.unexpected.data.ModState;
import dev.unexpected.data.Origin;
import dev.unexpected.data.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Pintu masuk dan keluar Horror Dimension. Pintu hanya sementara dan milik satu pemain. */
public final class Gateway {
    private record Door(ResourceKey<net.minecraft.world.level.Level> level, BlockPos pos, long expires) {
    }

    private static final Map<UUID, Door> DOORS = new HashMap<>();

    /** Memunculkan pintu 2 blok di depan pemain, hanya di ruang kosong berlantai. */
    public static boolean summon(ServerPlayer player) {
        ServerLevel level = player.level();
        remove(level.getServer(), player.getUUID());
        Direction facing = player.getDirection();
        for (int distance = 2; distance <= 4; distance++) {
            for (int dy : new int[]{0, 1, -1}) {
                BlockPos pos = player.blockPosition().relative(facing, distance).above(dy);
                if (!Effects.standable(level, pos)) {
                    continue;
                }
                var lower = ModBlocks.HAUNTED_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing);
                level.setBlock(pos, lower, Block.UPDATE_CLIENTS);
                level.setBlock(pos.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 1f, 0.5f);
                DOORS.put(player.getUUID(), new Door(level.dimension(), pos, level.getServer().getTickCount() + 20 * 60));
                return true;
            }
        }
        return false;
    }

    /** @return true bila blok yang diklik adalah gerbang milik pemain ini */
    public static boolean use(ServerPlayer player, BlockPos clicked) {
        Door door = DOORS.get(player.getUUID());
        if (door == null || door.level != player.level().dimension()
                || !(clicked.equals(door.pos) || clicked.equals(door.pos.above()))) {
            return false;
        }
        MinecraftServer server = player.level().getServer();
        player.level().playSound(null, door.pos, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 1f, 0.5f);
        remove(server, player.getUUID());
        if (player.level().dimension() == ModContent.UNKNOWN) {
            back(player);
        } else {
            enter(player);
        }
        return true;
    }

    public static void tick(MinecraftServer server) {
        for (UUID id : DOORS.keySet().toArray(new UUID[0])) {
            if (server.getTickCount() > DOORS.get(id).expires) {
                remove(server, id);
            }
        }
    }

    public static void removeAll(MinecraftServer server) {
        for (UUID id : DOORS.keySet().toArray(new UUID[0])) {
            remove(server, id);
        }
    }

    private static void remove(MinecraftServer server, UUID id) {
        Door door = DOORS.remove(id);
        if (door == null) {
            return;
        }
        ServerLevel level = server.getLevel(door.level);
        if (level != null && level.getBlockState(door.pos).is(ModBlocks.HAUNTED_DOOR)) {
            level.setBlock(door.pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(door.pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static void enter(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ServerLevel horror = server.getLevel(ModContent.UNKNOWN);
        if (horror == null) {
            return;
        }
        BlockPos spawn = spawnPoint(horror);
        if (spawn == null) {
            player.sendSystemMessage(Component.literal("Pintu tidak menemukan daratan. Coba lagi."));
            return;
        }
        ModState state = ModState.get(server);
        PlayerData data = state.player(player.getUUID());
        data.origin = new Origin(player.level().dimension().identifier().toString(), player.getX(), player.getY(),
                player.getZ(), player.getYRot(), player.getXRot());
        state.setDirty();
        ImpossibleDoor.teleport(player, horror, Vec3.atBottomCenterOf(spawn), 0);
    }

    public static void back(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        ModState state = ModState.get(server);
        Origin origin = state.player(player.getUUID()).origin;
        ServerLevel level = origin == null ? null
                : server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(origin.dimension())));
        if (level == null) {
            var data = server.overworld().getRespawnData();
            ImpossibleDoor.teleport(player, server.overworld(), Vec3.atBottomCenterOf(data.pos()), data.yaw());
            return;
        }
        ImpossibleDoor.teleport(player, level, new Vec3(origin.x(), origin.y(), origin.z()), origin.yaw());
    }

    /** Titik datang tetap untuk satu dunia: dicari sekali, lalu disimpan. */
    private static BlockPos spawnPoint(ServerLevel level) {
        ModState state = ModState.get(level.getServer());
        if (state.spawn != 0) {
            BlockPos saved = BlockPos.of(state.spawn);
            level.getChunk(saved.getX() >> 4, saved.getZ() >> 4);
            if (Effects.standable(level, saved)) {
                return saved;
            }
        }
        // cari daratan luas: titik pusat dan empat arah sejauh 48 blok harus kering
        for (int ring = 0; ring < 14; ring++) {
            for (int side = 0; side < Math.max(1, ring * 8); side++) {
                double angle = Math.PI * 2 * side / Math.max(1, ring * 8);
                int x = (int) (Math.cos(angle) * ring * 256);
                int z = (int) (Math.sin(angle) * ring * 256);
                BlockPos pos = dry(level, x, z);
                if (pos != null && dry(level, x + 48, z) != null && dry(level, x - 48, z) != null
                        && dry(level, x, z + 48) != null && dry(level, x, z - 48) != null) {
                    state.spawn = pos.asLong();
                    state.setDirty();
                    return pos;
                }
            }
        }
        return null;
    }

    private static BlockPos dry(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        var ground = level.getBlockState(pos.below());
        boolean land = pos.getY() >= level.getSeaLevel() && ground.getFluidState().isEmpty()
                && !ground.is(Blocks.ICE) && Effects.standable(level, pos);
        return land ? pos : null;
    }

    private Gateway() {
    }
}
