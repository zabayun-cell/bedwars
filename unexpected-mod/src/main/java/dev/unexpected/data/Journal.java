package dev.unexpected.data;

import dev.unexpected.entity.Kind;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import java.util.List;

/** Encounter Log per pemain. Yang belum ditemukan tetap tersembunyi. */
public final class Journal {
    public static void record(ServerPlayer player, String entry) {
        ModState state = ModState.get(player.level().getServer());
        if (state.player(player.getUUID()).log.add(entry)) {
            state.setDirty();
        }
    }

    public static void show(ServerPlayer player) {
        var log = ModState.get(player.level().getServer()).player(player.getUUID()).log;
        player.sendSystemMessage(Component.literal("=== ENCOUNTER LOG ==="));
        String[][] groups = {{"monster", "Monster"}, {"structure", "Struktur"}, {"event", "Anomali & event"},
                {"quest", "Quest selesai"}};
        for (String[] group : groups) {
            List<String> found = log.stream().filter(e -> e.startsWith(group[0] + ":"))
                    .map(e -> e.substring(group[0].length() + 1).replace('_', ' ')).sorted().toList();
            String total = switch (group[0]) {
                case "monster" -> "/" + Kind.values().length;
                default -> "";
            };
            player.sendSystemMessage(Component.literal(group[1] + " (" + found.size() + total + "): "
                    + (found.isEmpty() ? "???" : String.join(", ", found))));
        }
    }

    private Journal() {
    }
}
