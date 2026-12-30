package dev.unexpected.quest;

import dev.unexpected.Unexpected;
import dev.unexpected.data.ModState;
import dev.unexpected.data.PlayerData;
import dev.unexpected.world.Effects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class QuestManager {
    public static final String[] IDS = {"woodcutter", "lost_item", "explorer", "silent_night", "search",
            "signal", "path"};

    public static boolean hasQuest(ServerPlayer player) {
        return !data(player).quest.isEmpty();
    }

    private static PlayerData data(ServerPlayer player) {
        return ModState.get(player.level().getServer()).player(player.getUUID());
    }

    private static void dirty(ServerPlayer player) {
        ModState.get(player.level().getServer()).setDirty();
    }

    private static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal("[?] " + text));
    }

    public static boolean offer(ServerPlayer player, String id) {
        BlockPos target = Effects.surface(player, 40, 72);
        if (target == null) {
            return false;
        }
        PlayerData d = data(player);
        d.quest = id;
        d.progress = 0;
        d.target = target.asLong();
        long now = player.level().getGameTime();
        d.deadline = switch (id) {
            case "woodcutter", "lost_item", "signal" -> now + 20 * 600;
            default -> 0;
        };
        String where = " (" + target.getX() + ", " + target.getZ() + ")";
        switch (id) {
            case "woodcutter" -> say(player, "Tebang 16 Oak Log.");
            case "silent_night" -> say(player, "Bertahanlah sampai pagi.");
            case "explorer" -> say(player, "Datangi tempat ini" + where);
            case "signal" -> say(player, "Cari sumber suara itu" + where);
            case "path" -> say(player, "Ikuti jejaknya, mulai dari" + where);
            default -> {
                say(player, (id.equals("lost_item") ? "Ada barang hilang di" : "Cari benda aneh di") + where);
                ItemStack stack = new ItemStack(id.equals("lost_item") ? Items.COMPASS : Items.ECHO_SHARD);
                stack.set(DataComponents.CUSTOM_NAME, Component.literal("???"));
                ItemEntity item = new ItemEntity(player.level(), target.getX() + .5, target.getY() + .3,
                        target.getZ() + .5, stack);
                item.setUnlimitedLifetime();
                player.level().addFreshEntity(item);
            }
        }
        dirty(player);
        return true;
    }

    public static void abandon(ServerPlayer player) {
        data(player).quest = "";
        dirty(player);
    }

    private static void finish(ServerPlayer player) {
        dev.unexpected.data.Journal.record(player, "quest:" + data(player).quest);
        // Sebagian quest berakhir tanpa penjelasan
        if (player.getRandom().nextInt(6) == 0) {
            say(player, "...");
        } else {
            say(player, "Selesai.");
            ItemStack reward = new ItemStack(player.getRandom().nextBoolean() ? Items.BREAD : Items.TORCH, 4);
            if (!player.getInventory().add(reward)) {
                player.drop(reward, false);
            }
        }
        abandon(player);
    }

    public static void blockBroken(ServerPlayer player, BlockState state) {
        PlayerData d = data(player);
        if (d.quest.equals("woodcutter") && state.is(BlockTags.OAK_LOGS) && !state.is(Blocks.STRIPPED_OAK_LOG)) {
            d.progress++;
            player.displayClientMessage(Component.literal(d.progress + "/16"), true);
            dirty(player);
            if (d.progress >= 16) {
                finish(player);
            }
        }
    }

    /** Dipanggil tiap detik. */
    public static void tick(ServerPlayer player) {
        PlayerData d = data(player);
        var level = player.level();
        if (d.away) {
            return;
        }
        if (d.quest.isEmpty()) {
            // satu kesempatan tiap minimal 10 menit nyata, peluang 40%
            long clock = System.currentTimeMillis();
            if (Unexpected.config().nightQuests && Effects.night(level) && clock - d.lastOffer >= 600_000) {
                d.lastOffer = clock;
                dirty(player);
                if (player.getRandom().nextInt(5) >= 2) {
                    return;
                }
                offer(player, IDS[player.getRandom().nextInt(IDS.length)]);
            }
            return;
        }
        if (d.deadline > 0 && level.getGameTime() > d.deadline) {
            say(player, "Terlambat.");
            abandon(player);
            return;
        }
        BlockPos target = BlockPos.of(d.target);
        // Anomali: hanya di sekitar area quest, atau selama quest tanpa lokasi
        boolean area = d.quest.equals("woodcutter") || d.quest.equals("silent_night")
                || player.blockPosition().distSqr(target.atY(player.getBlockY())) < 24 * 24;
        if (area && Unexpected.config().isEventEnabled("quest_anomaly") && player.getRandom().nextInt(30) == 0) {
            level.sendParticles(player, ParticleTypes.SCULK_SOUL, false, false, player.getX(), player.getY() + 1,
                    player.getZ(), 25, 6, 1, 6, 0.01);
            Effects.sound(player, player.getRandom().nextBoolean() ? "whisper" : "branch",
                    Effects.around(player, 7), 1f, 0.6f);
        }
        boolean near = player.blockPosition().distSqr(target.atY(player.getBlockY())) < 9;
        switch (d.quest) {
            case "silent_night" -> {
                if (!player.isAlive()) {
                    abandon(player);
                } else if (!Effects.night(level)) {
                    finish(player);
                }
            }
            case "explorer", "lost_item", "search" -> {
                if (near) {
                    finish(player);
                }
            }
            case "signal" -> {
                if (near) {
                    finish(player);
                } else if (level.getGameTime() % 100 < 20) {
                    Effects.sound(player, "whisper", Vec3.atCenterOf(target), 4f, 0.6f);
                }
            }
            case "path" -> {
                level.sendParticles(player, ParticleTypes.SOUL_FIRE_FLAME, true, false, target.getX() + .5,
                        target.getY() + 1, target.getZ() + .5, 8, 0.2, 1, 0.2, 0);
                if (near) {
                    d.progress++;
                    BlockPos next = Effects.surface(player, 20, 32);
                    if (d.progress >= 4) {
                        finish(player);
                    } else if (next != null) {
                        d.target = next.asLong();
                        dirty(player);
                    }
                }
            }
            default -> {
            }
        }
    }

    private QuestManager() {
    }
}
