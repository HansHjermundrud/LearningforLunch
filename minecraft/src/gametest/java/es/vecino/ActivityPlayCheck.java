package es.vecino;

import java.util.concurrent.CompletableFuture;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.stat.Stats;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import static es.vecino.VecinoClient.*;

/**
 * Disposable survival fixture. Stage a work area, held items and hunger. Every
 * counter comes from a vanilla block break or interaction, never a stat write.
 * Shorten pacing in memory to exercise several topics in one minute.
 */
final class ActivityPlayCheck {
    private static final int PERIOD = 80, DISPLAY = 120;
    private static final String[] TOPICS = {
            "mine_copper", "mine_pumpkin", "place_stairs", "place_melon_seeds", "eat_cake", "place_planks"
    };
    private int age, topic = -1, shown, revision;
    private boolean started, stagedNext;
    private CompletableFuture<Void> action;

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    void setup(TutorialScreen screen) {
        for (String label : new String[]{"Beginner", "Start playing"}) {
            screen.children().stream().filter(ButtonWidget.class::isInstance).map(ButtonWidget.class::cast)
                    .filter(b -> b.active && b.getMessage().getString().startsWith(label))
                    .findFirst().orElseThrow().onPress();
        }
    }

    private static void mine(ServerPlayerEntity player, BlockPos pos, Block block) {
        var stat = Stats.MINED.getOrCreateStat(block);
        int before = player.getStatHandler().getStat(stat);
        player.getServerWorld().setBlockState(pos, block.getDefaultState());
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        require(player.interactionManager.tryBreakBlock(pos)
                && player.getStatHandler().getStat(stat) == before + 1, "Mining failed for " + block);
    }

    private static void use(ServerPlayerEntity player, BlockPos pos, Item item, Block expected) {
        var world = player.getServerWorld();
        boolean cake = item == Items.AIR;
        var stack = cake ? ItemStack.EMPTY : new ItemStack(item, 2);
        world.setBlockState(pos, Blocks.AIR.getDefaultState());
        world.setBlockState(pos.down(), (item == Items.MELON_SEEDS ? Blocks.FARMLAND : Blocks.STONE).getDefaultState());
        if (cake) {
            world.setBlockState(pos, Blocks.CAKE.getDefaultState());
            player.getHungerManager().setFoodLevel(10);
        }
        player.setStackInHand(Hand.MAIN_HAND, stack);
        var stat = cake ? Stats.CUSTOM.getOrCreateStat(Stats.EAT_CAKE_SLICE) : Stats.USED.getOrCreateStat(item);
        int before = player.getStatHandler().getStat(stat);
        var base = cake ? pos : pos.down();
        var hit = new BlockHitResult(Vec3d.ofCenter(base).add(0, 0.5, 0), Direction.UP, base, false);
        var result = player.interactionManager.interactBlock(player, world, stack, Hand.MAIN_HAND, hit);
        require(result.isAccepted() && world.getBlockState(pos).isOf(expected)
                && player.getStatHandler().getStat(stat) == before + 1, "Interaction failed for " + expected);
    }

    private void perform(MinecraftClient c, String id) {
        var server = c.getServer();
        var uuid = c.player.getUuid();
        action = server.submit(() -> {
            if(id.equals("mine_emerald"))ActivitiesCheck.run(server);
            var p = server.getPlayerManager().getPlayer(uuid);
            var pos = p.getBlockPos().south(2);
            switch (id) {
                case "mine_emerald" -> mine(p, pos, Blocks.EMERALD_ORE);
                case "mine_copper" -> mine(p, pos, Blocks.COPPER_ORE);
                case "mine_pumpkin" -> mine(p, pos, Blocks.PUMPKIN);
                case "place_stairs" -> use(p, pos, Items.OAK_STAIRS, Blocks.OAK_STAIRS);
                case "place_melon_seeds" -> use(p, pos, Items.MELON_SEEDS, Blocks.MELON_STEM);
                case "eat_cake" -> use(p, pos, Items.AIR, Blocks.CAKE);
                case "place_planks" -> use(p, pos, Items.BIRCH_PLANKS, Blocks.BIRCH_PLANKS);
                default -> throw new AssertionError(id);
            }
            System.out.println("Vanilla action confirmed: " + id);
        });
    }

    void tick(MinecraftClient c) {
        if (lesson == null || c.player == null || c.getServer() == null) return;
        if (!started) {
            if (c.player.age < 100 || lesson.busy || !c.player.isOnGround() || c.currentScreen != null) return;
            require(c.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL && beginner()
                    && !opts.codex && !opts.quiet, "Expected fresh offline Beginner survival");
            opts.voice = false;
            opts.frequency = PERIOD;
            opts.duration = DISPLAY;
            revision = lesson.state.rev();
            started = true;
            perform(c, "mine_emerald");
            return;
        }
        age++;
        require(age < 1800, "Activity timeout at " + topic);
        require(lesson.calls == 0 && lesson.state.rev() == revision && !lesson.pending(), "Unexpected grading");
        if (action.isDone()) action.join();
        if (topic < 0) {
            require(remaining == 0, "Advanced emerald phrase leaked to Beginner");
            if (age < 60 || !action.isDone()) return;
            perform(c, TOPICS[++topic]);
            return;
        }
        String id = TOPICS[topic];
        if (shown == 0) {
            if (remaining == 0) return;
            require(action.isDone() && remaining == DISPLAY, "Unexpected caption timing for " + id);
            shown = age;
        }
        int elapsed = age - shown;
        if (elapsed < DISPLAY) {
            var entry = Activities.entries().stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
            require(remaining == DISPLAY - elapsed && caption.contains(entry.es()) && caption.contains(entry.en()),
                    "Bilingual caption interrupted or mismatched for " + id + " at " + elapsed + ": " + caption);
            if (elapsed == 15)
                ScreenshotRecorder.saveScreenshot(c.runDirectory, id + ".png", c.getFramebuffer(), ignored -> {});
            // The normal cooldown has passed, but the player is still reading.
            if (elapsed == PERIOD + 5 && topic == 0) perform(c, id);
            if (elapsed == PERIOD + 5 && topic == 1) {
                perform(c, TOPICS[topic + 1]);
                stagedNext = true;
            }
            return;
        }
        if (!stagedNext) {
            require(remaining == 0, "Repeated activity produced a duplicate caption: " + caption);
            if (elapsed < DISPLAY + 25 || !action.isDone()) return;
        }
        System.out.println("Full bilingual reading window verified: " + id);
        if (++topic == TOPICS.length) {
            System.out.println("Activity playthrough passed with Beginner filtering, deduplication and queued building");
            c.world.disconnect();
            c.disconnect();
            c.scheduleStop();
            return;
        }
        if (stagedNext) {
            // One queued caption may begin on the very tick the earlier line expires.
            require(remaining == DISPLAY && caption.contains("Now we can go up."), "Queued stairs missing");
            shown = age;
        } else {
            shown = 0;
            perform(c, TOPICS[topic]);
        }
        stagedNext = false;
    }
}
