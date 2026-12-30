package dev.unexpected.world;

import dev.unexpected.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Anomali dunia. Yang mengubah blok hanya berjalan di Horror Dimension. */
public final class WorldEvents {
    private static boolean horror(ServerPlayer player) {
        return player.level().dimension() == ModContent.UNKNOWN;
    }

    public static boolean leafless(ServerPlayer player) {
        if (!horror(player)) {
            return false;
        }
        int removed = 0;
        BlockPos o = player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-10, 0, -10), o.offset(10, 12, 10))) {
            if (removed < 250 && player.level().getBlockState(p).is(BlockTags.LEAVES)) {
                player.level().setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                removed++;
            }
        }
        if (removed > 20) {
            Effects.sound(player, "wind", player.position(), 1f, 0.6f);
            return true;
        }
        return false;
    }

    public static boolean voidHole(ServerPlayer player) {
        BlockPos top = Effects.surface(player, 30, 48);
        if (!horror(player) || top == null) {
            return false;
        }
        for (BlockPos p : BlockPos.betweenClosed(top.offset(-3, -14, -3), top.offset(3, -1, 3))) {
            var state = player.level().getBlockState(p);
            int dx = p.getX() - top.getX(), dz = p.getZ() - top.getZ();
            if (dx * dx + dz * dz <= 10 && (state.is(BlockTags.DIRT) || state.is(BlockTags.BASE_STONE_OVERWORLD))) {
                player.level().setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        return true;
    }

    public static boolean distortedTrees(ServerPlayer player) {
        if (!horror(player)) {
            return false;
        }
        for (int i = 0; i < 8; i++) {
            BlockPos p = Effects.surface(player, 16, 32);
            if (p == null) {
                continue;
            }
            for (int y = 0; y < 8; y++) {
                BlockPos q = p.offset(y / 2, y, (y % 3) - 1);
                if (player.level().getBlockState(q).isAir()) {
                    player.level().setBlock(q, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        return true;
    }

    /** Cahaya kecil yang mengikuti selama 20 detik. */
    public static boolean followingLights(ServerPlayer player) {
        for (int i = 0; i < 40; i++) {
            Scheduler.after(player.level().getServer(), i * 10, () -> {
                if (player.isRemoved()) {
                    return;
                }
                var back = player.position().subtract(player.getViewVector(1f).scale(5));
                player.level().sendParticles(player, ParticleTypes.END_ROD, true, false,
                        back.x, player.getY() + 1.5, back.z, 2, 1.2, 0.4, 1.2, 0);
            });
        }
        return true;
    }

    private WorldEvents() {
    }
}
