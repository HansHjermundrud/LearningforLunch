package es.vecino;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;
import static es.vecino.VecinoClient.*;

/** Stage an existing caption and an iron pickaxe. Vanilla owns advancement completion. */
final class CelebrationCheck {
    private int age, shown, revision, previousDuration;
    private String previous;
    private CompletableFuture<Void> fixture;
    private CompletableFuture<Boolean> completed;

    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    void tick(MinecraftClient c) {
        if (lesson == null || c.player == null || c.getServer() == null) return;
        var server = c.getServer();
        var id = c.player.getUuid();
        if (fixture == null) {
            if (c.player.age < 100 || lesson.busy || !c.player.isOnGround() || c.currentScreen != null) return;
            require(c.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL && !lesson.pending()
                    && !opts.codex && !opts.quiet && opts.celebrations, "Expected fresh offline survival");
            revision = lesson.state.rev();
            show("talk", "Un momento.", "One moment.");
            previous = caption;
            previousDuration = remaining;
            fixture = server.submit(() -> {
                var player = server.getPlayerManager().getPlayer(id);
                var entry = server.getAdvancementLoader().get(Identifier.ofVanilla("story/iron_tools"));
                require(entry != null && !player.getAdvancementTracker().getProgress(entry).isDone(),
                        "Expected a new iron pickaxe advancement");
                player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            });
            return;
        }
        age++;
        require(age < previousDuration + 500, "Advancement timeout at " + pose + " / " + remaining);
        require(lesson.state.rev() == revision && lesson.calls == 0 && !lesson.pending(), "Unexpected lesson changes");
        require(c.currentScreen == null, "Celebration blocked gameplay");
        if (fixture.isDone()) fixture.join();
        if (age < previousDuration) {
            require(previous.equals(caption) && remaining == previousDuration - age,
                    "Award interrupted the current caption");
            return;
        }
        if (shown == 0) {
            if (remaining == 0) return;
            require(pose.equals("celebrate") && caption.contains("pico de hierro")
                    && caption.contains("iron pickaxe"), "Expected bilingual iron award: " + caption);
            shown = age;
            if(Boolean.getBoolean("vecino.voiceCheck")){
                require(TutorMusic.adjust(SoundCategory.MUSIC,1f)==.2f &&
                        TutorMusic.adjust(SoundCategory.RECORDS,.5f)==.1f &&
                        TutorMusic.adjust(SoundCategory.HOSTILE,.8f)==.8f,"Unexpected game mix");
            }
            completed = server.submit(() -> server.getPlayerManager().getPlayer(id).getAdvancementTracker()
                    .getProgress(server.getAdvancementLoader().get(Identifier.ofVanilla("story/iron_tools"))).isDone());
            return;
        }
        int elapsed = age - shown;
        if (elapsed <= 60) {
            require(remaining > 0 && pose.equals("celebrate"), "Award vanished early");
            if (elapsed == 20 || elapsed == 48)
                ScreenshotRecorder.saveScreenshot(c.runDirectory, "celebration-" + elapsed + ".png",
                        c.getFramebuffer(), ignored -> {});
            if (elapsed == 60) KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_H, 0));
            return;
        }
        require(remaining == 0, "Dismiss failed or duplicate celebration");
        if (elapsed < 200 || !completed.isDone()) return;
        require(completed.join(), "Vanilla advancement missing");
        if(Boolean.getBoolean("vecino.voiceCheck")){
            require(TutorMusic.adjust(SoundCategory.MUSIC,1f)==1f &&
                    TutorMusic.adjust(SoundCategory.RECORDS,.5f)==.5f, "Music stayed quiet");
            System.out.println("Music and jukebox gain reduced during narration and restored");
        }
        System.out.println("Vanilla iron pickaxe award, uninterrupted reading, bilingual celebration and H passed");
        c.world.disconnect();
        c.disconnect();
        c.scheduleStop();
    }
}
