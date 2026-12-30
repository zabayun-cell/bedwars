package dev.unexpected.event;

import net.minecraft.server.level.ServerPlayer;

import java.util.function.Predicate;

/**
 * @param condition pemicu, biome, dan waktu; bila false event batal
 * @param action    mengembalikan false bila event batal (mis. tidak ada tempat)
 */
public record HorrorEvent(String id, Rarity rarity, int cooldownSeconds, boolean monster,
                          Predicate<ServerPlayer> condition, Predicate<ServerPlayer> action) {
}
