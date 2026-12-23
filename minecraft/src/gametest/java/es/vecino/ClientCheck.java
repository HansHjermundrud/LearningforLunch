package es.vecino;

import java.nio.file.Files;
import java.util.UUID;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.util.math.Box;
import org.lwjgl.glfw.GLFW;

import static es.vecino.VecinoClient.*;

/** Only registered in a disposable development client. Never open an original save. */
public final class ClientCheck implements ClientModInitializer {
    private final String name = "Antonio-" + UUID.randomUUID();
    private final SurvivalCheck survival = new SurvivalCheck();
    private final RestartCheck restart = new RestartCheck();
    private final ScenarioCheck scenario = Boolean.getBoolean("vecino.scenarioCheck") ? new ScenarioCheck() : null;
    private final PlayerCheck player = Boolean.getBoolean("vecino.playerCheck") ? new PlayerCheck() : null;
    private final ActivityPlayCheck activities = Boolean.getBoolean("vecino.activityCheck") ? new ActivityPlayCheck() : null;
    private final CelebrationCheck celebration = Boolean.getBoolean("vecino.celebrationCheck") ? new CelebrationCheck() : null;
    private final ReplyCheck reply = Boolean.getBoolean("vecino.replyCheck") ? new ReplyCheck() : null;
    private final ReactionCheck reactions = Boolean.getBoolean("vecino.reactionCheck") ? new ReactionCheck() : null;
    private final NaturalCheck natural = player != null || Boolean.getBoolean("vecino.naturalCheck")
            ? new NaturalCheck(player) : null;
    private int ticks;
    private boolean opened;
    private boolean checked;

    @Override public void onInitializeClient() {
        if (!Boolean.getBoolean("vecino.clientCheck")) return;
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        if (Boolean.getBoolean("vecino.restartCheck")) restart.register();
    }

    private void tick(MinecraftClient c) {
        if (++ticks > (natural == null ? 5500 : 12000)) throw new AssertionError("Client test timeout on " + c.currentScreen);
        if (ticks == 1) {
            var root = c.runDirectory.toPath().toAbsolutePath().normalize();
            if (!root.endsWith("client-check") || !root.getParent().getFileName().toString().startsWith("check-")
                    || !root.getParent().getParent().endsWith("build") || Files.isSymbolicLink(root)
                    || Files.isSymbolicLink(root.resolve("saves"))) throw new AssertionError("Not disposable");
            GLFW.glfwHideWindow(c.getWindow().getHandle());
        }
        if (c.getOverlay() != null || ticks < 10) return;
        if (c.currentScreen instanceof AccessibilityOnboardingScreen welcome) {
            for (var child : welcome.children())
                if (child instanceof ButtonWidget b && b.active && b.getMessage().equals(ScreenTexts.CONTINUE)) {
                    b.onPress();
                    break;
                }
            return;
        }
        if (c.currentScreen instanceof TutorialScreen screen) {
            if(Boolean.getBoolean("vecino.restartCheck"))throw new AssertionError("Repeated tutorial");
            if (player != null) player.setup(screen);
            else if (activities != null) activities.setup(screen);
            else TutorialCheck.accept(screen);
            return;
        }
        if (c.currentScreen instanceof GameMenuScreen pause) pause.close();
        if (Boolean.getBoolean("vecino.restartCheck")) {
            restart.tick(c);
            return;
        }
        if (!opened && c.currentScreen instanceof TitleScreen) {
            opened = true;
            CreateWorldScreen.create(c, c.currentScreen);
        } else if (c.currentScreen instanceof CreateWorldScreen create) {
            create.getWorldCreator().setWorldName(name);
            create.getWorldCreator().setSeed(natural == null ? "12345" : System.getProperty("vecino.naturalSeed", "1"));
            if (!name.equals(create.getWorldCreator().getWorldDirectoryName()))
                throw new AssertionError("Expected unique world");
            create.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
        } else if (celebration != null) {
            celebration.tick(c);
        } else if (reply != null) {
            reply.tick(c);
        } else if (reactions != null) {
            reactions.tick(c);
        } else if (activities != null) {
            activities.tick(c);
        } else if (scenario != null) {
            if(scenario.finished()) c.scheduleStop();
            else scenario.tick(c);
        } else if (natural != null) {
            natural.tick(c, name);
        } else if (survival.finished()) {
            if (!Boolean.getBoolean("vecino.compatCheck")) {
                c.scheduleStop();
            } else if (!checked && c.currentScreen instanceof TitleScreen && c.getServer() == null) {
                checked = true;
                c.createIntegratedServerLoader().start("Compatibility", () -> {
                    throw new AssertionError("Compatibility fixture did not load");
                });
            } else if (checked && c.player != null && lesson != null && !lesson.busy && c.player.age > 100) {
                int count = c.world.getEntitiesByClass(VillagerEntity.class,
                        new Box(c.player.getBlockPos()).expand(96), e -> e.hasCustomName()).size();
                System.out.println("Compatibility copy loaded. Named villagers in view: " + count);
                c.world.disconnect();
                c.disconnect();
                c.scheduleStop();
            }
        } else {
            if (c.player != null && Registries.ITEM.getIds().stream().anyMatch(id -> id.getNamespace().equals("vecino")))
                throw new AssertionError("Client registered custom items");
            survival.tick(c, name);
        }
    }
}
