package es.vecino;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.WorldSavePath;
import static es.vecino.VecinoClient.*;

/** Exercises the production setup controls in a disposable integrated client. */
final class TutorialCheck {
    private static TutorialScreen active;
    private static int frame;

    private record LegacyLabels(UUID profile, String difficulty, String language,
                                Set<String> pins, boolean celebrations) {}

    private static void checkLegacyLabels() throws IOException {
        var dir = Files.createTempDirectory(Lessons.home, "test-labels-");
        for (String difficulty : new String[]{"gentle","steady","challenge"}) {
            for (String language : new String[]{"auto","english","spanish","both"}) {
                var id = UUID.randomUUID();
                var old = new LegacyLabels(UUID.randomUUID(), difficulty, language, Set.of("torch"), false);
                Files.writeString(dir.resolve(id + ".json"), Vecino.JSON.toJson(old));
                var migrated = Options.load(dir, id);
                var expected = difficulty.equals("gentle") && language.equals("both") ? "auto" : language;
                if (migrated.saveFailed || !expected.equals(migrated.language) ||
                        !old.profile().equals(migrated.profile) || !old.pins().equals(migrated.pins) ||
                        migrated.celebrations || !Options.load(dir, id).language.equals(expected))
                    throw new AssertionError("Legacy label migration " + difficulty + "/" + language);
                migrated.language = "both";
                migrated.save();
                var restored = Options.load(dir,id);
                if (!restored.language.equals("both") || restored.celebrations ||
                        !restored.pins.equals(old.pins()))
                    throw new AssertionError("Explicit bilingual preference lost");
            }
        }
    }

    private static void press(TutorialScreen screen, String label) {
        screen.children().stream().filter(ButtonWidget.class::isInstance).map(ButtonWidget.class::cast)
                .filter(b -> b.active && b.getMessage().getString().startsWith(label))
                .findFirst().orElseThrow().onPress();
    }

    static void accept(TutorialScreen screen) {
        if (screen != active) {
            active = screen;
            frame = 0;
        }
        // Give both pages a chance to render in the real Minecraft client.
        if (++frame < 4) return;
        if (opts.tutorialComplete || !opts.voice || opts.codex || opts.assessment || !screen.shouldPause())
            throw new AssertionError("Expected paused first visit with local voice");
        if (frame == 4 || frame == 8) {
            var game=MinecraftClient.getInstance();
            net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(game.runDirectory,
                    frame==4?"level.png":"controls.png",game.getFramebuffer(),ignored -> {});
        }
        if (frame == 4) {
            press(screen,"Beginner");
            if (!opts.difficulty.equals("gentle") || opts.speed != -3 || !opts.hints ||
                    !opts.language.equals("auto") || opts.duration < 400)
                throw new AssertionError("Beginner preset");
            var apple = new ItemStack(Items.APPLE);
            var original = Items.APPLE.getName();
            if (!apple.getName().equals(original))
                throw new AssertionError("Unseen apple translated on beginner preset");
            opts.pins.add("apple");
            if (!apple.getName().getString().contains("manzana"))
                throw new AssertionError("Apple pin did not override automatic labels");
            opts.pins.remove("apple");
            if (!apple.getName().equals(original))
                throw new AssertionError("Apple still translated after removing pin");
            press(screen,"Back");
            press(screen,"Advanced");
            if (!opts.difficulty.equals("challenge") || opts.speed != 0 || opts.hints)
                throw new AssertionError("Advanced preset");
            press(screen,"Back");
            press(screen,"Intermediate");
            return;
        }
        if (frame < 8) return;
        if (Boolean.getBoolean("vecino.scenarioCheck") && Boolean.getBoolean("vecino.voiceCheck")) {
            if (frame < 900 && Antonio.voiceStatus.equals("Testing voice..."))return;
            if (!Antonio.voiceStatus.equals("Speech rendered silently"))
                throw new AssertionError("Tutorial sample failed: " + Antonio.voiceStatus);
            System.out.println("Tutorial sample rendered with local speech");
        }
        press(screen,"Start playing");
        active = null;
        var client = MinecraftClient.getInstance();
        if (client.currentScreen != null || !opts.tutorialComplete || opts.speed != -1 ||
                !opts.difficulty.equals("steady")) throw new AssertionError("Intermediate preset");

        var settings = Lessons.home.resolve("settings");
        var save = client.getServer().getSavePath(WorldSavePath.ROOT);
        try {
            checkLegacyLabels();
            var other = Files.createTempDirectory(Lessons.home,"test-save-");
            var fresh = Options.forWorld(settings,other);
            if (fresh.saveFailed || fresh.tutorialComplete || fresh.profile.equals(opts.profile))
                throw new AssertionError("Second world reused first world progress");
            var restored = Options.forWorld(settings,save);
            if (!restored.profile.equals(opts.profile) || !restored.tutorialComplete || restored.speed != -1)
                throw new AssertionError("First world lost setup");
            System.out.println("Tutorial controls, level speeds and world isolation passed");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
