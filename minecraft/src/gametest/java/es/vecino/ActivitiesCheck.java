package es.vecino;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stat.ServerStatHandler;
import net.minecraft.stat.StatType;
import net.minecraft.stat.Stats;

/** Exercise the vanilla stat-to-caption mapping without touching any player. */
final class ActivitiesCheck {
    private final ServerStatHandler stats;
    private final Map<String,Integer> indices = new HashMap<>();
    private final Set<String> tested = new HashSet<>();
    private final int[] expected = new int[Activities.entries().size()];
    private int variants;

    static void run(MinecraftServer server) {
        try {
            var dir = Files.createTempDirectory("antonio-stats-");
            try {
                // This isolated handler is never registered with the server or saved.
                var stats = new ServerStatHandler(server, dir.resolve("unused.json").toFile());
                new ActivitiesCheck(stats).exercise();
            } finally {
                Files.delete(dir);
            }
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private ActivitiesCheck(ServerStatHandler stats) {
        this.stats = stats;
        var entries = Activities.entries();
        require(entries.size() == 145, "Unexpected activity count " + entries.size());
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            String id = entry.id();
            require(indices.put(id,i) == null, "Duplicate id " + id);
            require(Vecino.words.containsKey(entry.word()), "Unknown word for " + id);
            require(!entry.es().isBlank() && !entry.en().isBlank() && !entry.es().equals(entry.en()),
                    "Missing bilingual caption for " + id);
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void verify(String context) {
        int[] actual = Activities.totals(stats);
        require(actual.length == expected.length, "Activity array length changed");
        int index = Arrays.mismatch(expected, actual);
        if (index >= 0) throw new AssertionError(context + " changed " + Activities.entries().get(index).id()
                + " to " + actual[index] + ", expected " + expected[index]);
    }

    @SafeVarargs
    private <T> void check(String id, String word, int tier, boolean quiz, StatType<T> type, T... values) {
        require(indices.containsKey(id) && tested.add(id), "Unexpected or repeated test " + id);
        int index = indices.get(id);
        var entry = Activities.entries().get(index);
        require(entry.word().equals(word) && entry.tier() == tier && entry.quiz() == quiz,
                "Wrong objective, level or quiz setting for " + id);
        for (T value : values) {
            var stat = type.getOrCreateStat(value);
            String context = id + " (" + value + ")";
            // Vanilla's stat handler accepts a null player and keeps its own counts.
            if (value == Stats.CLIMB_ONE_CM || value == Stats.SWIM_ONE_CM || value == Stats.BOAT_ONE_CM
                    || value == Stats.HORSE_ONE_CM || value == Stats.MINECART_ONE_CM || value == Stats.PIG_ONE_CM
                    || value == Stats.STRIDER_ONE_CM || value == Stats.AVIATE_ONE_CM) {
                int step = value == Stats.CLIMB_ONE_CM ? 2000 : 5000;
                stats.increaseStat(null, stat, step - 1);
                verify(context + " below threshold");
                stats.increaseStat(null, stat, 1);
                expected[index]++;
                verify(context + " at threshold");
                stats.increaseStat(null, stat, step);
            } else {
                stats.increaseStat(null, stat, 1);
            }
            expected[index]++;
            verify(context);
            variants++;
        }
    }

    private void exercise() {
        verify("Empty handler");
        // Existing lessons, crafting, and ordinary movement must not double-trigger.
        stats.increaseStat(null, Stats.MINED.getOrCreateStat(Blocks.STONE), 1);
        stats.increaseStat(null, Stats.MINED.getOrCreateStat(Blocks.OAK_LOG), 1);
        stats.increaseStat(null, Stats.USED.getOrCreateStat(Items.TORCH), 1);
        stats.increaseStat(null, Stats.USED.getOrCreateStat(Items.BREAD), 1);
        stats.increaseStat(null, Stats.CUSTOM.getOrCreateStat(Stats.OPEN_CHEST), 1);
        stats.increaseStat(null, Stats.CRAFTED.getOrCreateStat(Items.STICK), 1);
        stats.increaseStat(null, Stats.CUSTOM.getOrCreateStat(Stats.WALK_ONE_CM), 10000);
        stats.increaseStat(null, Stats.CUSTOM.getOrCreateStat(Stats.SPRINT_ONE_CM), 10000);
        stats.increaseStat(null, Stats.CUSTOM.getOrCreateStat(Stats.JUMP), 100);
        verify("Other activity");

        // Pin expected bindings independently of production rule order and caption wording.
        check("mine_coal", "coal", 0, true, Stats.MINED, Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE);
        check("mine_iron", "furnace", 0, true, Stats.MINED, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE);
        check("mine_copper", "to_find", 0, false, Stats.MINED, Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE);
        check("mine_gold", "mine", 1, false, Stats.MINED, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
                Blocks.NETHER_GOLD_ORE);
        check("mine_diamond", "to_find", 0, false, Stats.MINED, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE);
        check("mine_emerald", "to_exchange", 2, false, Stats.MINED, Blocks.EMERALD_ORE,
                Blocks.DEEPSLATE_EMERALD_ORE);
        check("mine_redstone", "light", 1, false, Stats.MINED, Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE);
        check("mine_lapis", "to_see", 1, false, Stats.MINED, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE);
        check("mine_quartz", "to_build", 1, false, Stats.MINED, Blocks.NETHER_QUARTZ_ORE);
        check("mine_debris", "to_look_for", 2, false, Stats.MINED, Blocks.ANCIENT_DEBRIS);
        check("mine_dirt", "dirt", 0, true, Stats.MINED, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.COARSE_DIRT,
                Blocks.ROOTED_DIRT);
        check("mine_sand", "window", 1, false, Stats.MINED, Blocks.SAND, Blocks.RED_SAND);
        check("mine_gravel", "to_dig", 1, false, Stats.MINED, Blocks.GRAVEL);
        check("mine_clay", "to_cook", 2, false, Stats.MINED, Blocks.CLAY);
        check("mine_obsidian", "to_wait", 1, false, Stats.MINED, Blocks.OBSIDIAN);
        check("mine_deepslate", "under", 1, false, Stats.MINED, Blocks.DEEPSLATE);
        check("mine_ice", "cold", 0, false, Stats.MINED, Blocks.ICE, Blocks.PACKED_ICE, Blocks.BLUE_ICE);
        check("mine_snow", "cold", 0, false, Stats.MINED, Blocks.SNOW, Blocks.SNOW_BLOCK);
        check("mine_netherrack", "fire", 1, false, Stats.MINED, Blocks.NETHERRACK);
        check("mine_pumpkin", "to_collect", 0, false, Stats.MINED, Blocks.PUMPKIN, Blocks.CARVED_PUMPKIN);
        check("mine_melon", "to_cut", 0, false, Stats.MINED, Blocks.MELON);
        check("mine_sugar_cane", "paper", 1, true, Stats.MINED, Blocks.SUGAR_CANE);
        check("mine_bamboo", "stick", 1, true, Stats.MINED, Blocks.BAMBOO);
        check("mine_cactus", "danger", 0, false, Stats.MINED, Blocks.CACTUS);
        check("mine_web", "string", 1, true, Stats.MINED, Blocks.COBWEB);
        check("mine_spawner", "danger", 1, false, Stats.MINED, Blocks.SPAWNER);
        check("place_planks", "wood", 0, true, Stats.USED, Items.OAK_PLANKS, Items.SPRUCE_PLANKS,
                Items.BIRCH_PLANKS, Items.JUNGLE_PLANKS, Items.ACACIA_PLANKS, Items.DARK_OAK_PLANKS,
                Items.MANGROVE_PLANKS, Items.CHERRY_PLANKS);
        check("place_cobble", "stone", 0, true, Stats.USED, Items.COBBLESTONE, Items.MOSSY_COBBLESTONE);
        check("place_bricks", "house", 1, false, Stats.USED, Items.BRICKS, Items.STONE_BRICKS, Items.MUD_BRICKS);
        check("place_ladder", "ladder", 0, true, Stats.USED, Items.LADDER);
        check("place_door", "door", 0, true, Stats.USED, Items.OAK_DOOR, Items.SPRUCE_DOOR, Items.BIRCH_DOOR,
                Items.JUNGLE_DOOR, Items.ACACIA_DOOR, Items.DARK_OAK_DOOR, Items.MANGROVE_DOOR, Items.CHERRY_DOOR,
                Items.BAMBOO_DOOR, Items.IRON_DOOR);
        check("place_glass", "window", 0, true, Stats.USED, Items.GLASS, Items.GLASS_PANE);
        check("place_stairs", "to_climb", 0, false, Stats.USED, Items.OAK_STAIRS, Items.SPRUCE_STAIRS,
                Items.BIRCH_STAIRS, Items.COBBLESTONE_STAIRS, Items.STONE_STAIRS, Items.STONE_BRICK_STAIRS);
        check("place_slab", "half", 1, false, Stats.USED, Items.OAK_SLAB, Items.SPRUCE_SLAB, Items.STONE_SLAB,
                Items.COBBLESTONE_SLAB, Items.STONE_BRICK_SLAB);
        check("place_fence", "inside", 1, false, Stats.USED, Items.OAK_FENCE, Items.SPRUCE_FENCE, Items.BIRCH_FENCE,
                Items.JUNGLE_FENCE, Items.ACACIA_FENCE, Items.DARK_OAK_FENCE, Items.MANGROVE_FENCE,
                Items.CHERRY_FENCE);
        check("place_chest", "chest", 0, true, Stats.USED, Items.CHEST, Items.TRAPPED_CHEST);
        check("place_barrel", "inside", 1, false, Stats.USED, Items.BARREL);
        check("place_furnace", "furnace", 0, true, Stats.USED, Items.FURNACE);
        check("place_table", "crafting_table", 0, true, Stats.USED, Items.CRAFTING_TABLE);
        check("place_lantern", "light", 0, true, Stats.USED, Items.LANTERN, Items.SOUL_LANTERN);
        check("place_campfire", "fire", 0, false, Stats.USED, Items.CAMPFIRE, Items.SOUL_CAMPFIRE);
        check("place_bookshelf", "to_build", 1, false, Stats.USED, Items.BOOKSHELF, Items.CHISELED_BOOKSHELF);
        check("place_rail", "where", 1, false, Stats.USED, Items.RAIL, Items.POWERED_RAIL, Items.ACTIVATOR_RAIL,
                Items.DETECTOR_RAIL);
        check("place_scaffold", "above", 2, false, Stats.USED, Items.SCAFFOLDING);
        check("place_bars", "between", 2, false, Stats.USED, Items.IRON_BARS);
        check("place_flower", "to_plant", 0, false, Stats.USED, Items.DANDELION, Items.POPPY, Items.BLUE_ORCHID,
                Items.ALLIUM, Items.AZURE_BLUET, Items.OXEYE_DAISY, Items.CORNFLOWER, Items.LILY_OF_THE_VALLEY,
                Items.SUNFLOWER, Items.ROSE_BUSH);
        check("place_sapling", "tree", 0, true, Stats.USED, Items.OAK_SAPLING, Items.SPRUCE_SAPLING,
                Items.BIRCH_SAPLING, Items.JUNGLE_SAPLING, Items.ACACIA_SAPLING, Items.DARK_OAK_SAPLING,
                Items.CHERRY_SAPLING, Items.MANGROVE_PROPAGULE);
        check("place_wheat", "wheat", 0, true, Stats.USED, Items.WHEAT_SEEDS);
        check("place_beetroot", "vegetable_garden", 1, false, Stats.USED, Items.BEETROOT_SEEDS);
        check("place_melon_seeds", "to_plant", 0, false, Stats.USED, Items.MELON_SEEDS);
        check("place_pumpkin_seeds", "to_plant", 0, false, Stats.USED, Items.PUMPKIN_SEEDS);
        check("place_cocoa", "to_plant", 0, false, Stats.USED, Items.COCOA_BEANS);
        check("use_carrot", "carrot", 0, true, Stats.USED, Items.CARROT);
        check("use_potato", "potato", 0, true, Stats.USED, Items.POTATO);
        check("use_apple", "apple", 0, true, Stats.USED, Items.APPLE);
        check("use_golden_apple", "apple", 1, true, Stats.USED, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE);
        check("use_baked_potato", "potato", 0, true, Stats.USED, Items.BAKED_POTATO);
        check("use_cod", "fish", 0, true, Stats.USED, Items.COOKED_COD);
        check("use_salmon", "to_eat", 0, false, Stats.USED, Items.COOKED_SALMON, Items.SALMON);
        check("use_chicken", "to_eat", 0, false, Stats.USED, Items.COOKED_CHICKEN, Items.CHICKEN);
        check("use_steak", "hunger", 1, false, Stats.USED, Items.COOKED_BEEF);
        check("use_pork", "to_eat", 0, false, Stats.USED, Items.COOKED_PORKCHOP);
        check("use_stew", "soup", 1, true, Stats.USED, Items.MUSHROOM_STEW, Items.SUSPICIOUS_STEW);
        check("use_cookie", "another", 0, false, Stats.USED, Items.COOKIE);
        check("use_pie", "to_share", 1, false, Stats.USED, Items.PUMPKIN_PIE);
        check("use_melon", "thirst", 1, false, Stats.USED, Items.MELON_SLICE);
        check("use_milk", "milk", 0, true, Stats.USED, Items.MILK_BUCKET);
        check("use_honey", "honey_bottle", 1, true, Stats.USED, Items.HONEY_BOTTLE);
        check("use_potion", "to_drink", 0, false, Stats.USED, Items.POTION);
        check("use_bottle", "bottle", 0, true, Stats.USED, Items.GLASS_BOTTLE);
        check("use_water", "water_bucket", 0, true, Stats.USED, Items.WATER_BUCKET);
        check("use_lava", "heat", 1, false, Stats.USED, Items.LAVA_BUCKET);
        check("use_egg", "egg", 0, true, Stats.USED, Items.EGG);
        check("use_bow", "bow", 0, true, Stats.USED, Items.BOW);
        check("use_crossbow", "to_protect", 1, false, Stats.USED, Items.CROSSBOW);
        check("use_trident", "to_carry", 1, false, Stats.USED, Items.TRIDENT);
        check("use_map", "map", 1, true, Stats.USED, Items.MAP);
        check("use_spyglass", "far", 0, false, Stats.USED, Items.SPYGLASS);
        check("use_pearl", "to_go", 1, false, Stats.USED, Items.ENDER_PEARL);
        check("use_eye", "to_follow", 1, false, Stats.USED, Items.ENDER_EYE);
        check("use_rocket", "to_see", 1, false, Stats.USED, Items.FIREWORK_ROCKET);
        check("pick_iron", "iron_ingot", 0, true, Stats.PICKED_UP, Items.IRON_INGOT);
        check("pick_stick", "stick", 0, true, Stats.PICKED_UP, Items.STICK);
        check("pick_apple", "apple", 0, true, Stats.PICKED_UP, Items.APPLE);
        check("pick_egg", "egg", 0, true, Stats.PICKED_UP, Items.EGG);
        check("pick_wheat", "wheat", 0, true, Stats.PICKED_UP, Items.WHEAT);
        check("pick_carrot", "carrot", 0, true, Stats.PICKED_UP, Items.CARROT);
        check("pick_potato", "potato", 0, true, Stats.PICKED_UP, Items.POTATO);
        check("pick_arrow", "arrow", 0, true, Stats.PICKED_UP, Items.ARROW);
        check("pick_string", "string", 0, true, Stats.PICKED_UP, Items.STRING);
        check("pick_paper", "paper", 0, true, Stats.PICKED_UP, Items.PAPER);
        check("pick_leather", "to_protect", 1, false, Stats.PICKED_UP, Items.LEATHER);
        check("pick_bone", "to_give", 1, false, Stats.PICKED_UP, Items.BONE);
        check("pick_feather", "arrow", 1, true, Stats.PICKED_UP, Items.FEATHER);
        check("pick_flint", "fire", 1, true, Stats.PICKED_UP, Items.FLINT);
        check("pick_gunpowder", "danger", 1, false, Stats.PICKED_UP, Items.GUNPOWDER);
        check("pick_slime", "to_collect", 1, false, Stats.PICKED_UP, Items.SLIME_BALL);
        check("pick_pearl", "to_collect", 0, false, Stats.PICKED_UP, Items.ENDER_PEARL);
        check("kill_zombie", "danger", 0, false, Stats.KILLED, EntityType.ZOMBIE, EntityType.HUSK,
                EntityType.DROWNED);
        check("kill_skeleton", "bow", 1, true, Stats.KILLED, EntityType.SKELETON, EntityType.STRAY,
                EntityType.BOGGED);
        check("kill_creeper", "to_hear", 1, false, Stats.KILLED, EntityType.CREEPER);
        check("kill_spider", "string", 1, true, Stats.KILLED, EntityType.SPIDER, EntityType.CAVE_SPIDER);
        check("kill_enderman", "to_find", 1, false, Stats.KILLED, EntityType.ENDERMAN);
        check("kill_witch", "danger", 1, false, Stats.KILLED, EntityType.WITCH);
        check("kill_blaze", "fire", 2, false, Stats.KILLED, EntityType.BLAZE);
        check("kill_ghast", "to_hear", 2, false, Stats.KILLED, EntityType.GHAST);
        check("kill_phantom", "to_sleep", 1, false, Stats.KILLED, EntityType.PHANTOM);
        check("kill_pillager", "to_protect", 1, false, Stats.KILLED, EntityType.PILLAGER);
        check("kill_dragon", "to_return", 2, false, Stats.KILLED, EntityType.ENDER_DRAGON);
        check("sleep", "to_sleep", 0, false, Stats.CUSTOM, Stats.SLEEP_IN_BED);
        check("fish_caught", "to_cook", 0, false, Stats.CUSTOM, Stats.FISH_CAUGHT);
        check("breed", "farm", 1, false, Stats.CUSTOM, Stats.ANIMALS_BRED);
        check("villager_talk", "to_speak", 0, false, Stats.CUSTOM, Stats.TALKED_TO_VILLAGER);
        check("villager_trade", "to_exchange", 1, false, Stats.CUSTOM, Stats.TRADED_WITH_VILLAGER);
        check("eat_cake", "to_eat", 0, false, Stats.CUSTOM, Stats.EAT_CAKE_SLICE);
        check("fill_cauldron", "to_fill", 0, false, Stats.CUSTOM, Stats.FILL_CAULDRON);
        check("use_cauldron", "to_empty", 1, false, Stats.CUSTOM, Stats.USE_CAULDRON);
        check("brew", "to_drink", 1, false, Stats.CUSTOM, Stats.INTERACT_WITH_BREWINGSTAND);
        check("pot_flower", "to_plant", 0, false, Stats.CUSTOM, Stats.POT_FLOWER);
        check("open_ender", "chest", 0, true, Stats.CUSTOM, Stats.OPEN_ENDERCHEST);
        check("open_barrel", "to_open", 0, false, Stats.CUSTOM, Stats.OPEN_BARREL);
        check("open_shulker", "inside", 1, false, Stats.CUSTOM, Stats.OPEN_SHULKER_BOX);
        check("open_furnace", "furnace", 0, true, Stats.CUSTOM, Stats.INTERACT_WITH_FURNACE);
        check("open_table", "crafting_table", 0, true, Stats.CUSTOM, Stats.INTERACT_WITH_CRAFTING_TABLE);
        check("open_smoker", "to_cook", 0, false, Stats.CUSTOM, Stats.INTERACT_WITH_SMOKER);
        check("open_blast", "iron_ingot", 1, true, Stats.CUSTOM, Stats.INTERACT_WITH_BLAST_FURNACE);
        check("open_cartography", "where", 1, false, Stats.CUSTOM, Stats.INTERACT_WITH_CARTOGRAPHY_TABLE);
        check("open_loom", "to_need", 1, false, Stats.CUSTOM, Stats.INTERACT_WITH_LOOM);
        check("open_cutter", "stone", 0, true, Stats.CUSTOM, Stats.INTERACT_WITH_STONECUTTER);
        check("open_anvil", "to_repair", 1, false, Stats.CUSTOM, Stats.INTERACT_WITH_ANVIL);
        check("open_smith", "to_need", 2, false, Stats.CUSTOM, Stats.INTERACT_WITH_SMITHING_TABLE);
        check("enchant", "to_protect", 1, false, Stats.CUSTOM, Stats.ENCHANT_ITEM);
        check("bell", "to_hear", 0, false, Stats.CUSTOM, Stats.BELL_RING);
        check("record", "to_hear", 0, false, Stats.CUSTOM, Stats.PLAY_RECORD);
        check("target", "to_see", 0, false, Stats.CUSTOM, Stats.TARGET_HIT);
        check("shield_block", "shield", 0, true, Stats.CUSTOM, Stats.DAMAGE_BLOCKED_BY_SHIELD);
        check("raid_win", "village", 1, true, Stats.CUSTOM, Stats.RAID_WIN);
        check("swim", "to_swim", 0, false, Stats.CUSTOM, Stats.SWIM_ONE_CM);
        check("climb", "to_climb", 0, false, Stats.CUSTOM, Stats.CLIMB_ONE_CM);
        check("boat", "to_go", 0, false, Stats.CUSTOM, Stats.BOAT_ONE_CM);
        check("horse", "to_go", 0, false, Stats.CUSTOM, Stats.HORSE_ONE_CM);
        check("minecart", "to_go", 0, false, Stats.CUSTOM, Stats.MINECART_ONE_CM);
        check("pig", "to_carry", 1, false, Stats.CUSTOM, Stats.PIG_ONE_CM);
        check("strider", "to_cross", 1, false, Stats.CUSTOM, Stats.STRIDER_ONE_CM);
        check("glide", "far", 1, false, Stats.CUSTOM, Stats.AVIATE_ONE_CM);

        require(tested.equals(indices.keySet()), "Untested activities");
        System.out.println("Isolated vanilla statistics passed for " + tested.size()
                + " activities and " + variants + " bindings, including travel thresholds");
    }
}
