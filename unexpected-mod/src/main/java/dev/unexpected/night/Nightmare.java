package dev.unexpected.night;

import dev.unexpected.ModContent;
import dev.unexpected.Unexpected;
import dev.unexpected.data.ModState;
import dev.unexpected.entity.Kind;
import dev.unexpected.event.Encounters;
import dev.unexpected.net.Payloads;
import dev.unexpected.world.Effects;
import dev.unexpected.world.ImpossibleDoor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class Nightmare {
    private static final Map<UUID, Long> DREAM_END = new HashMap<>();
    private static final Map<UUID, Long> DENIED_UNTIL = new HashMap<>();
    private static final Map<UUID, String> PENDING = new HashMap<>();

    public static void reset() {
        DREAM_END.clear();
        DENIED_UNTIL.clear();
        PENDING.clear();
    }

    /** Dipanggil saat pemain mencoba tidur. */
    public static Player.BedSleepingProblem trySleep(ServerPlayer player) {
        if (!Unexpected.config().nightmares || !Effects.night(player.level())) {
            return null;
        }
        long now = player.level().getGameTime();
        boolean blood = BloodMoon.active(player.level().getServer());
        if (DENIED_UNTIL.getOrDefault(player.getUUID(), 0L) > now) {
            return denied();
        }
        if (player.getRandom().nextFloat() > (blood ? 0.6f : 0.12f)) {
            return null;
        }
        String[] types = blood ? new String[]{"denied", "dream", "false_morning", "visitor", "distorted"}
                : new String[]{"denied", "dream", "visitor"};
        String type = types[player.getRandom().nextInt(types.length)];
        if (type.equals("denied")) {
            DENIED_UNTIL.put(player.getUUID(), now + 600);
            Effects.sound(player, "knock", Effects.around(player, 5), 1f, 0.8f);
            return denied();
        }
        PENDING.put(player.getUUID(), type);
        return null;
    }

    private static Player.BedSleepingProblem denied() {
        return new Player.BedSleepingProblem(Component.literal("Something won't let you sleep."));
    }

    /** Dijalankan pada tick berikutnya, setelah pemain benar-benar tidur. */
    public static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            String type = PENDING.get(player.getUUID());
            if (type != null && player.isSleeping() && player.getSleepTimer() > 40) {
                PENDING.remove(player.getUUID());
                player.stopSleepInBed(false, true);
                start(player, type);
            }
            var data = ModState.get(server).player(player.getUUID());
            boolean inDream = player.level().dimension() == ModContent.DREAM;
            if (inDream && (now >= DREAM_END.getOrDefault(player.getUUID(), 0L) || player.getY() < 40)) {
                DREAM_END.remove(player.getUUID());
                player.fallDistance = 0;
                ImpossibleDoor.goBack(player);
                Payloads.atmosphere(player);
                player.displayClientMessage(Component.literal("..."), true);
            } else if (!inDream && data.away && player.level().dimension() != ModContent.HOUSE) {
                data.away = false;
                ModState.get(server).setDirty();
            }
        }
    }

    public static void start(ServerPlayer player, String type) {
        switch (type) {
            case "visitor" -> Encounters.spawn(player, Kind.BEDROOM, Effects.nearby(player, 6), false);
            case "false_morning" -> {
                Payloads.falseMorning(player);
                player.displayClientMessage(Component.literal("Good morning."), true);
            }
            case "dream", "distorted" -> dream(player, type.equals("distorted"));
            default -> {
            }
        }
    }

    private static void dream(ServerPlayer player, boolean distorted) {
        MinecraftServer server = player.level().getServer();
        ServerLevel level = server.getLevel(ModContent.DREAM);
        if (level == null || player.level().dimension() == ModContent.DREAM
                || player.level().dimension() == ModContent.HOUSE) {
            return;
        }
        ModState state = ModState.get(server);
        state.player(player.getUUID()).remember(player);
        state.setDirty();
        BlockPos o = new BlockPos(Math.floorMod(player.getUUID().hashCode(), 1000) * 256, 80, 0);
        var random = player.getRandom();
        for (int x = -10; x <= 10; x++) {
            for (int z = -10; z <= 10; z++) {
                int y = distorted ? random.nextInt(2) : 0;
                level.setBlock(o.offset(x, y - 1, z), (distorted && random.nextInt(4) == 0 ? Blocks.CRYING_OBSIDIAN
                        : Blocks.MOSS_BLOCK).defaultBlockState(), Block.UPDATE_CLIENTS);
                if (distorted && random.nextInt(20) == 0) {
                    level.setBlock(o.offset(x, 4 + random.nextInt(8), z),
                            Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        DREAM_END.put(player.getUUID(), server.getTickCount() + 20L * 40);
        // perlindungan: mimpi tidak boleh membunuh pemain
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * 45, 4, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 20 * 40, 0, false, false));
        ImpossibleDoor.teleport(player, level, Vec3.atBottomCenterOf(o.above(2)), 0);
        Encounters.spawn(player, Kind.TALL_MAN, o.offset(0, 1, 9), false);
    }

    private Nightmare() {
    }
}
