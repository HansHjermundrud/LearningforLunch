package es.vecino;

import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.Registries;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.VillagerProfession;

public final class VanillaTest implements FabricGameTest {
    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void vanillaCrafting(TestContext test) {
        var world = test.getWorld();
        for (var registry : List.of(Registries.BLOCK, Registries.ITEM, Registries.ENTITY_TYPE))
            test.assertTrue(registry.getIds().stream().noneMatch(id -> id.getNamespace().equals("vecino")),
                    "Tutor must not add registry entries");
        var manager = world.getRecipeManager();
        test.assertTrue(manager.keys().noneMatch(id -> id.getNamespace().equals("vecino")), "Unexpected recipe");
        var grid = CraftingRecipeInput.create(1, 1, List.of(new ItemStack(Items.OAK_LOG)));
        var recipe = manager.getFirstMatch(RecipeType.CRAFTING, grid, world).orElseThrow();
        var output = recipe.value().craft(grid, world.getRegistryManager());
        test.assertTrue(output.isOf(Items.OAK_PLANKS) && output.getCount() == 4, "Expected four vanilla planks");
        test.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void vanillaTrading(TestContext test) {
        var bell = new BlockPos(2, 2, 2);
        test.setBlockState(bell.down(), Blocks.STONE);
        test.setBlockState(bell, Blocks.BELL);
        var villager = test.spawnMob(EntityType.VILLAGER, 1, 2, 1);
        villager.setVillagerData(villager.getVillagerData().withProfession(VillagerProfession.FARMER));
        test.assertTrue(!villager.getOffers().isEmpty(), "Vanilla farmer has no trades");
        test.waitAndRun(30, () -> {
            test.assertTrue(!villager.hasCustomName() && villager.getCommandTags().isEmpty(),
                    "Unexpected change to vanilla farmer");
            test.assertTrue(villager.getOffers().stream().allMatch(offer ->
                    Registries.ITEM.getId(offer.getSellItem().getItem()).getNamespace().equals("minecraft")),
                    "Unexpected trade output");
            test.complete();
        });
    }
}
