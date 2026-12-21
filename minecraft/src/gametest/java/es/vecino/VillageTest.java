package es.vecino;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/** Runs only on a disposable GameTest server. Exercise the production methods
 * behind the singleplayer guard, without simulating a client connection. */
public final class VillageTest implements FabricGameTest {
    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void craftVillageProducts(TestContext test) {
        var world = test.getWorld();
        var recipes = Map.of(
                "abanico", List.of(Items.PAPER, Items.STICK, Items.RED_DYE),
                "azulejo", List.of(Items.TERRACOTTA, Items.BLUE_DYE, Items.WHITE_DYE),
                "bocadillo", List.of(Items.BREAD, Items.COOKED_PORKCHOP),
                "churros", List.of(Items.WHEAT, Items.COCOA_BEANS, Items.SUGAR),
                "croquetas", List.of(Items.EGG, Items.WHEAT, Items.COOKED_CHICKEN),
                "guitarra", List.of(Items.STICK, Items.STRING, Items.STRING, Items.OAK_PLANKS),
                "paella", List.of(Items.WHEAT, Items.COOKED_COD, Items.COOKED_CHICKEN, Items.YELLOW_DYE),
                "tomate", List.of(Items.BREAD, Items.BEETROOT),
                "tortilla", List.of(Items.EGG, Items.BAKED_POTATO));
        recipes.forEach((id, ingredients) -> {
            var slots = new java.util.ArrayList<ItemStack>();
            for (var item : ingredients) slots.add(new ItemStack(item));
            while (slots.size() < 4) slots.add(ItemStack.EMPTY);
            var grid = CraftingRecipeInput.create(2, 2, slots);
            var entry = world.getRecipeManager().getFirstMatch(RecipeType.CRAFTING, grid, world)
                    .orElseThrow(() -> new IllegalStateException("Missing recipe for " + id));
            var output = entry.value().craft(grid, world.getRegistryManager());
            int count = switch (id) {
                case "churros", "croquetas", "paella" -> 2;
                case "azulejo" -> 4;
                default -> 1;
            };
            test.assertTrue(output.isOf(Registries.ITEM.get(Vecino.id(id))) && output.getCount() == count,
                    "Unexpected crafting output for " + id);
        });
        test.complete();
    }

    private static VillagerEntity find(List<VillagerEntity> actors, String id) {
        return actors.stream().filter(actor -> actor.getCommandTags().contains("vecino." + id))
                .findFirst().orElseThrow(() -> new IllegalStateException("Missing " + id));
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void torchReceipt(TestContext test) throws IOException {
        var world = test.getWorld();
        var server = world.getServer();
        var ledger = server.getSavePath(WorldSavePath.ROOT).resolve("vecino-v1.json");
        test.assertTrue(!server.isSingleplayer() && !Files.exists(ledger),
                "Use a fresh disposable GameTest world");
        var bell = test.getAbsolutePos(new BlockPos(4, 3, 4));
        for (var pos : BlockPos.iterate(bell.add(-3, -1, -3), bell.add(3, -1, 3))) {
            world.setBlockState(pos, Blocks.STONE.getDefaultState());
        }
        world.setBlockState(bell, Blocks.BELL.getDefaultState());
        var lantern = bell.add(-2, 0, 0);
        world.setBlockState(lantern, Blocks.LANTERN.getDefaultState());
        new Village(server).populate(world, lantern, true);
        new Village(server).populate(world, lantern, true);
        var miners = world.getEntitiesByClass(VillagerEntity.class, new Box(lantern).expand(4),
                actor -> actor.getCommandTags().stream().anyMatch(t -> t.startsWith("vecino.")));
        test.assertTrue(miners.size() == 1, "Lantern must invite just one miner, even after retry");
        var mineId = find(miners, "mine_ines_01").getUuid();
        new Village(server).invite(world, bell);
        new Village(server).invite(world, bell);
        var actors = world.getEntitiesByClass(VillagerEntity.class, new Box(bell).expand(10),
                actor -> actor.getCommandTags().stream().anyMatch(t -> t.startsWith("vecino.")));
        test.assertTrue(actors.size() == Vecino.cast.size(), "Duplicate or missing residents");
        var offered = new HashSet<String>();
        for (String key : Vecino.cast.keySet()) {
            var trader = find(actors, key);
            boolean hasLocalOffer = false;
            for (var offer : trader.getOffers()) {
                var output = offer.getSellItem();
                var id = Registries.ITEM.getId(output.getItem());
                if (!id.getNamespace().equals("vecino")) continue;
                hasLocalOffer = true;
                test.assertTrue(!output.isEmpty() && output.getCount() == 1, "Invalid offer: " + id);
                var payment = offer.getOriginalFirstBuyItem().copy();
                test.assertTrue(payment.isOf(Items.EMERALD)
                        && payment.getCount() == (id.getPath().equals("guitarra") ? 3 : 1)
                        && offer.depleteBuyItems(payment, ItemStack.EMPTY) && payment.isEmpty(),
                        "Unexpected trade cost for " + id);
                offered.add(id.toString());
            }
            test.assertTrue(hasLocalOffer, "Missing local offer for " + key);
        }
        var expected = new HashSet<>(Vecino.items.keySet());
        expected.removeIf(id -> !id.startsWith("vecino:"));
        test.assertTrue(offered.equals(expected), "Expected all local products, got " + offered);
        var miner = find(actors, "mine_ines_01");
        test.assertTrue(miner.getUuid().equals(mineId), "Bell replaced the miner from the lantern");
        var ines = Vecino.cast.get("mine_ines_01");
        var player = test.createMockCreativeServerPlayerInWorld();
        var profile = UUID.randomUUID();
        player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        var empty = new Village(server).visit(player, profile, miner, ines, "give");
        test.assertTrue(!empty.helped() && empty.reputation() == 0, "Empty hand paid");
        var named = new ItemStack(Items.TORCH, 3);
        named.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Keepsake"));
        player.setStackInHand(Hand.MAIN_HAND, named);
        var protectedItem = new Village(server).visit(player, profile, miner, ines, "give");
        test.assertTrue(!protectedItem.helped() && named.getCount() == 3, "Named stack consumed");
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.TORCH, 3));
        new Village(server).visit(player, profile, miner, ines, "talk");
        test.assertTrue(player.getMainHandStack().getCount() == 3, "Talking deducted items");
        for (int i = 0; i < 1024; i++) player.addCommandTag("test." + i);
        var full = new Village(server).visit(player, profile, miner, ines, "give");
        test.assertTrue(!full.helped() && player.getMainHandStack().getCount() == 3,
                "Could not save tag but deducted an item");
        player.getCommandTags().removeIf(s -> s.startsWith("test."));
        var paid = new Village(server).visit(player, profile, miner, ines, "give");
        test.assertTrue(paid.helped() && paid.reputation() == 1
                && player.getMainHandStack().getCount() == 2, "Expected exactly one transfer");

        // Reload inventory and command tags from actual Minecraft player NBT.
        NbtCompound saved = player.writeNbt(new NbtCompound());
        player.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
        player.getCommandTags().clear();
        player.readNbt(saved);
        var retry = new Village(server).visit(player, profile, miner, ines, "give");
        test.assertTrue(retry.helped() && retry.reputation() == 1
                && player.getMainHandStack().getCount() == 2, "Retry changed the receipt");
        // Simulate interruption after player data persisted but before ledger finalization.
        var journal = JsonParser.parseString(Files.readString(ledger)).getAsJsonObject();
        journal.getAsJsonObject("receipts").addProperty(profile + "/" + ines.id(), "reserved");
        Files.writeString(ledger, journal.toString());
        var reconciled = new Village(server).visit(player, profile, miner, ines, "give");
        test.assertTrue(reconciled.helped() && reconciled.reputation() == 1
                && player.getMainHandStack().getCount() == 2, "Reservation recovery charged twice");
        var other = new Village(server).visit(player, UUID.randomUUID(), miner, ines, "talk");
        test.assertTrue(!other.helped() && other.reputation() == 0, "Profile leaked");
        player.getCommandTags().clear();
        var uncertain = new Village(server).visit(player, profile, miner, ines, "give");
        test.assertTrue(!uncertain.helped() && !uncertain.message().isEmpty()
                && player.getMainHandStack().getCount() == 2, "Missing receipt caused second charge");

        var baker = find(actors, "baker");
        var vera = Vecino.cast.get("baker");
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.APPLE, 2));
        var shortStack = new Village(server).visit(player, profile, baker, vera, "give");
        test.assertTrue(!shortStack.helped() && player.getMainHandStack().getCount() == 2,
                "Insufficient stack consumed");
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.APPLE, 3));
        var exact = new Village(server).visit(player, profile, baker, vera, "give");
        test.assertTrue(exact.helped() && player.getMainHandStack().isEmpty(),
                "Exact payment did not empty hand");
        test.complete();
    }
}
