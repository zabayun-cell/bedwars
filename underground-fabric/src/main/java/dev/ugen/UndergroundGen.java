package dev.ugen;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class UndergroundGen implements ModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("UndergroundGen");
    private static final StructureType[] ORDER = {
        StructureType.NEST, StructureType.BIG_BASE, StructureType.TNT_FARM, StructureType.IRON_FARM, StructureType.MEGA_CANE, StructureType.MEGA_CROP, StructureType.HALL, StructureType.ARMORY,
        StructureType.FARM_MEGA, StructureType.LIBRARY, StructureType.ARMORY_BASE, StructureType.LIBRARY_BASE,
        StructureType.FARM_BIG, StructureType.RAIDED,
        StructureType.BASE, StructureType.STASH, StructureType.FARM_BASIC
    };

    /** config/undergroundgen.json */
    private static final class Rule {
        double chance, minDistance;
        Rule(double c, double d) { chance = c; minDistance = d; }
    }
    private static final class Config {
        double globalMinDistance = 40, randomChance = 0.35;
        int centerY = -40, spread = 14, minAboveBedrock = 6, maxY = 40;
        Map<String, Rule> structures = new LinkedHashMap<>();
    }

    private final ArrayDeque<ChunkPos> queue = new ArrayDeque<>();
    private Config cfg;
    private Registry reg;
    private int ticks;

    @Override
    public void onInitialize() {
        loadCfg();
        ServerLifecycleEvents.SERVER_STARTED.register(this::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { if (reg != null) reg.save(); });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { queue.clear(); reg = null; });
        ServerChunkEvents.CHUNK_GENERATE.register((level, chunk) -> {
            if (level.dimension() == Level.OVERWORLD) queue.add(chunk.getPos());
        });
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        registerCommands();
    }

    private void start(MinecraftServer server) {
        for (Material m : Material.values())
            if (!m.exists()) LOG.warn("Material tidak ada di versi ini: {}", m);
        reg = new Registry(server.getWorldPath(LevelResource.ROOT).resolve("undergroundgen.txt"));
        reg.load();
    }

    private static Config defaults() {
        Config c = new Config();
        Object[] d = {
            "farm_basic", 4.0, 64, "farm_big", 0.8, 128, "farm_mega", 0.03, 500, "stash", 0.4, 96, "base", 1.2, 128,
            "hall", 0.15, 256, "raided", 0.5, 128, "armory", 0.1, 256, "library", 0.15, 200, "mega_cane", 0.04, 500,
            "mega_crop", 0.04, 500, "armory_base", 0.25, 160, "library_base", 0.25, 160, "big_base", 0.06, 400,
            "nest", 0.012, 800, "tnt_farm", 0.10, 160, "iron_farm", 0.10, 160
        };
        for (int i = 0; i < d.length; i += 3)
            c.structures.put((String) d[i], new Rule((Double) d[i + 1], (Integer) d[i + 2]));
        return c;
    }

    private void loadCfg() {
        Path f = FabricLoader.getInstance().getConfigDir().resolve("undergroundgen.json");
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (!Files.exists(f)) Files.writeString(f, gson.toJson(defaults()));
            cfg = gson.fromJson(Files.readString(f), Config.class);
        } catch (IOException | RuntimeException e) {
            LOG.error("Config rusak, pakai bawaan", e);
            cfg = defaults();
        }
    }

    private Rule rule(StructureType t) {
        Rule r = cfg.structures.get(t.key);
        return r != null ? r : new Rule(0, 64);
    }

    // ---------- auto-generate ----------
    private void tick(MinecraftServer server) {
        if (reg == null) return;
        if (++ticks % 6000 == 0) reg.save();
        ServerLevel w = server.overworld();
        // maksimal satu chunk yang menghasilkan struktur per tick, supaya tidak lag
        for (int i = 0; i < 64 && !queue.isEmpty(); i++)
            if (tryGenerate(w, queue.poll())) break;
    }

    private boolean tryGenerate(ServerLevel w, ChunkPos c) {
        Random rnd = new Random(w.getSeed() * 31L + c.x * 341873128712L + c.z * 132897987541L);
        boolean tried = false;
        for (StructureType t : ORDER) {
            if (rnd.nextDouble() * 100.0 >= rule(t).chance) continue;
            tried |= place(w, c.x, c.z, t, rnd);
        }
        return tried;
    }

    private int pickY(ServerLevel w, Random r, int h) {
        int lo = w.getMinY() + cfg.minAboveBedrock;
        int hi = Math.min(cfg.maxY, w.getMaxY() + 1 - 10) - h;
        if (hi < lo) return lo;
        int y = r.nextDouble() < cfg.randomChance
            ? lo + r.nextInt(hi - lo + 1)
            : (int) Math.round(cfg.centerY + r.nextGaussian() * cfg.spread);
        return Math.max(lo, Math.min(hi, y));
    }

    /** Semua blok di area (+1 blok margin) harus padat: tidak ada gua, air, atau lava. */
    @SuppressWarnings("deprecation")
    private boolean solidBox(ServerLevel w, int x1, int y1, int z1, int x2, int y2, int z2) {
        if (y1 < w.getMinY() || y2 > w.getMaxY()) return false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++)
                    if (!w.getBlockState(p.set(x, y, z)).isSolid()) return false;
        return true;
    }

    private boolean place(ServerLevel w, int cx, int cz, StructureType t, Random rnd) {
        int ox = t.sx <= 14 ? 1 + rnd.nextInt(15 - t.sx) : rnd.nextInt(16);
        int oz = t.sz <= 14 ? 1 + rnd.nextInt(15 - t.sz) : rnd.nextInt(16);
        int wx = cx * 16 + ox, wz = cz * 16 + oz;
        double mx = wx + t.sx / 2.0, mz = wz + t.sz / 2.0;
        String world = w.dimension().identifier().toString();
        if (reg.tooClose(world, t.key, mx, mz, cfg.globalMinDistance, rule(t).minDistance, Math.max(t.sx, t.sz) / 2))
            return false;

        // load/generate semua chunk yang ditempati struktur
        for (int i = Math.floorDiv(wx - 1, 16); i <= Math.floorDiv(wx + t.sx, 16); i++)
            for (int j = Math.floorDiv(wz - 1, 16); j <= Math.floorDiv(wz + t.sz, 16); j++)
                w.getChunk(i, j);

        Random r = new Random(rnd.nextLong());
        for (int attempt = 0; attempt < (t.sx * t.sz > 1200 ? 25 : 12); attempt++) {
            int y = pickY(w, r, t.sy);
            if (!solidBox(w, wx - 1, y - 1, wz - 1, wx + t.sx, y + t.sy, wz + t.sz)) continue;
            int variant = r.nextInt(t.variants);
            Structures.build(t, variant, new Builder(w, wx, y, wz, t.sx, t.sy, t.sz, new Random(r.nextLong())));
            reg.add(new Registry.P(world, t.key, (int) mx, y, (int) mz));
            break;
        }
        return true;
    }

    // ---------- command ----------
    private static final List<String> KEYS = Arrays.stream(StructureType.values()).map(t -> t.key).toList();

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            Commands.literal("ugen")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("reload").executes(c -> { loadCfg(); return say(c, "Config reloaded."); }))
                .then(Commands.literal("list").executes(c ->
                    say(c, "Tipe: " + String.join(", ", KEYS) + "\nTotal struktur: " + reg.counts())))
                .then(Commands.literal("near").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Registry.P n = reg.nearest(p.level().dimension().identifier().toString(), p.getX(), p.getZ());
                    return say(c, n == null ? "Belum ada struktur."
                        : "Terdekat: " + n.type() + " di " + n.x() + ", " + n.y() + ", " + n.z());
                }))
                .then(Commands.literal("spawn")
                    .then(Commands.argument("tipe", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(KEYS, b))
                        .executes(c -> spawn(c, 0))
                        .then(Commands.argument("varian", IntegerArgumentType.integer(1))
                            .executes(c -> spawn(c, IntegerArgumentType.getInteger(c, "varian"))))))));
    }

    private int spawn(CommandContext<CommandSourceStack> c, int variant)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        StructureType t = StructureType.byKey(StringArgumentType.getString(c, "tipe"));
        if (t == null) return say(c, "Tipe: " + String.join(", ", KEYS));
        int v = variant == 0 ? new Random().nextInt(t.variants) : Math.min(t.variants, variant) - 1;
        ServerLevel w = c.getSource().getLevel();
        BlockPos l = p.blockPosition();
        int y = Math.max(w.getMinY() + 2, l.getY() - t.sy - 2);
        Structures.build(t, v, new Builder(w, l.getX() - t.sx / 2, y, l.getZ() - t.sz / 2, t.sx, t.sy, t.sz, new Random()));
        reg.add(new Registry.P(w.dimension().identifier().toString(), t.key, l.getX(), y, l.getZ()));
        return say(c, t.key + " varian " + (v + 1) + " dibuat di bawah kamu (Y " + y + ").");
    }
}
