package dev.unexpected.world;

import dev.unexpected.ModContent;
import dev.unexpected.Unexpected;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

public final class Effects {
    /** Suara hanya untuk satu pemain. */
    public static void sound(ServerPlayer player, String name, Vec3 at, float volume, float pitch) {
        if (!Unexpected.config().ambientSounds && !name.equals("jumpscare")) {
            return;
        }
        player.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(ModContent.SOUNDS.get(name)),
                SoundSource.AMBIENT, at.x, at.y, at.z, volume, pitch, player.getRandom().nextLong()));
    }

    public static Vec3 around(ServerPlayer player, double distance) {
        double angle = player.getRandom().nextDouble() * Math.PI * 2;
        return player.position().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
    }

    /** Titik permukaan acak pada jarak tertentu; null bila chunk belum dimuat. */
    public static BlockPos surface(ServerPlayer player, int min, int max) {
        ServerLevel level = player.level();
        RandomSource random = player.getRandom();
        for (int i = 0; i < 12; i++) {
            Vec3 v = around(player, min + random.nextInt(max - min + 1));
            BlockPos column = BlockPos.containing(v);
            if (!level.hasChunkAt(column)) {
                continue;
            }
            BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (standable(level, pos)) {
                return pos;
            }
        }
        return null;
    }

    /** Ruang kosong berlantai di sekitar pemain (untuk dalam rumah). */
    public static BlockPos nearby(ServerPlayer player, int radius) {
        RandomSource random = player.getRandom();
        for (int i = 0; i < 40; i++) {
            BlockPos pos = player.blockPosition().offset(
                    random.nextInt(radius * 2 + 1) - radius, random.nextInt(3) - 1,
                    random.nextInt(radius * 2 + 1) - radius);
            if (standable(player.level(), pos) && pos.distSqr(player.blockPosition()) > 4) {
                return pos;
            }
        }
        return null;
    }

    public static boolean standable(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isSolid();
    }

    public static String biome(ServerPlayer player) {
        return player.level().getBiome(player.blockPosition()).unwrapKey()
                .map(key -> key.identifier().getPath()).orElse("");
    }

    public static boolean night(ServerLevel level) {
        long time = level.getDayTime() % 24000;
        return time >= 13000 && time < 23000;
    }

    private Effects() {
    }
}
