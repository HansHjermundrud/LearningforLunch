package es.vecino;

import java.io.IOException;
import java.nio.file.Files;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import static es.vecino.VecinoClient.*;

/** Two fresh JVMs over successive copies of the disposable survival fixture. */
final class RestartCheck {
    private final boolean afterHint = Boolean.getBoolean("vecino.afterHint");
    private int step, revision;
    private String pending;

    void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (step != 1) throw new AssertionError("Unexpected join");
            try {
                var settings = Files.createDirectories(Lessons.home.resolve("settings"));
                Files.copy(client.runDirectory.toPath().resolve("previous.json"),
                        settings.resolve(client.player.getUuid() + ".json"));
            } catch (IOException error) {
                throw new AssertionError("Cannot bind disposable settings", error);
            }
            step++;
        });
    }

    void tick(MinecraftClient c) {
        if (step == 0 && c.currentScreen instanceof TitleScreen) {
            step++;
            c.createIntegratedServerLoader().start("Restart", () -> {
                throw new AssertionError("Restart world failed to load");
            });
            return;
        }
        if (step < 2 || lesson == null || lesson.busy || c.player == null || c.player.age < 60) return;
        var reply = lesson.state;
        switch (step) {
            case 2 -> {
                if (c.currentScreen != null) return;
                if (!opts.codex || !opts.assessment || !lesson.pending() || !"wood".equals(reply.word())
                        || !"request".equals(reply.mode()) || lesson.level("wood") != 1)
                    throw new AssertionError("Lost wood evidence or pending request");
                pending = reply.pending();
                revision = reply.rev();
                System.out.println("Restored wood level 1 and request: " + reply.question());
                KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_R, 0));
                step++;
            }
            case 3 -> {
                if (!(c.currentScreen instanceof AnswerScreen screen)) return;
                if (afterHint) {
                    var input = screen.children().stream().filter(TextFieldWidget.class::isInstance)
                            .map(TextFieldWidget.class::cast).findFirst().orElseThrow();
                    input.setText("¿Me das un poco de madera, por favor?");
                    if (!screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0))
                        throw new AssertionError("Submit failed");
                } else {
                    screen.children().stream().filter(ButtonWidget.class::isInstance)
                            .map(ButtonWidget.class::cast).filter(b -> b.getMessage().getString().equals("Hint"))
                            .findFirst().orElseThrow().onPress();
                }
                step++;
            }
            case 4 -> {
                if (reply.rev() <= revision) throw new AssertionError("No durable update");
                if (afterHint) {
                    if (lesson.pending() || !reply.live() || !"pass".equals(reply.result())
                            || reply.independent() || reply.quality() != 2)
                        throw new AssertionError("Expected live assisted pass at quality 2");
                    System.out.println("Restored assistance, live pass at quality 2: " + reply.message());
                } else {
                    if (!pending.equals(reply.pending()) || !(c.currentScreen instanceof AnswerScreen screen)
                            || screen.feedback.isBlank()) throw new AssertionError("Hint failed");
                    System.out.println("Hint persisted on pending wood request: " + screen.feedback);
                }
                step++;
                c.world.disconnect();
                c.disconnect();
                c.scheduleStop();
            }
        }
    }
}
