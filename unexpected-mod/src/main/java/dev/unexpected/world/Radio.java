package dev.unexpected.world;

import dev.unexpected.ModContent;
import dev.unexpected.data.Journal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Sinyal radio: statis, pesan, bisikan, atau koordinat struktur. */
public final class Radio {
    private static final TagKey<Structure> STRUCTURES = TagKey.create(Registries.STRUCTURE, ModContent.id("radio"));
    private static final String[] MESSAGES = {"...kssh... do not come to the hospital...",
            "...day forty one... we can still hear it...", "...if you receive this, turn it off...",
            "...the door... is not... a door...", "...kssshhh...", "...count them again..."};

    public static void tune(ServerPlayer player) {
        var random = player.getRandom();
        Effects.sound(player, "static", player.position(), 0.8f, 1f);
        int roll = random.nextInt(6);
        if (roll == 0) {
            say(player, "...signal lost.");
        } else if (roll == 1) {
            Effects.sound(player, "whisper", player.position(), 1f, 0.8f);
        } else if (roll == 2) {
            BlockPos pos = player.level().findNearestMapStructure(STRUCTURES, player.blockPosition(), 50, false);
            say(player, pos == null ? "...no beacon..." : "...coordinates... " + pos.getX() + ", " + pos.getZ() + "...");
        } else {
            say(player, MESSAGES[random.nextInt(MESSAGES.length)]);
        }
        Journal.record(player, "event:radio_signal");
    }

    private static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal("[Radio] " + text));
    }

    private Radio() {
    }
}
