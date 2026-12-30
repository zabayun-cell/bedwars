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
import dev.unexpected.world.ImpossibleDoor;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import dev.unexpected.data.ModState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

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
                        .then(admin("visit").executes(c -> visit(c, "forgotten_woods"))
                                .then(Commands.argument("biome", StringArgumentType.word())
                                        .executes(c -> visit(c, StringArgumentType.getString(c, "biome")))))
                        .then(admin("return").executes(ModCommands::back))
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

    /** /unexpected visit [biome]: pergi ke dunia horor, mendarat di tanah kering. */
    private static int visit(CommandContext<CommandSourceStack> c, String biome) throws CommandSyntaxException {
        var player = c.getSource().getPlayerOrException();
        var server = c.getSource().getServer();
        ServerLevel level = server.getLevel(ModContent.UNKNOWN);
        if (level == null) {
            return 0;
        }
        var found = level.findClosestBiome3d(holder -> holder.unwrapKey()
                .map(key -> key.identifier().equals(ModContent.id(biome))).orElse(false),
                new BlockPos(0, 80, 0), 6400, 32, 64);
        if (found == null) {
            c.getSource().sendFailure(Component.literal("Biome tidak ditemukan: " + biome));
            return 0;
        }
        BlockPos center = found.getFirst();
        BlockPos safe = null;
        for (int i = 0; i < 80 && safe == null; i++) {
            int x = center.getX() + (i % 9 - 4) * 6;
            int z = center.getZ() + (i / 9 - 4) * 6;
            level.getChunk(x >> 4, z >> 4);
            BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            var ground = level.getBlockState(pos.below());
            if (Effects.standable(level, pos) && ground.getFluidState().isEmpty()
                    && !ground.is(Blocks.ICE) && !ground.is(Blocks.PACKED_ICE)) {
                safe = pos;
            }
        }
        if (safe == null) {
            level.getChunk(center.getX() >> 4, center.getZ() >> 4);
            safe = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,
                    new BlockPos(center.getX(), 0, center.getZ()));
            level.setBlockAndUpdate(safe.below(), Blocks.COBBLESTONE.defaultBlockState());
        }
        if (player.level().dimension() != ModContent.UNKNOWN) {
            ModState state = ModState.get(server);
            state.player(player.getUUID()).remember(player);
            state.setDirty();
        }
        ImpossibleDoor.teleport(player, level, Vec3.atBottomCenterOf(safe), 0);
        c.getSource().sendSuccess(() -> Component.literal("Kamu di " + biome
                + ". Kembali dengan /unexpected return"), false);
        return 1;
    }

    private static int back(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var player = c.getSource().getPlayerOrException();
        var data = ModState.get(c.getSource().getServer()).player(player.getUUID());
        if (data.x == 0 && data.y == 0 && data.z == 0) {
            c.getSource().sendFailure(Component.literal("Belum ada posisi asal tersimpan"));
            return 0;
        }
        ImpossibleDoor.goBack(player);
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
