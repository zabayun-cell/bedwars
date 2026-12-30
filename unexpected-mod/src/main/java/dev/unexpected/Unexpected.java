package dev.unexpected;

import dev.unexpected.config.UnexpectedConfig;
import dev.unexpected.command.ModCommands;
import dev.unexpected.data.ModState;
import dev.unexpected.event.Encounters;
import dev.unexpected.event.EventManager;
import dev.unexpected.net.Payloads;
import dev.unexpected.night.BloodMoon;
import dev.unexpected.night.Nightmare;
import dev.unexpected.quest.QuestManager;
import dev.unexpected.world.Director;
import dev.unexpected.world.Effects;
import dev.unexpected.world.Gateway;
import dev.unexpected.world.Scheduler;
import dev.unexpected.world.StructureHaunt;
import dev.unexpected.world.Traps;
import dev.unexpected.world.ImpossibleDoor;
import dev.unexpected.world.Structures;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

public final class Unexpected implements ModInitializer {
    public static final String MOD_ID = "unexpected";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static UnexpectedConfig config = new UnexpectedConfig();

    @Override
    public void onInitialize() {
        reloadConfig();
        ModContent.register();
        Payloads.register();
        Encounters.register();
        ModCommands.register();

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            Gateway.removeAll(server);
            Scheduler.flush();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            EventManager.reset();
            Nightmare.reset();
            Director.reset();
            Traps.reset();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Nightmare.tick(server);
            Scheduler.tick(server);
            int tick = server.getTickCount();
            if (tick % 5 == 0) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    Traps.step(player);
                    if (player.level().dimension() == ModContent.HOUSE) {
                        ImpossibleDoor.corridor(player);
                    }
                }
            }
            if (tick % 20 != 0) {
                return;
            }
            BloodMoon.tick(server);
            Gateway.tick(server);
            EventManager.tick(server);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.isSpectator()) {
                    continue;
                }
                QuestManager.tick(player);
                Director.music(player);
                Director.ambient(player);
                Director.sanity(player);
                if (tick % 100 == 0) {
                    StructureHaunt.tick(player);
                }
                if (tick % 1200 == 0) {
                    Payloads.atmosphere(player);
                }
                if (player.level().dimension() == ModContent.HOUSE) {
                    ImpossibleDoor.haunt(player);
                } else if (config.biomeEvents && tick % 100 == 0) {
                    Structures.explore(player);
                }
            }
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(player instanceof ServerPlayer serverPlayer) || hand != InteractionHand.MAIN_HAND
                    || player.isSpectator()) {
                return InteractionResult.PASS;
            }
            if (Gateway.use(serverPlayer, hit.getBlockPos())) {
                return InteractionResult.SUCCESS;
            }
            if (Traps.use(serverPlayer, hit.getBlockPos())) {
                return InteractionResult.FAIL;
            }
            ModState state = ModState.get(serverPlayer.level().getServer());
            if (state.mimics.remove(ModState.key(serverPlayer.level(), hit.getBlockPos()))) {
                state.setDirty();
                Effects.sound(serverPlayer, "knock", serverPlayer.position(), 1f, 0.6f);
            }
            return ImpossibleDoor.use(serverPlayer, hit.getBlockPos()) ? InteractionResult.SUCCESS
                    : InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, block, entity) -> {
            if (player instanceof ServerPlayer serverPlayer) {
                QuestManager.blockBroken(serverPlayer, block);
            }
        });
        EntitySleepEvents.ALLOW_SLEEPING.register((player, pos) ->
                player instanceof ServerPlayer serverPlayer ? Nightmare.trySleep(serverPlayer) : null);
        LOGGER.info("UNEXPECTED dimuat");
    }

    public static void reloadConfig() {
        try {
            config = UnexpectedConfig.load(FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json"));
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Konfigurasi gagal dibaca, memakai nilai sebelumnya", e);
        }
    }

    public static UnexpectedConfig config() {
        return config;
    }
}
