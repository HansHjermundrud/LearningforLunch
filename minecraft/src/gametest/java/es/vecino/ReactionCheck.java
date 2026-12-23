package es.vecino;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotRecorder;
import static es.vecino.VecinoClient.*;

/** Staged expressions in a disposable survival world. This exercises the production
 * HUD and its real animation clock, without claiming any game event took place. */
final class ReactionCheck {
    private record Sample(String pose, int size, String event) {}
    private static final Sample[] SAMPLES = {
        new Sample("laugh", 72, "record"),
        new Sample("laugh", 120, "record"),
        new Sample("angry", 120, "kill_zombie"),
        new Sample("sad", 120, "use_cookie"),
        new Sample("panic", 72, "kill_creeper"),
        new Sample("shock", 120, "mine_diamond"),
        new Sample("cheer", 72, "craft"),
        new Sample("sleep", 120, "sleep"),
        new Sample("pout", 72, "bread"),
        new Sample("facepalm", 120, "mine_redstone"),
        new Sample("side_eye", 72, "mine_cactus"),
        new Sample("tease", 72, "respawn")
    };
    // Capture after the entrance slide, during the gesture, then the transition.
    private static final int[] TIMES_MS = {370, 650, 1120};
    private int index, frame, revision;
    private long began;
    private double scale;
    private String text;

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Personality.Line select(Sample sample) {
        // Use the real selectors, but don't assume a given pose is first in a
        // shuffled set or that every repetition merits a new reaction.
        for (int count = 0; count < 64; count++) {
            var line = switch (sample.event()) {
                case "respawn" -> Personality.respawn(count, opts.personality, teachingLevel());
                case "craft" -> new Personality.Line("cheer", "stick → palo", "");
                default -> Personality.action(sample.event(), count, opts.jokes, opts.personality, teachingLevel());
            };
            if (line != null && sample.pose().equals(line.pose())) return line;
        }
        throw new AssertionError("No " + sample.pose() + " reaction for " + sample.event());
    }

    void tick(MinecraftClient c) {
        if (lesson == null || c.player == null || c.player.age < 60 || lesson.busy || c.currentScreen != null) return;
        if (index == SAMPLES.length) {
            c.getWindow().setScaleFactor(scale);
            System.out.println("Reaction captures completed: " + index + " samples, " + index * TIMES_MS.length + " frames");
            c.world.disconnect();
            c.disconnect();
            c.scheduleStop();
            return;
        }
        var sample = SAMPLES[index];
        if (began == 0) {
            if (index == 0) {
                require(!opts.codex && !opts.quiet && !lesson.pending(), "Expected fresh offline profile");
                scale = c.getWindow().getScaleFactor();
                revision = lesson.state.rev();
                opts.left = opts.jokes = true;
                opts.hidePortrait = opts.voice = false;
                opts.personality = "playful";
            }
            opts.size = sample.size();
            // At the default 854x480 window, 2x GUI scale caps portrait width at 106.
            c.getWindow().setScaleFactor(opts.size == 120 ? 1 : scale);
            var line = select(sample);
            show(line.pose(), line.es(), line.en());
            text = caption;
            began = System.nanoTime();
            return;
        }
        require(!c.options.hudHidden && remaining > 0 && pose.equals(sample.pose()) && caption.equals(text),
                "Reaction interrupted: " + sample.pose());
        require(lesson.state.rev() == revision && lesson.calls == 0, "Reaction changed lesson");
        long ms = (System.nanoTime() - began) / 1_000_000;
        if (ms < TIMES_MS[frame]) return;
        String label = sample.pose() + "-" + opts.size + "-" + (frame + 1);
        ScreenshotRecorder.saveScreenshot(c.runDirectory, label + ".png", c.getFramebuffer(), ignored -> {});
        System.out.println("Reaction screenshot " + label + " at " + ms + " ms");
        if (++frame == TIMES_MS.length) {
            frame = 0;
            began = 0;
            index++;
        }
    }
}
