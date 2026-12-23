package es.vecino;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import static es.vecino.VecinoClient.*;

/** Offline Beginner playthrough in the same natural world as NaturalCheck. */
final class PlayerCheck {
    private int phase, ticks, tutorialTicks, speech, beforeFeedback;
    private long submitted, appeared;
    private Vec3d start;
    private double distance;

    private static void require(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }

    private static void press(Screen screen, String label) {
        screen.children().stream().filter(ButtonWidget.class::isInstance).map(ButtonWidget.class::cast)
                .filter(b -> b.active && b.getMessage().getString().startsWith(label))
                .findFirst().orElseThrow(() -> new AssertionError("Missing button " + label)).onPress();
    }

    private static void capture(MinecraftClient c, String label) {
        ScreenshotRecorder.saveScreenshot(c.runDirectory, "player-" + label + ".png", c.getFramebuffer(), ignored -> {});
    }

    private static void key(int code) {
        KeyBinding.onKeyPressed(InputUtil.fromKeyCode(code, 0));
    }

    private void next() {
        System.out.println("Player completed phase " + phase++ + " in " + ticks + " ticks");
        ticks = 0;
    }

    private boolean rendered() {
        if (Antonio.speechId <= speech || Antonio.voiceStatus.equals("Testing voice...")) return false;
        require(Antonio.voiceStatus.equals("Speech rendered silently"), "Speech failed: " + Antonio.voiceStatus);
        speech = Antonio.speechId;
        return true;
    }

    void setup(TutorialScreen screen) {
        require(++tutorialTicks < 900, "No tutorial voice");
        if (tutorialTicks == 8) press(screen, "Beginner");
        if (tutorialTicks > 20 && rendered()) {
            capture(MinecraftClient.getInstance(), "beginner");
            press(screen, "Start playing");
        }
    }

    void walk(MinecraftClient c) {
        start = c.player.getPos();
        c.options.backKey.setPressed(true);
    }

    void tick(MinecraftClient c) {
        require(++ticks < 900, "Player timeout phase " + phase + " voice " + Antonio.voiceStatus);
        require(lesson.calls == 0 && !opts.codex && !opts.assessment, "Unexpected model access");
        switch (phase) {
            case 0 -> {
                distance = Math.max(distance, start.distanceTo(c.player.getPos()));
                // Walk away and sprint back several times so the player stays near the tree.
                c.options.backKey.setPressed(ticks < 100 && ticks % 20 < 12);
                c.options.forwardKey.setPressed(ticks < 100 && ticks % 20 >= 12);
                c.options.sprintKey.setPressed(ticks < 100 && ticks % 20 >= 12);
                if (remaining == 0 && ticks < 20) return;
                require(remaining > 0 && caption.contains("He cortado madera") && caption.contains("I chopped wood"),
                        "Lost tree caption during movement: " + caption);
                if (ticks == 20) capture(c, "harvest");
                if (ticks < 100 || !rendered()) return;
                require(distance > 0.25, "Did not move while harvesting");
                System.out.printf("Walked %.2f blocks during harvest%n", distance);
                key(GLFW.GLFW_KEY_V);
                next();
            }
            case 1 -> {
                if (!rendered()) return;
                key(GLFW.GLFW_KEY_J);
                next();
            }
            case 2 -> {
                if (ticks < 24) return;
                require(c.currentScreen instanceof PhraseCard, "Phrase panel missing");
                capture(c, "replay");
                press(c.currentScreen, "Replay last");
                next();
            }
            case 3 -> {
                if (!rendered()) return;
                press(c.currentScreen, "Practice now");
                next();
            }
            case 4 -> {
                if (!(c.currentScreen instanceof AnswerScreen screen) || lesson.busy || !rendered()) return;
                require(lesson.state.word().equals("wood"), "Wrong exercise");
                screen.children().stream().filter(TextFieldWidget.class::isInstance).map(TextFieldWidget.class::cast)
                        .findFirst().orElseThrow().setText("madera");
                next();
            }
            case 5 -> {
                if (ticks < 10) return;
                capture(c, "answer");
                submitted = System.nanoTime();
                press(c.currentScreen, "Answer");
                next();
            }
            case 6 -> {
                if (lesson.busy || lesson.pending()) return;
                require("pass".equals(lesson.state.result()) && c.currentScreen == null, "Answer failed");
                require(caption.contains("Nos falta madera.") && caption.contains("We're short of wood."),
                        "Missing bilingual example: " + caption);
                appeared = System.nanoTime();
                beforeFeedback = remaining;
                require(beforeFeedback >= 390, "Feedback reading time too short");
                next();
            }
            case 7 -> {
                if (ticks == 12) capture(c, "feedback");
                if (remaining > 0) return;
                require(ticks >= beforeFeedback && rendered(), "Truncated feedback or missing audio");
                System.out.printf("Feedback arrived after %.2fs and lasted %.2fs (%d ticks)%n",
                        (appeared - submitted) * 1e-9, (System.nanoTime() - appeared) * 1e-9, ticks);
                key(GLFW.GLFW_KEY_V);
                next();
            }
            case 8 -> {
                if (!rendered()) return;
                System.out.println("Beginner player check passed, including replay after expiration");
                c.world.disconnect();
                c.disconnect();
                c.scheduleStop();
            }
        }
    }
}
