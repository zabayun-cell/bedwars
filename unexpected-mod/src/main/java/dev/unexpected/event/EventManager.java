package dev.unexpected.event;

import dev.unexpected.Unexpected;
import dev.unexpected.config.UnexpectedConfig;
import dev.unexpected.entity.Apparition;
import dev.unexpected.night.BloodMoon;
import dev.unexpected.quest.QuestManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class EventManager {
    public static final Map<String, HorrorEvent> EVENTS = new LinkedHashMap<>();
    private static final Map<UUID, Map<String, Long>> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final int MAX_ENTITIES = 2;

    public static void add(HorrorEvent event) {
        EVENTS.put(event.id(), event);
    }

    public static void reset() {
        COOLDOWNS.clear();
        NEXT.clear();
    }

    /** Dipanggil sekali per detik. */
    public static void tick(MinecraftServer server) {
        UnexpectedConfig config = Unexpected.config();
        long now = server.getTickCount();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator() || player.isSleeping() || !player.isAlive()) {
                continue;
            }
            Long next = NEXT.get(player.getUUID());
            if (next == null) {
                NEXT.put(player.getUUID(), now + 20L * 180); // masa tenang saat baru masuk
                continue;
            }
            if (now < next || config.eventFrequency <= 0) {
                continue;
            }
            double boost = 1;
            if (BloodMoon.active(server)) {
                boost *= 2;
            }
            if (QuestManager.hasQuest(player)) {
                boost *= 1.4;
            }
            // pemeriksaan tiap 2-4 menit; tidak semua menghasilkan encounter
            double wait = (120 + player.getRandom().nextInt(121)) / (config.eventFrequency * boost);
            NEXT.put(player.getUUID(), now + (long) (20 * wait));
            if (player.getRandom().nextFloat() < 0.7f) {
                HorrorEvent event = pick(player, now);
                if (event != null) {
                    run(player, event);
                }
            }
        }
    }

    private static HorrorEvent pick(ServerPlayer player, long now) {
        UnexpectedConfig config = Unexpected.config();
        Map<String, Long> cooldowns = COOLDOWNS.getOrDefault(player.getUUID(), Map.of());
        int nearby = player.level().getEntitiesOfClass(Apparition.class, player.getBoundingBox().inflate(96),
                a -> a.belongsTo(player)).size();
        double roll = player.getRandom().nextDouble() * 100;
        int tier = 0;
        for (Rarity r : Rarity.values()) {
            roll -= r.weight;
            if (roll < 0) {
                tier = r.ordinal();
                break;
            }
        }
        // bila tingkat terpilih kosong, turun ke tingkat di bawahnya
        for (; tier >= 0; tier--) {
            List<HorrorEvent> pool = new ArrayList<>();
            for (HorrorEvent e : EVENTS.values()) {
                if (e.rarity().ordinal() != tier || !config.isEventEnabled(e.id())
                        || cooldowns.getOrDefault(e.id(), 0L) > now
                        || (e.monster() && (nearby >= MAX_ENTITIES
                        || player.getRandom().nextDouble() > config.monsterFrequency))
                        || (e.id().equals("herobrine") && !config.herobrine)
                        || !e.condition().test(player)) {
                    continue;
                }
                pool.add(e);
            }
            if (!pool.isEmpty()) {
                return pool.get(player.getRandom().nextInt(pool.size()));
            }
        }
        return null;
    }

    public static boolean run(ServerPlayer player, HorrorEvent event) {
        boolean done = event.action().test(player);
        if (done) {
            if (!event.monster()) {
                dev.unexpected.data.Journal.record(player, "event:" + event.id());
            }
            COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new HashMap<>())
                    .put(event.id(), player.level().getServer().getTickCount() + 20L * event.cooldownSeconds());
        }
        return done;
    }

    private EventManager() {
    }
}
