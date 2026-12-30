package dev.unexpected.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.unexpected.ModContent;
import dev.unexpected.Unexpected;
import dev.unexpected.event.EventManager;
import dev.unexpected.event.HorrorEvent;
import dev.unexpected.night.BloodMoon;
import dev.unexpected.night.Nightmare;
import dev.unexpected.quest.QuestManager;
import dev.unexpected.world.Effects;
import dev.unexpected.world.Gateway;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

public final class ModCommands {
    private static final SuggestionProvider<CommandSourceStack> EVENT_IDS =
            (c, b) -> SharedSuggestionProvider.suggest(EventManager.EVENTS.keySet(), b);

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> dispatcher.register(
                Commands.literal("unexpected")
                        .then(Commands.literal("abandon").executes(c -> {
                            QuestManager.abandon(c.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(admin("visit").executes(c -> gate(c, false)))
                        .then(Commands.literal("return").executes(c -> gate(c, true)))
                        .then(Commands.literal("log").executes(c -> {
                            dev.unexpected.data.Journal.show(c.getSource().getPlayerOrException());
                            return 1;
                        }))
                        .then(admin("bloodmoon").executes(c -> {
                            BloodMoon.start(c.getSource().getServer());
                            return 1;
                        }))
                        .then(admin("trigger").then(Commands.argument("event", StringArgumentType.word())
                                .suggests(EVENT_IDS).executes(ModCommands::trigger)))
                        .then(admin("quest").then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(QuestManager.IDS, b))
                                .executes(c -> {
                                    String id = StringArgumentType.getString(c, "id");
                                    if (!java.util.Arrays.asList(QuestManager.IDS).contains(id)) {
                                        return 0;
                                    }
                                    return QuestManager.offer(c.getSource().getPlayerOrException(), id) ? 1 : 0;
                                })))
                        .then(admin("nightmare").then(Commands.argument("type", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        new String[]{"dream", "distorted", "false_morning", "visitor"}, b))
                                .executes(c -> {
                                    Nightmare.start(c.getSource().getPlayerOrException(),
                                            StringArgumentType.getString(c, "type"));
                                    return 1;
                                })))
                        .then(admin("reload").executes(c -> {
                            Unexpected.reloadConfig();
                            c.getSource().sendSuccess(() -> Component.literal("Konfigurasi dimuat ulang"), false);
                            return 1;
                        }))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
    }

    /** Tidak langsung teleport: memunculkan pintu yang harus dibuka. */
    private static int gate(CommandContext<CommandSourceStack> c, boolean back) throws CommandSyntaxException {
        var player = c.getSource().getPlayerOrException();
        boolean inside = player.level().dimension() == ModContent.UNKNOWN;
        if (inside != back) {
            c.getSource().sendFailure(Component.literal(back ? "Kamu tidak di Horror Dimension"
                    : "Kamu sudah di Horror Dimension"));
            return 0;
        }
        if (!Gateway.summon(player)) {
            c.getSource().sendFailure(Component.literal("Tidak ada ruang untuk pintu. Pindah ke tempat terbuka."));
            return 0;
        }
        return 1;
    }

    private static int trigger(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var player = c.getSource().getPlayerOrException();
        HorrorEvent event = EventManager.EVENTS.get(StringArgumentType.getString(c, "event"));
        if (event == null || !EventManager.run(player, event)) {
            c.getSource().sendFailure(Component.literal("Event tidak dikenal atau tidak ada tempat (biome "
                    + Effects.biome(player) + ")"));
            return 0;
        }
        return 1;
    }

    private ModCommands() {
    }
}
