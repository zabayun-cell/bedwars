package dev.unexpected.world;

import dev.unexpected.ModContent;
import dev.unexpected.Unexpected;
import dev.unexpected.entity.Apparition;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Musik dinamis dan jebakan struktur. */
public final class Director {
    private static final Map<UUID, Long> NEXT_MUSIC = new HashMap<>();
    private static final Map<UUID, Integer> SANITY = new HashMap<>();

    public static void reset() {
        NEXT_MUSIC.clear();
        SANITY.clear();
    }

    /** Dipanggil tiap detik. */
    public static void music(ServerPlayer player) {
        if (!Unexpected.config().music) {
            return;
        }
        long now = player.level().getServer().getTickCount();
        boolean horror = player.level().dimension() == ModContent.UNKNOWN;
        long next = NEXT_MUSIC.computeIfAbsent(player.getUUID(), id -> now + 20 * 30);
        if (now < next || (!horror && !Effects.night(player.level()))) {
            return;
        }
        boolean near = !player.level().getEntitiesOfClass(Apparition.class, player.getBoundingBox().inflate(24),
                a -> a.belongsTo(player)).isEmpty();
        String biome = Effects.biome(player);
        String track = near ? "music_near" : biome.contains("shadow") || biome.contains("blood")
                || biome.contains("crimson") || biome.contains("black") ? "music_dread" : "music_explore";
        play(player, track);
        // lagu 40 detik, lalu jeda hening 1-4 menit
        NEXT_MUSIC.put(player.getUUID(), now + 20L * (100 + player.getRandom().nextInt(180)));
    }

    public static void play(ServerPlayer player, String track) {
        player.connection.send(new ClientboundStopSoundPacket(null, SoundSource.MUSIC));
        player.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(ModContent.SOUNDS.get(track)), SoundSource.MUSIC,
                player.getX(), player.getY(), player.getZ(), 1f, 1f, player.getRandom().nextLong()));
    }

    /** Ambient per biome, sesekali. */
    public static void ambient(ServerPlayer player) {
        if (player.level().dimension() != ModContent.UNKNOWN || player.getRandom().nextInt(35) != 0) {
            return;
        }
        String b = Effects.biome(player);
        String sound = b.contains("swamp") || b.contains("marsh") ? (player.getRandom().nextBoolean() ? "water" : "insects")
                : b.contains("ash") ? "embers"
                : b.contains("frozen") || b.contains("mountain") || b.contains("highland") ? "cold_wind"
                : b.contains("village") || b.equals("nowhere") || b.contains("institution") ? "echo"
                : b.contains("reality") || b.contains("shadow") ? "static"
                : b.contains("coast") || b.contains("drowned") ? "water" : "branch";
        Effects.sound(player, sound, Effects.around(player, 10), 0.9f, 1f);
    }

    /** Ketegangan naik di kegelapan dan dekat entitas, turun di tempat aman. Efeknya sementara. */
    public static void sanity(ServerPlayer player) {
        boolean near = !player.level().getEntitiesOfClass(Apparition.class, player.getBoundingBox().inflate(24),
                a -> a.belongsTo(player)).isEmpty();
        boolean dark = player.level().getMaxLocalRawBrightness(player.blockPosition()) < 6;
        int value = Math.max(0, Math.min(120, SANITY.getOrDefault(player.getUUID(), 0)
                + (near ? 3 : dark ? 1 : -2)));
        if (value >= 100 && player.getRandom().nextInt(10) == 0) {
            switch (player.getRandom().nextInt(3)) {
                case 0 -> Effects.sound(player, "whisper", Effects.around(player, 2), 1f, 1f);
                case 1 -> Effects.sound(player, "footstep", Effects.around(player, 3), 1f, 0.8f);
                default -> player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 20 * 4, 0, false, false));
            }
            value = 60;
        }
        SANITY.put(player.getUUID(), value);
    }

    private Director() {
    }
}
