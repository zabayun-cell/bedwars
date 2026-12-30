package dev.unexpected.event;

import dev.unexpected.ModContent;
import dev.unexpected.Unexpected;
import dev.unexpected.entity.Apparition;
import dev.unexpected.entity.Kind;
import dev.unexpected.night.BloodMoon;
import dev.unexpected.world.Effects;
import dev.unexpected.world.ImpossibleDoor;
import dev.unexpected.world.Structures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import dev.unexpected.net.Payloads;
import dev.unexpected.world.Director;
import dev.unexpected.world.WorldEvents;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

import java.time.LocalDate;
import java.util.function.Predicate;

import static dev.unexpected.world.Effects.night;

public final class Encounters {
    private static final String[] MESSAGES = {"I see you from far away.", "You are not alone.",
            "Don't look behind you.", "You came back."};

    public static void register() {
        Predicate<ServerPlayer> any = p -> true;
        Predicate<ServerPlayer> dark = p -> night(p.level());
        Predicate<ServerPlayer> forest = p -> {
            String b = Effects.biome(p);
            return b.contains("forest") || b.contains("wood") || b.contains("pale") || b.contains("silence");
        };
        Predicate<ServerPlayer> indoors = p -> !p.level().canSeeSky(p.blockPosition())
                && p.getY() > p.level().getSeaLevel() - 4;

        // Entitas. Sebagian punya syarat khusus, sisanya muncul di malam hari atau biome hutan.
        for (Kind kind : Kind.values()) {
            Predicate<ServerPlayer> when = switch (kind) {
                case KRAMPUS -> p -> night(p.level()) && (christmas() || Effects.biome(p).contains("frozen")
                        || Effects.biome(p).contains("snow"));
                case GUEST, RESIDENT, DOORFRAME -> indoors;
                case BEDROOM, SLEEPLESS -> indoors.and(dark);
                case DROWNED_GUEST, DEEPWATCHER -> p -> Effects.biome(p).contains("swamp")
                        || Effects.biome(p).contains("drowned") || Effects.biome(p).contains("ocean");
                case TALL_MAN, FARAWAY -> forest;
                case PEEKER, LONER, WANDERER, OBSERVER, STRANGER, LITTLE_ONE -> any;
                case LAST_VISITOR, BLACKOUT -> p -> BloodMoon.active(p.level().getServer());
                case HEROBRINE -> forest;
                default -> dark;
            };
            monster(kind, when, p -> {
                BlockPos pos = switch (kind) {
                    case GUEST -> chair(p);
                    case RESIDENT, DOORFRAME, BEDROOM, SLEEPLESS -> Effects.nearby(p, 8);
                    default -> Effects.surface(p, 22, 40);
                };
                boolean done = spawn(p, kind, pos, false);
                if (done && kind == Kind.HEROBRINE) {
                    Structures.sign(p);
                }
                return done;
            });
        }

        // Random encounters
        add("visitor", Rarity.UNCOMMON, 600, true, any,
                p -> spawn(p, Kind.LONER, Effects.surface(p, 36, 48), false));
        add("copy", Rarity.EPIC, 1200, true, any,
                p -> spawn(p, Kind.STRANGER, Effects.surface(p, 20, 28), true));
        add("knock", Rarity.UNCOMMON, 300, false, indoors, p -> sound(p, "knock", 8));
        add("footsteps", Rarity.COMMON, 180, false, any, p -> {
            Effects.sound(p, "footstep", p.position().subtract(p.getViewVector(1f).scale(4)), 1f, 0.9f);
            return true;
        });
        add("message", Rarity.EPIC, 1800, false, any, p -> {
            p.sendSystemMessage(Component.literal(MESSAGES[p.getRandom().nextInt(MESSAGES.length)]));
            return true;
        });
        add("disappearance", Rarity.RARE, 900, false, dark, Encounters::snuffTorch);
        add("mimic", Rarity.EPIC, 2400, false, any, Structures::mimic);
        add("sign", Rarity.RARE, 1200, false, forest, Structures::sign);
        add("abandoned_item", Rarity.RARE, 900, false, any, p -> {
            BlockPos pos = Effects.surface(p, 16, 32);
            if (pos == null) {
                return false;
            }
            ItemStack[] items = {new ItemStack(Items.CLOCK), new ItemStack(Items.COMPASS), new ItemStack(Items.BOOK),
                    new ItemStack(Items.LANTERN)};
            p.level().addFreshEntity(new ItemEntity(p.level(), pos.getX() + .5, pos.getY() + .2, pos.getZ() + .5,
                    items[p.getRandom().nextInt(items.length)]));
            return true;
        });
        add("impossible_door", Rarity.LEGENDARY, 3600, false, forest, ImpossibleDoor::appear);

        add("shadow_passing", Rarity.UNCOMMON, 400, false, any, p -> {
            var side = p.position().add(p.getViewVector(1f).scale(8));
            p.level().sendParticles(p, ParticleTypes.LARGE_SMOKE, false, false, side.x, side.y + 1, side.z,
                    40, 0.3, 0.8, 0.3, 0.02);
            return sound(p, "wind", 4);
        });
        add("strange_light", Rarity.RARE, 600, false, dark, p -> {
            var at = Effects.around(p, 14);
            p.level().sendParticles(p, ParticleTypes.END_ROD, true, false, at.x, at.y + 3, at.z,
                    25, 0.2, 0.2, 0.2, 0.001);
            return true;
        });
        add("sudden_silence", Rarity.RARE, 900, false, any, p -> {
            p.connection.send(new ClientboundStopSoundPacket(null, null));
            return true;
        });
        add("distortion", Rarity.EPIC, 900, false, dark, p -> {
            p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 20 * 7, 0, false, false));
            Director.play(p, "music_event");
            return true;
        });
        add("jumpscare", Rarity.LEGENDARY, 1800, false, dark, p -> {
            Payloads.jumpscare(p);
            Effects.sound(p, "jumpscare", p.position(), 0.8f, 1f);
            return true;
        });

        add("leafless", Rarity.EPIC, 1800, false, any, WorldEvents::leafless);
        add("void_hole", Rarity.LEGENDARY, 3600, false, dark, WorldEvents::voidHole);
        add("distorted_forest", Rarity.EPIC, 2400, false, forest, WorldEvents::distortedTrees);
        add("following_lights", Rarity.RARE, 900, false, forest, WorldEvents::followingLights);
        add("fake_player", Rarity.EPIC, 1200, true, any,
                p -> spawn(p, Kind.IMPOSTOR, Effects.surface(p, 26, 40), false));
        add("something_in_trees", Rarity.UNCOMMON, 600, true, forest,
                p -> spawn(p, Kind.OBSERVER, Effects.surface(p, 30, 48), false));
        add("red_sky", Rarity.EPIC, 1800, false, any, p -> {
            p.connection.send(new ClientboundStopSoundPacket(null, null));
            Payloads.tint(p, 0x50A01010, 20 * 30);
            return true;
        });
        add("wrong_way", Rarity.RARE, 1500, false, any, Structures::wrongWay);
        add("missing_house", Rarity.LEGENDARY, 3600, false, dark, p -> {
            BlockPos at = Effects.surface(p, 30, 40);
            if (at == null || p.level().dimension() != ModContent.UNKNOWN) {
                return false;
            }
            // rumah semu dari partikel yang lenyap; tidak menyentuh bangunan pemain
            p.level().sendParticles(p, ParticleTypes.LARGE_SMOKE, true, false, at.getX(), at.getY() + 3, at.getZ(),
                    300, 3, 3, 3, 0.01);
            return sound(p, "echo", 20);
        });

        // Lingkungan dinamis
        add("branch", Rarity.COMMON, 120, false, forest, p -> sound(p, "branch", 10));
        add("whisper", Rarity.COMMON, 240, false, dark, p -> sound(p, "whisper", 4));
        add("wind", Rarity.COMMON, 150, false, any, p -> sound(p, "wind", 6));
        add("distant", Rarity.UNCOMMON, 300, false, any, p -> sound(p, "monster", 30));
        add("forest_air", Rarity.COMMON, 120, false, forest, p -> sound(p, "forest", 2));
        add("odd_weather", Rarity.RARE, 600, false, any, p -> {
            String b = Effects.biome(p);
            var particle = b.contains("ashen") ? ParticleTypes.WHITE_ASH : b.contains("frozen") ? ParticleTypes.SNOWFLAKE
                    : b.contains("crimson") ? ParticleTypes.CRIMSON_SPORE : b.contains("swamp")
                    || b.contains("drowned") ? ParticleTypes.FALLING_WATER : ParticleTypes.ASH;
            p.level().sendParticles(p, particle, false, false, p.getX(), p.getY() + 4, p.getZ(),
                    600, 10, 4, 10, 0.01);
            return true;
        });
        add("before_dawn", Rarity.MYTHICAL, 3600, false, p -> {
            long t = p.level().getDayTime() % 24000;
            return t > 21500 && t < 23000;
        }, p -> {
            p.displayClientMessage(Component.literal("...not yet."), true);
            return sound(p, "whisper", 1);
        });
        add("blood_whisper", Rarity.COMMON, 200, false, p -> BloodMoon.active(p.level().getServer()),
                p -> sound(p, "bloodmoon", 12));
    }

    private static void add(String id, Rarity rarity, int cooldown, boolean monster,
                            Predicate<ServerPlayer> condition, Predicate<ServerPlayer> action) {
        EventManager.add(new HorrorEvent(id, rarity, cooldown, monster, condition, action));
    }

    private static void monster(Kind kind, Predicate<ServerPlayer> condition, Predicate<ServerPlayer> action) {
        add(kind.id(), kind.rarity, kind == Kind.HEROBRINE ? 3600 : kind.lifetime / 20 + 300, true, condition, action);
    }

    private static boolean christmas() {
        LocalDate today = LocalDate.now();
        return today.getMonthValue() == 12 && today.getDayOfMonth() >= 20;
    }

    private static boolean sound(ServerPlayer player, String name, double distance) {
        Effects.sound(player, name, Effects.around(player, distance), 1f, 0.85f + player.getRandom().nextFloat() * .3f);
        return true;
    }

    /** Menambah entitas milik satu pemain; tidak menduplikasi jenis yang sama. */
    public static boolean spawn(ServerPlayer player, Kind kind, BlockPos pos, boolean copy) {
        ServerLevel level = player.level();
        if (pos == null || !level.getEntitiesOfClass(Apparition.class, player.getBoundingBox().inflate(96),
                a -> a.kind == kind && a.belongsTo(player)).isEmpty()) {
            return false;
        }
        Apparition entity = ModContent.ENTITIES.get(kind).create(level, EntitySpawnReason.EVENT);
        if (entity == null) {
            return false;
        }
        Vec3 at = Vec3.atBottomCenterOf(pos);
        entity.snapTo(at.x, at.y, at.z, 0, 0);
        entity.haunt(player, copy);
        boolean added = level.addFreshEntity(entity);
        if (added && Unexpected.config().ambientSounds && player.getRandom().nextInt(3) != 0) {
            // posisi suara sengaja digeser agar tidak membocorkan letak monster
            Effects.sound(player, "spawn_" + kind.id(), at.add(player.getRandom().nextInt(17) - 8, 0,
                    player.getRandom().nextInt(17) - 8), 1.5f, 0.9f + player.getRandom().nextFloat() * .2f);
        }
        return added;
    }

    private static BlockPos chair(ServerPlayer player) {
        BlockPos origin = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-7, -2, -7), origin.offset(7, 2, 7))) {
            if (player.level().getBlockState(pos).getBlock() instanceof StairBlock
                    && player.level().getBlockState(pos.above()).isAir()) {
                return pos.immutable();
            }
        }
        return null;
    }

    /** Obor dekat pemain jatuh menjadi item, jadi tidak ada yang hilang. */
    private static boolean snuffTorch(ServerPlayer player) {
        BlockPos origin = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-12, -3, -12), origin.offset(12, 3, 12))) {
            var state = player.level().getBlockState(pos);
            if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)) {
                Block.dropResources(state, player.level(), pos);
                player.level().removeBlock(pos, false);
                return sound(player, "wind", 3);
            }
        }
        return false;
    }

    private Encounters() {
    }
}
