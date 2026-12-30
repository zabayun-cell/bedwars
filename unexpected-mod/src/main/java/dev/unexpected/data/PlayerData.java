package dev.unexpected.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Data tersimpan per pemain. */
public final class PlayerData {
    public int house;
    /** true selama pemain berada di rumah atau mimpi. */
    public boolean away;
    public String dimension = "minecraft:overworld";
    public double x, y, z;
    public String quest = "";
    public int progress;
    public long target;
    public long deadline;
    public long lastOffer;
    public Origin origin;
    public final java.util.Set<String> log = new java.util.HashSet<>();

    public static final Codec<PlayerData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("house").forGetter(d -> d.house),
            Codec.BOOL.fieldOf("away").forGetter(d -> d.away),
            Codec.STRING.fieldOf("dimension").forGetter(d -> d.dimension),
            Codec.DOUBLE.fieldOf("x").forGetter(d -> d.x),
            Codec.DOUBLE.fieldOf("y").forGetter(d -> d.y),
            Codec.DOUBLE.fieldOf("z").forGetter(d -> d.z),
            Codec.STRING.fieldOf("quest").forGetter(d -> d.quest),
            Codec.INT.fieldOf("progress").forGetter(d -> d.progress),
            Codec.LONG.fieldOf("target").forGetter(d -> d.target),
            Codec.LONG.fieldOf("deadline").forGetter(d -> d.deadline),
            Codec.LONG.optionalFieldOf("last_offer", 0L).forGetter(d -> d.lastOffer),
            Origin.CODEC.optionalFieldOf("origin").forGetter(d -> java.util.Optional.ofNullable(d.origin)),
            Codec.STRING.listOf().optionalFieldOf("log", java.util.List.of()).forGetter(d -> java.util.List.copyOf(d.log))
    ).apply(i, (house, away, dim, x, y, z, quest, progress, target, deadline, lastOffer, origin, log) -> {
        PlayerData d = new PlayerData();
        d.house = house;
        d.away = away;
        d.dimension = dim;
        d.x = x;
        d.y = y;
        d.z = z;
        d.quest = quest;
        d.progress = progress;
        d.target = target;
        d.deadline = deadline;
        d.lastOffer = lastOffer;
        d.origin = origin.orElse(null);
        d.log.addAll(log);
        return d;
    }));

    public void remember(ServerPlayer player) {
        away = true;
        dimension = player.level().dimension().identifier().toString();
        x = player.getX();
        y = player.getY();
        z = player.getZ();
    }

    public ServerLevel returnLevel(MinecraftServer server) {
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(dimension)));
        return level == null ? server.overworld() : level;
    }
}
