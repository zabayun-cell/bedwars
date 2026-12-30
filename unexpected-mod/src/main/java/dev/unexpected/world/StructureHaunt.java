package dev.unexpected.world;

import dev.unexpected.data.Journal;
import dev.unexpected.entity.Kind;
import dev.unexpected.event.Encounters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Kejadian di dalam struktur mod dan pencatatan kunjungan. Dipanggil tiap 5 detik. */
public final class StructureHaunt {
    public static void tick(ServerPlayer player) {
        ServerLevel level = player.level();
        BlockPos pos = player.blockPosition();
        var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for (Structure structure : level.structureManager().getAllStructuresAt(pos).keySet()) {
            var id = registry.getKey(structure);
            if (id == null || !id.getNamespace().equals("unexpected")
                    || !level.structureManager().getStructureWithPieceAt(pos, structure).isValid()) {
                continue;
            }
            Journal.record(player, "structure:" + id.getPath());
            if (player.getRandom().nextInt(5) == 0) {
                event(player, id.getPath());
            }
            return;
        }
    }

    private static void event(ServerPlayer player, String structure) {
        ServerLevel level = player.level();
        BlockPos o = player.blockPosition();
        if (structure.equals("destroyed_city") || structure.equals("dead_village") || structure.equals("survivor_camp")) {
            // Ghost Town: terlihat dihuni dari jauh, kosong saat didekati
            Encounters.spawn(player, Kind.LONER, Effects.surface(player, 14, 24), false);
            return;
        }
        switch (player.getRandom().nextInt(4)) {
            case 0 -> Effects.sound(player, "footstep", player.position().add(0, 5, 0), 1f, 0.7f);
            case 1 -> Effects.sound(player, "knock", Effects.around(player, 6), 1f, 0.8f);
            case 2 -> {
                for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, -1, -6), o.offset(6, 3, 6))) {
                    var state = level.getBlockState(p);
                    if (state.getBlock() instanceof DoorBlock door) {
                        door.setOpen(null, level, state, p, !state.getValue(DoorBlock.OPEN));
                        return;
                    }
                }
            }
            default -> {
                // lampu mati 15 detik
                for (BlockPos p : BlockPos.betweenClosed(o.offset(-7, -1, -7), o.offset(7, 4, 7))) {
                    var state = level.getBlockState(p);
                    if (state.is(Blocks.LANTERN) || state.is(Blocks.SOUL_LANTERN)) {
                        BlockPos at = p.immutable();
                        level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                        Scheduler.after(level.getServer(), 300, () -> {
                            if (level.getBlockState(at).isAir()) {
                                level.setBlock(at, state, Block.UPDATE_CLIENTS);
                            }
                        });
                    }
                }
            }
        }
    }

    private StructureHaunt() {
    }
}
