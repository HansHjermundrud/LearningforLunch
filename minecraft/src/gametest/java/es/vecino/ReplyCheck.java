package es.vecino;

import java.util.concurrent.CompletableFuture;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.stat.Stats;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;
import static es.vecino.VecinoClient.*;

/** Staged supplies in disposable survival. Use real actions and interact through J, R and Enter. */
final class ReplyCheck {
    private int phase, ticks, paused, revision, visible;
    private boolean bread;
    private CompletableFuture<Void> action;
    private CompletableFuture<Lessons.Reply> receipt;
    private boolean recovering;

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void key(int code) {
        KeyBinding.onKeyPressed(InputUtil.fromKeyCode(code, 0));
    }

    private void click(Screen card,String label){
        card.children().stream().filter(net.minecraft.client.gui.widget.ButtonWidget.class::isInstance)
                .map(net.minecraft.client.gui.widget.ButtonWidget.class::cast)
                .filter(b->b.active && b.getMessage().getString().equals(label))
                .findFirst().orElseThrow().onPress();
    }

    private void next(int step) {
        phase = step;
        ticks = visible = 0;
    }

    private void perform(MinecraftClient c) {
        var server = c.getServer();
        var id = c.player.getUuid();
        var item = bread ? Items.BREAD : Items.TORCH;
        action = server.submit(() -> {
            var player = server.getPlayerManager().getPlayer(id);
            var world = player.getServerWorld();
            var stat = Stats.USED.getOrCreateStat(item);
            int before = player.getStatHandler().getStat(stat);
            var stack = new ItemStack(item, 2);
            player.setStackInHand(Hand.MAIN_HAND, stack);
            if (item == Items.BREAD) {
                player.getHungerManager().setFoodLevel(10);
                player.setStackInHand(Hand.MAIN_HAND, stack.finishUsing(world, player));
            } else {
                var pos = player.getBlockPos().south(2);
                world.setBlockState(pos, Blocks.AIR.getDefaultState());
                world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
                var hit = new BlockHitResult(Vec3d.ofCenter(pos.down()).add(0, .5, 0), Direction.UP, pos.down(), false);
                player.interactionManager.interactBlock(player, world, stack, Hand.MAIN_HAND, hit);
                require(world.getBlockState(pos).isOf(Blocks.TORCH), "Torch placement failed");
            }
            require(player.getStatHandler().getStat(stat) == before + 1, "Missing usage stat for " + item);
        });
        next(1);
    }

    void tick(MinecraftClient c) {
        if (lesson == null || c.player == null || c.getServer() == null) return;
        String word = bread ? "bread" : "torch";
        String spanish = bread ? "pan" : "antorcha";
        require(++ticks < 800, "Reply timeout for " + word + " in phase " + phase);
        require(lesson.calls == 0, "Unexpected Codex call");
        switch (phase) {
            case 0 -> {
                if (c.player.age < 100 || lesson.busy || !c.player.isOnGround() || c.currentScreen != null) return;
                require(c.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL && !lesson.pending()
                        && !opts.codex && !opts.quiet, "Expected fresh offline survival");
                opts.budget = 0;
                opts.voice = false;
                opts.frequency = 80;
                opts.duration = 120;
                perform(c);
            }
            case 1 -> {
                if (!action.isDone()) return;
                action.join();
                if (remaining == 0) return;
                require(Antonio.canPracticeCaption() && word.equals(Antonio.captionTarget)
                        && caption.contains(spanish), "Missing R practice option for " + word);
                if (++visible < 12) return;
                ScreenshotRecorder.saveScreenshot(c.runDirectory, word + "-popup.png", c.getFramebuffer(), ignored -> {});
                paused = remaining;
                revision = lesson.state.rev();
                key(GLFW.GLFW_KEY_J);
                next(2);
            }
            case 2 -> {
                require(c.currentScreen instanceof PhraseCard, "J panel missing");
                var card = (PhraseCard)c.currentScreen;
                require(card.selectedItem().isOf(bread ? Items.BREAD : Items.TORCH), "Wrong J image for " + word);
                require(remaining == paused && revision == lesson.state.rev(), "J consumed caption time or graded");
                if(bread && ticks==10){
                    card.keyPressed(GLFW.GLFW_KEY_RIGHT,0,0);
                    require(card.selectedItem().isOf(Items.TORCH),"Expected previous torch");
                    click(card,"Remove");
                    var next=(PhraseCard)c.currentScreen;
                    require(Antonio.canUndo() && next.selectedItem().isOf(Items.BREAD),"Wrong card removed");
                    click(next,"Undo");
                    var restored=(PhraseCard)c.currentScreen;
                    require(restored.selectedItem().isOf(Items.TORCH) && !Antonio.canUndo(),"Card undo failed");
                    restored.keyPressed(GLFW.GLFW_KEY_RIGHT,0,0);
                    System.out.println("J card removal and undo passed");
                }
                if (ticks < 32) return;
                ScreenshotRecorder.saveScreenshot(c.runDirectory, word + "-card.png", c.getFramebuffer(), ignored -> {});
                card.keyPressed(GLFW.GLFW_KEY_J, 0, 0);
                require(c.currentScreen == null && Antonio.canPracticeCaption(), "J lost the open practice option");
                key(GLFW.GLFW_KEY_R);
                next(3);
            }
            case 3 -> {
                if (lesson.busy || !(c.currentScreen instanceof AnswerScreen screen)) return;
                require(lesson.pending() && word.equals(lesson.state.word()) && Antonio.question().contains(word),
                        "R opened the wrong exercise for " + word);
                if (++visible < 12) return;
                ScreenshotRecorder.saveScreenshot(c.runDirectory, word + "-question.png", c.getFramebuffer(), ignored -> {});
                screen.children().stream().filter(TextFieldWidget.class::isInstance).map(TextFieldWidget.class::cast)
                        .findFirst().orElseThrow().setText(spanish);
                require(screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0), "Enter did not submit");
                next(4);
            }
            case 4 -> {
                if (lesson.busy) return;
                require(!lesson.pending() && "pass".equals(lesson.state.result()) && !lesson.state.independent()
                        && lesson.state.progress().attempts() == (bread ? 2 : 1), "Expected one assisted pass per word");
                if (++visible == 10)
                    ScreenshotRecorder.saveScreenshot(c.runDirectory, word + "-result.png", c.getFramebuffer(), ignored -> {});
                if (remaining > 0 || visible < 12) return;
                System.out.println("J item, paused caption and R practice passed for " + word);
                if (!bread) {
                    bread = true;
                    perform(c);
                } else {
                    // Simulate a lost acknowledgement without modifying the profile.
                    // The worker records this answer, but the HUD never sees the receipt.
                    receipt=lesson.request("ask","stone","",opts.threshold);
                    next(5);
                }
            }
            case 5 -> {
                if(!receipt.isDone())return;
                lesson.state=receipt.join();
                require(lesson.pending() && lesson.state.word().equals("stone"),"Missing recovery fixture");
                receipt=lesson.request("answer","","piedra",opts.threshold);
                next(6);
            }
            case 6 -> {
                if(!receipt.isDone())return;
                require(receipt.join().progress().attempts()==3,"Fixture grade did not commit");
                // The next request has a stale revision. It must be rejected,
                // followed by a read-only sync, never another grade or question.
                Antonio.send("ask","wood","");
                next(7);
            }
            case 7 -> {
                recovering |= Antonio.syncFailed;
                if(lesson.busy)return;
                require(recovering && !Antonio.syncFailed && !lesson.pending(),"Failed to reconcile stale HUD");
                require(lesson.state.rev()==receipt.join().rev() && lesson.state.progress().attempts()==3,
                        "A lost acknowledgement changed the saved grade");
                System.out.println("Recovered lost receipt exactly once with no resubmission");
                Antonio.practiceNow("wood");
                next(8);
            }
            case 8 -> {
                if(lesson.busy || !(c.currentScreen instanceof AnswerScreen screen))return;
                require(lesson.pending() && lesson.state.word().equals("wood"),"Expected a new wood question");
                revision=lesson.state.rev();
                click(screen,"I don't know");
                click(screen,"Keep trying");
                require(lesson.pending() && !lesson.busy && lesson.state.rev()==revision,"Cancel recorded a grade");
                click(screen,"I don't know");
                next(9);
            }
            case 9 -> {
                if(ticks<12)return;
                ScreenshotRecorder.saveScreenshot(c.runDirectory,"show-answer.png",c.getFramebuffer(),ignored -> {});
                click(c.currentScreen,"Show answer");
                next(10);
            }
            case 10 -> {
                if(lesson.busy)return;
                require(!lesson.pending() && c.currentScreen==null && lesson.state.progress().attempts()==4 &&
                        "unknown".equals(lesson.state.result()) && caption.contains("madera"),"Failed to show answer");
                System.out.println("Confirmed show-answer action closed the question without a model call");
                c.world.disconnect();
                c.disconnect();
                c.scheduleStop();
            }
        }
    }
}
