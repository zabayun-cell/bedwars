package dev.unexpected;

import dev.unexpected.entity.Apparition;
import dev.unexpected.entity.Kind;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public final class ModContent {
    public static final Map<Kind, EntityType<Apparition>> ENTITIES = new EnumMap<>(Kind.class);
    public static final Map<Kind, Item> EGGS = new EnumMap<>(Kind.class);
    public static final Map<String, SoundEvent> SOUNDS = new HashMap<>();
    public static final ResourceKey<Level> UNKNOWN = dimension("unknown");
    public static final ResourceKey<Level> HOUSE = dimension("house");
    public static final ResourceKey<Level> DREAM = dimension("dream");

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Unexpected.MOD_ID, path);
    }

    private static ResourceKey<Level> dimension(String path) {
        return ResourceKey.create(Registries.DIMENSION, id(path));
    }

    static void register() {
        for (String name : new String[]{"forest", "whisper", "footstep", "knock", "wind", "branch",
                "monster", "krampus", "jumpscare", "bloodmoon",
                "music_explore", "music_dread", "music_near", "music_event",
                "static", "water", "insects", "embers", "cold_wind", "echo"}) {
            SOUNDS.put(name, Registry.register(BuiltInRegistries.SOUND_EVENT, id(name),
                    SoundEvent.createVariableRangeEvent(id(name))));
        }
        for (Kind kind : Kind.values()) {
            ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id(kind.id()));
            EntityType<Apparition> type = EntityType.Builder
                    .<Apparition>of((t, level) -> new Apparition(t, level, kind), MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .clientTrackingRange(8)
                    .build(key);
            Registry.register(BuiltInRegistries.ENTITY_TYPE, key, type);
            FabricDefaultAttributeRegistry.register(type, Apparition.createMobAttributes()
                    .add(Attributes.MOVEMENT_SPEED, 0.3)
                    .add(Attributes.FOLLOW_RANGE, 64)
                    .add(Attributes.SCALE, kind.scale));
            ENTITIES.put(kind, type);

            String sound = "spawn_" + kind.id();
            SOUNDS.put(sound, Registry.register(BuiltInRegistries.SOUND_EVENT, id(sound),
                    SoundEvent.createVariableRangeEvent(id(sound))));
            ResourceKey<Item> egg = ResourceKey.create(Registries.ITEM, id(kind.id() + "_spawn_egg"));
            EGGS.put(kind, Registry.register(BuiltInRegistries.ITEM, egg,
                    new SpawnEggItem(new Item.Properties().spawnEgg(type).setId(egg))));
        }
        ModBlocks.register();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("main"), FabricItemGroup.builder()
                .title(Component.literal("UNEXPECTED"))
                .icon(() -> new ItemStack(EGGS.get(Kind.HEROBRINE)))
                .displayItems((parameters, output) -> {
                    ModBlocks.ITEMS.forEach(output::accept);
                    EGGS.values().forEach(output::accept);
                })
                .build());
    }

    private ModContent() {
    }
}
