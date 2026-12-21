package es.vecino;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.WorldSavePath;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import static es.vecino.VecinoClient.*;

/** Development-only client rehearsal in a uniquely named disposable world. */
public final class ClientCheck implements ClientModInitializer {
    private final String name = "Vecino-" + UUID.randomUUID();
    private int step, ticks;
    private UUID player, profile, miner;
    private CompletableFuture<Void> task;
    private Path home;
    private String directory;

    @Override public void onInitializeClient() {
        if (!Boolean.getBoolean("vecino.clientCheck")) return;
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private void advance() {
        System.out.println("Vecino client check phase " + ++step);
        ticks = 0;
    }

    private void click(MinecraftClient client, String label) {
        check(client.currentScreen instanceof Journal, "Journal closed");
        for (var child : client.currentScreen.children()) {
            if (child instanceof ButtonWidget b && b.getMessage().getString().equals(label) && b.active) {
                b.onPress();
                return;
            }
        }
        throw new AssertionError("Missing control " + label);
    }

    private void exchange(MinecraftServer server, boolean reload) {
        check(server.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize()
                .equals(home.resolve("saves").resolve(directory)), "Unexpected world");
        var p = server.getPlayerManager().getPlayer(player);
        var w = p.getServerWorld();
        if (!reload) {
            var bell = new BlockPos(p.getBlockX(), 270, p.getBlockZ());
            for (var pos : BlockPos.iterate(bell.add(-10,-1,-10), bell.add(10,-1,10)))
                w.setBlockState(pos, Blocks.STONE.getDefaultState());
            w.setBlockState(bell, Blocks.BELL.getDefaultState());
            p.teleport(bell.getX()+2.5, 270, bell.getZ()+0.5, false);
            p.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.TORCH, 3));
            var notice = Village.interact(server, player, profile, null, bell, "invite");
            var villagers = w.getEntitiesByClass(VillagerEntity.class, new Box(bell).expand(12),
                    entity -> entity.getName().getString().equals(Vecino.cast.get("mine_ines_01").name()));
            check(villagers.size() == 1, "Missing miner " + notice.message());
            var npc = villagers.getFirst();
            npc.setAiDisabled(true);
            npc.refreshPositionAndAngles(bell.getX()+3.5, 270, bell.getZ()+0.5, 90, 0);
            miner = npc.getUuid();
        }
        var scene = Village.interact(server, player, profile, miner, null, "give");
        check(scene.helped() && scene.reputation() == 1, "Incorrect receipt " + scene.message());
        check(p.getMainHandStack().isOf(Items.TORCH) && p.getMainHandStack().getCount() == 2,
                "Torch count should be two");
    }

    private void tick(MinecraftClient client) {
        if (++ticks > 3600) throw new AssertionError("Vecino phase " + step + " timed out on " + client.currentScreen);
        if (step == 0 && ticks == 1) {
            home = client.runDirectory.toPath().toAbsolutePath().normalize();
            check(home.endsWith(Path.of("build", "client-check")), "Not disposable");
            check(!Files.isSymbolicLink(home) && !Files.isSymbolicLink(home.resolve("saves")), "Linked save root");
            GLFW.glfwHideWindow(client.getWindow().getHandle());
        }
        if (client.getOverlay() != null || ticks < 10) return;
        switch (step) {
            case 0 -> {
                if (!(client.currentScreen instanceof TitleScreen)) return;
                System.out.println("Vecino client check reached title screen");
                advance();
                CreateWorldScreen.create(client, client.currentScreen);
            }
            case 1 -> {
                if (!(client.currentScreen instanceof CreateWorldScreen create)) return;
                create.getWorldCreator().setWorldName(name);
                create.getWorldCreator().setSeed("27273");
                directory = create.getWorldCreator().getWorldDirectoryName();
                check(directory.equals(name) && Files.notExists(home.resolve("saves").resolve(directory)), "Unsafe world");
                advance();
                create.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
            }
            case 2 -> {
                if (client.player == null || client.currentScreen != null || lesson == null || lesson.busy) return;
                player = client.player.getUuid();
                profile = UUID.randomUUID();
                opts.profile = profile;
                opts.save();
                lesson = new Lessons(profile);
                client.setScreen(new Journal());
                advance();
            }
            case 3 -> {
                click(client, "Word book");
                click(client, "Recall");
                advance();
            }
            case 4 -> {
                if (lesson.busy) return;
                check(lesson.pending() && lesson.state.word().equals("torch"), "No torch question");
                click(client, "Private clue");
                advance();
            }
            case 5 -> {
                if (lesson.busy) return;
                ScreenshotRecorder.saveScreenshot(client.runDirectory, name + ".png",
                        client.getFramebuffer(), ignored -> {});
                for (var child : client.currentScreen.children())
                    if (child instanceof TextFieldWidget field) field.setText("antorcha");
                click(client, "Answer");
                advance();
            }
            case 6 -> {
                if (lesson.busy) return;
                check(lesson.state.quality() == 2 && !lesson.state.independent()
                        && lesson.level("torch") == 1 && !lesson.pending(), "Incorrect assessment");
                check(new ItemStack(Items.TORCH).getName().getString().contains("antorcha"), "Missing label");
                client.currentScreen.close();
                var server = client.getServer();
                task = server.submit(() -> exchange(server, false));
                advance();
            }
            case 7 -> {
                if (!task.isDone()) return;
                task.join();
                advance();
                client.world.disconnect();
                client.disconnect();
                client.setScreen(new TitleScreen());
            }
            case 8 -> {
                if (!(client.currentScreen instanceof TitleScreen) || client.getServer() != null) return;
                advance();
                client.createIntegratedServerLoader().start(directory, () -> {
                    throw new AssertionError("Could not reopen test save");
                });
            }
            case 9 -> {
                if (client.player == null || client.currentScreen != null || lesson == null || lesson.busy || ticks < 60) return;
                check(profile.equals(opts.profile) && lesson.level("torch") == 1 && !lesson.pending(),
                        "Lost progress on reload");
                var server = client.getServer();
                task = server.submit(() -> exchange(server, true));
                advance();
            }
            case 10 -> {
                if (!task.isDone()) return;
                task.join();
                advance();
                client.world.disconnect();
                client.disconnect();
                System.out.println("Vecino client check passed: assisted torch, transfer, reload, retry");
                client.scheduleStop();
            }
        }
    }
}
