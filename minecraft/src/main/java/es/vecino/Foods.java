package es.vecino;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public final class Foods {
    private static Identifier id(String name) {
        return Identifier.of("vecino", name);
    }

    public static void register() {
        meal("tortilla", 7);
        meal("tomate", 6);
        meal("bocadillo", 9);
        meal("croquetas", 5);
        meal("paella", 9);
        meal("churros", 5);

        Block tile = Registry.register(Registries.BLOCK, id("azulejo"),
                new Block(AbstractBlock.Settings.copy(Blocks.BLUE_TERRACOTTA)));
        Item tileItem = Registry.register(Registries.ITEM, id("azulejo"), new BlockItem(tile, new Item.Settings()));
        Item fan = Registry.register(Registries.ITEM, id("abanico"), new Instrument(false));
        Item guitar = Registry.register(Registries.ITEM, id("guitarra"), new Instrument(true));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.BUILDING_BLOCKS).register(entries -> entries.add(tileItem));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> {
            entries.add(fan);
            entries.add(guitar);
        });
    }

    private static void meal(String name, int nutrition) {
        FoodComponent meal = new FoodComponent.Builder().nutrition(nutrition).saturationModifier(0.65F).build();
        Item item = Registry.register(Registries.ITEM, id(name), new Item(new Item.Settings().food(meal)));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.FOOD_AND_DRINK).register(entries -> entries.add(item));
    }

    private static final class Instrument extends Item {
        private final boolean guitar;

        Instrument(boolean guitar) {
            super(new Item.Settings().maxCount(1));
            this.guitar = guitar;
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            if (!world.isClient) {
                float pitch = guitar ? (float)Math.pow(2, Math.round(-user.getPitch() / 8F) / 12F) : 1.4F;
                world.playSound(null, user.getBlockPos(),
                        guitar ? SoundEvents.BLOCK_NOTE_BLOCK_GUITAR.value() : SoundEvents.ENTITY_BAT_TAKEOFF,
                        SoundCategory.PLAYERS, 0.65F, pitch);
                user.getItemCooldownManager().set(this, guitar ? 3 : 8);
            }
            return TypedActionResult.success(user.getStackInHand(hand), world.isClient);
        }
    }
}
