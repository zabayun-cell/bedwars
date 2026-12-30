package dev.unexpected.net;

import dev.unexpected.ModContent;
import dev.unexpected.Unexpected;
import dev.unexpected.night.BloodMoon;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Hanya server ke client; client tidak bisa memicu event. */
public final class Payloads {
    public static final int TINT = 0;
    public static final int JUMPSCARE = 1;

    /** @param value untuk TINT: warna ARGB; untuk JUMPSCARE: durasi tick. @param ticks lama tint */
    public record Screen(int kind, int value, int ticks) implements CustomPacketPayload {
        public static final Type<Screen> TYPE = new Type<>(ModContent.id("screen"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Screen> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Screen::kind,
                ByteBufCodecs.INT, Screen::value,
                ByteBufCodecs.VAR_INT, Screen::ticks,
                Screen::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Screen.TYPE, Screen.CODEC);
    }

    public static void jumpscare(ServerPlayer player) {
        var config = Unexpected.config();
        if (config.jumpscares && config.jumpscareIntensity > 0) {
            ServerPlayNetworking.send(player, new Screen(JUMPSCARE, (int) (8 + 6 * config.jumpscareIntensity), 0));
        }
    }

    /** Kabut dinamis dan Blood Moon: lapisan warna tipis di layar. */
    public static void atmosphere(ServerPlayer player) {
        var config = Unexpected.config();
        int color = 0;
        if (BloodMoon.active(player.level().getServer())) {
            color = 0x38900000;
        } else if (config.dynamicFog && config.customFogColor
                && player.level().dimension() == ModContent.UNKNOWN && player.getRandom().nextInt(3) == 0) {
            int alpha = 12 + player.getRandom().nextInt(28);
            int[] tones = {0x808890, 0x607050, 0x706080, 0x808080};
            color = alpha << 24 | tones[player.getRandom().nextInt(tones.length)];
        }
        ServerPlayNetworking.send(player, new Screen(TINT, color, 20 * 70));
    }

    public static void tint(ServerPlayer player, int color, int ticks) {
        ServerPlayNetworking.send(player, new Screen(TINT, color, ticks));
    }

    public static void falseMorning(ServerPlayer player) {
        ServerPlayNetworking.send(player, new Screen(TINT, 0x60FFD890, 20 * 12));
    }

    private Payloads() {
    }
}
