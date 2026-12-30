package dev.unexpected.world;

import dev.unexpected.entity.Kind;
import dev.unexpected.event.Encounters;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Jebakan struktur. Petunjuk selalu chiseled deepslate (atau gilded blackstone untuk pintu palsu). */
public final class Traps {
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    public static void reset() {
        COOLDOWN.clear();
    }

    private static boolean ready(ServerPlayer player) {
        long now = player.level().getServer().getTickCount();
        if (player.isCreative() || player.isSpectator() || COOLDOWN.getOrDefault(player.getUUID(), 0L) > now) {
            return false;
        }
        COOLDOWN.put(player.getUUID(), now + 20 * 20);
        return true;
    }

    /** Dipanggil tiap 5 tick: pelat, tripwire, lantai runtuh. */
    public static void step(ServerPlayer player) {
        ServerLevel level = player.level();
        BlockPos pos = player.blockPosition();
        var at = level.getBlockState(pos);
        var below = level.getBlockState(pos.below());
        if (below.is(Blocks.CHISELED_DEEPSLATE) && at.is(Blocks.TRIPWIRE) && ready(player)) {
            Effects.sound(player, "bloodmoon", player.position(), 2f, 1.8f);
            Encounters.spawn(player, Kind.STALKER, Effects.nearby(player, 10), false);
        } else if (below.is(Blocks.CHISELED_DEEPSLATE) && at.is(Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE)
                && ready(player)) {
            switch (player.getRandom().nextInt(3)) {
                case 0 -> darkness(player);
                case 1 -> Effects.sound(player, "monster", player.position(), 2f, 0.5f);
                default -> Encounters.spawn(player, Kind.PEEKER, Effects.nearby(player, 7), false);
            }
        } else if (below.is(Blocks.CRACKED_DEEPSLATE_TILES)
                && level.getBlockState(pos.below(2)).is(Blocks.CHISELED_DEEPSLATE) && ready(player)) {
            collapse(level, pos.below(), pos.below(2));
            Effects.sound(player, "branch", player.position(), 2f, 0.5f);
        }
    }

    private static void collapse(ServerLevel level, BlockPos top, BlockPos bottom) {
        var a = level.getBlockState(top);
        var b = level.getBlockState(bottom);
        level.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(bottom, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        Scheduler.after(level.getServer(), 200, () -> {
            // angkat siapa pun yang masih di lubang sebelum lantai ditutup
            for (ServerPlayer p : level.players()) {
                if (p.blockPosition().equals(top) || p.blockPosition().equals(bottom)) {
                    p.teleportTo(top.getX() + 0.5, top.getY() + 1, top.getZ() + 0.5);
                }
            }
            level.setBlock(bottom, b, Block.UPDATE_CLIENTS);
            level.setBlock(top, a, Block.UPDATE_CLIENTS);
        });
    }

    /** @return true bila klik harus dibatalkan */
    public static boolean use(ServerPlayer player, BlockPos clicked) {
        ServerLevel level = player.level();
        var state = level.getBlockState(clicked);
        var below = level.getBlockState(clicked.below());
        if (state.is(Blocks.CHEST) && below.is(Blocks.CHISELED_DEEPSLATE) && ready(player)) {
            darkness(player);
            Effects.sound(player, "knock", player.position(), 2f, 0.5f);
            return false;
        }
        if (!(state.getBlock() instanceof DoorBlock)) {
            return false;
        }
        if (below.is(Blocks.CHISELED_DEEPSLATE) && !player.isShiftKeyDown()) {
            player.displayClientMessage(Component.literal("Terkunci. Jongkok lalu klik untuk mendobrak."), true);
            Effects.sound(player, "knock", player.position(), 1f, 1f);
            return true;
        }
        if (below.is(Blocks.GILDED_BLACKSTONE) && ready(player)) {
            // pintu keluar palsu
            darkness(player);
            Encounters.spawn(player, Kind.DOORFRAME, Effects.nearby(player, 8), false);
            return true;
        }
        return false;
    }

    private static void darkness(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 20 * 10, 0, false, false));
    }

    private Traps() {
    }
}
