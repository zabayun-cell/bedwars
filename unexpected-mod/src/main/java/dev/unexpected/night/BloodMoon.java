package dev.unexpected.night;

import dev.unexpected.Unexpected;
import dev.unexpected.data.ModState;
import dev.unexpected.net.Payloads;
import dev.unexpected.world.Effects;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class BloodMoon {
    public static boolean active(MinecraftServer server) {
        return ModState.get(server).bloodMoon;
    }

    public static void start(MinecraftServer server) {
        ModState state = ModState.get(server);
        state.bloodMoon = true;
        state.setDirty();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.displayClientMessage(Component.literal("The moon is wrong tonight."), true);
            Effects.sound(player, "bloodmoon", player.position(), 1f, 1f);
            Payloads.atmosphere(player);
        }
    }

    public static void tick(MinecraftServer server) {
        ModState state = ModState.get(server);
        var world = server.overworld();
        long day = world.getDayTime() / 24000;
        boolean night = Effects.night(world);
        if (state.bloodMoon && (!night || !Unexpected.config().bloodMoon)) {
            state.bloodMoon = false;
            state.setDirty();
        } else if (night && state.lastNight != day) {
            state.lastNight = day;
            state.setDirty();
            // peluang 4% per malam, tidak pada 3 hari pertama
            if (Unexpected.config().bloodMoon && day >= 3 && world.getRandom().nextInt(25) == 0) {
                start(server);
            }
        }
    }

    private BloodMoon() {
    }
}
