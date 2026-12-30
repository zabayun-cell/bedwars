package dev.unexpected;

import dev.unexpected.data.Journal;
import dev.unexpected.world.Radio;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public final class ModBlocks {
    public static final List<Item> ITEMS = new ArrayList<>();
    public static Block HAUNTED_DOOR;

    static void register() {
        for (String name : new String[]{"rotten_planks", "old_bricks", "blood_moss", "ash_block", "lab_tile",
                "rusted_metal"}) {
            block(name, p -> new Block(p.strength(2f, 3f)));
        }
        HAUNTED_DOOR = block("haunted_door", p -> new DoorBlock(BlockSetType.DARK_OAK, p.strength(3f).noOcclusion()) {
        });
        item("radio", ServerUse.of(Radio::tune));
        item("encounter_journal", ServerUse.of(Journal::show));
    }

    private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, ModContent.id(name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, key,
                factory.apply(BlockBehaviour.Properties.of().setId(key)));
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, ModContent.id(name));
        ITEMS.add(Registry.register(BuiltInRegistries.ITEM, itemKey,
                new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix())));
        return block;
    }

    private static void item(String name, Function<Item.Properties, Item> factory) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, ModContent.id(name));
        ITEMS.add(Registry.register(BuiltInRegistries.ITEM, key,
                factory.apply(new Item.Properties().setId(key).stacksTo(1))));
    }

    /** Item yang menjalankan aksi di server saat diklik kanan. */
    private static final class ServerUse extends Item {
        private final Consumer<ServerPlayer> action;

        private ServerUse(Properties properties, Consumer<ServerPlayer> action) {
            super(properties);
            this.action = action;
        }

        static Function<Properties, Item> of(Consumer<ServerPlayer> action) {
            return p -> new ServerUse(p, action);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer serverPlayer) {
                action.accept(serverPlayer);
                serverPlayer.getCooldowns().addCooldown(serverPlayer.getItemInHand(hand), 100);
            }
            return InteractionResult.SUCCESS;
        }
    }

    private ModBlocks() {
    }
}
