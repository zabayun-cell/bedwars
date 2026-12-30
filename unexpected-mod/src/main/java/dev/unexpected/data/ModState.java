package dev.unexpected.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ModState extends SavedData {
    public final Set<String> doors = new HashSet<>();
    public final Set<String> mimics = new HashSet<>();
    public final Set<String> cells = new HashSet<>();
    public final Map<UUID, PlayerData> players = new HashMap<>();
    public int houseCount;
    public boolean bloodMoon;
    public long lastNight = -1;
    public long spawn;

    private static final Codec<Set<String>> SET = Codec.STRING.listOf()
            .xmap(list -> (Set<String>) new HashSet<>(list), set -> (List<String>) new ArrayList<>(set));

    private static final Codec<ModState> CODEC = RecordCodecBuilder.create(i -> i.group(
            SET.fieldOf("doors").forGetter(s -> s.doors),
            SET.fieldOf("mimics").forGetter(s -> s.mimics),
            SET.fieldOf("cells").forGetter(s -> s.cells),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, PlayerData.CODEC).fieldOf("players").forGetter(s -> s.players),
            Codec.INT.fieldOf("houses").forGetter(s -> s.houseCount),
            Codec.BOOL.fieldOf("blood_moon").forGetter(s -> s.bloodMoon),
            Codec.LONG.fieldOf("last_night").forGetter(s -> s.lastNight),
            Codec.LONG.optionalFieldOf("spawn", 0L).forGetter(s -> s.spawn)
    ).apply(i, (doors, mimics, cells, players, houses, blood, night, spawn) -> {
        ModState s = new ModState();
        s.doors.addAll(doors);
        s.mimics.addAll(mimics);
        s.cells.addAll(cells);
        s.players.putAll(players);
        s.houseCount = houses;
        s.bloodMoon = blood;
        s.lastNight = night;
        s.spawn = spawn;
        return s;
    }));

    private static final SavedDataType<ModState> TYPE =
            new SavedDataType<>("unexpected_state", ModState::new, CODEC, null);

    public static ModState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public PlayerData player(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerData());
    }

    public static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().identifier() + " " + pos.asLong();
    }
}
