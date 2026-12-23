package es.vecino;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;
import static es.vecino.VecinoClient.*;

/** Continuous test in an unmodified generated world. Only the inputs are automated. */
final class NaturalCheck {
    private static final String[] INPUTS = {"madera", "Necesito piedra.", "Why is madera feminine?",
            "¿Me das un poco de madera, por favor?"};
    private int stage, ticks, input;
    private BlockPos tree;
    private CompletableFuture<Boolean> harvest;
    private String pending;
    private final PlayerCheck playerCheck;

    NaturalCheck(PlayerCheck playerCheck) {
        this.playerCheck = playerCheck;
    }

    private void next(int phase) {
        stage = phase;
        ticks = 0;
        System.out.printf("Natural survival phase %d input %d%n", phase, input);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void capture(MinecraftClient c, String tag) {
        ScreenshotRecorder.saveScreenshot(c.runDirectory, tag + ".png", c.getFramebuffer(), ignored -> {});
    }

    private void approachTree(MinecraftClient c) {
        var p = c.player;
        var eye = p.getEyePos();
        if (tree == null || ticks % 20 == 0) {
            int radius = tree == null ? 32 : 6;
            tree = BlockPos.stream(p.getBlockPos().add(-radius,-8,-radius), p.getBlockPos().add(radius,8,radius))
                    .filter(b -> c.world.getBlockState(b).isIn(BlockTags.LOGS))
                    .map(BlockPos::toImmutable)
                    .min(Comparator.comparingDouble(b -> eye.squaredDistanceTo(Vec3d.ofCenter(b))))
                    .orElse(tree);
            require(tree != null, "No natural log within 32 blocks of " + p.getBlockPos());
            if (ticks % 100 == 0) System.out.println("Walking from " + p.getBlockPos() + " to " + tree);
        }
        var center = Vec3d.ofCenter(tree);
        var delta = center.subtract(eye);
        p.setYaw((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        p.setPitch((float)Math.toDegrees(Math.atan2(-delta.y, delta.horizontalLength())));
        var hit = c.world.raycast(new RaycastContext(eye, center, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, p));
        // A canopy spawn can put a leaf directly underfoot above the closest log.
        if (eye.distanceTo(hit.getPos()) <= p.getBlockInteractionRange()
                && c.world.getBlockState(hit.getBlockPos()).isIn(BlockTags.LEAVES)) {
            c.options.forwardKey.setPressed(false);
            c.options.jumpKey.setPressed(false);
            if (c.interactionManager.updateBlockBreakingProgress(hit.getBlockPos(), hit.getSide()))
                p.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            return;
        }
        boolean reachable = delta.length() <= p.getBlockInteractionRange() && hit.getBlockPos().equals(tree);
        c.options.forwardKey.setPressed(!reachable);
        c.options.jumpKey.setPressed(!reachable && p.horizontalCollision);
        if (!reachable) return;
        next(2);
    }

    void tick(MinecraftClient c, String name) {
        if (lesson == null || c.player == null || c.player.age < 80) return;
        if (playerCheck != null && stage == 4) {
            playerCheck.tick(c);
            return;
        }
        require(++ticks < 2400, "Natural timeout phase " + stage + " status " + lesson.status);
        if (lesson.busy || ticks < 6) return;
        var r = lesson.state;
        switch (stage) {
            case 0 -> {
                if (c.currentScreen != null || !c.player.isOnGround()) return;
                require(c.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL && !lesson.pending(),
                        "Need new survival world");
                if (playerCheck == null) {
                    opts.codex = opts.assessment = true;
                    opts.budget = 7;
                    opts.voice = false;
                    opts.save();
                } else {
                    require(!opts.codex && !opts.assessment && opts.voice && "gentle".equals(opts.difficulty),
                            "Expected offline Beginner setup");
                }
                next(1);
            }
            case 1 -> {
                require(ticks < 600, "Cannot reach tree");
                approachTree(c);
            }
            case 2 -> {
                require(c.world.getBlockState(tree).isIn(BlockTags.LOGS), "Tree lost");
                capture(c, name + "-natural-tree");
                if (playerCheck != null) {
                    // Exercise vanilla client mining progress and packet delivery, without
                    // granting the player a tool or injecting server-side harvest stats.
                    next(10);
                    return;
                }
                var server = c.getServer();
                var id = c.player.getUuid();
                harvest = server.submit(() -> {
                    var player = server.getPlayerManager().getPlayer(id);
                    return player.getEyePos().distanceTo(Vec3d.ofCenter(tree)) <= player.getBlockInteractionRange()
                            && player.interactionManager.tryBreakBlock(tree);
                });
                next(3);
            }
            case 10 -> {
                require(ticks < 300, "Mining a natural log took too long");
                if (!c.world.getBlockState(tree).isIn(BlockTags.LOGS)) {
                    require(c.world.isAir(tree), "Natural log replaced unexpectedly");
                    playerCheck.walk(c);
                    next(4);
                    return;
                }
                var hit = c.world.raycast(new RaycastContext(c.player.getEyePos(), Vec3d.ofCenter(tree),
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, c.player));
                require(hit.getBlockPos().equals(tree), "No longer facing the tree");
                if (c.interactionManager.updateBlockBreakingProgress(tree, hit.getSide()))
                    c.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            }
            case 3 -> {
                if (!harvest.isDone()) return;
                require(harvest.join(), "Could not harvest generated tree");
                System.out.println("Harvested generated log at " + tree);
                next(4);
            }
            case 4 -> {
                if (!lesson.pending()) return;
                require(r.live() && "wood".equals(r.word()) && (input == 0 ? "name" : "request").equals(r.mode()),
                        "Expected live wood recall or transfer, got " + r.mode() + " " + lesson.status);
                if (remaining <= 0 || !caption.contains(r.question()) || c.currentScreen != null) return;
                pending = r.pending();
                next(5);
            }
            case 5 -> {
                capture(c, name + "-question-" + input);
                System.out.println("Natural question: " + r.question());
                KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_R, 0));
                next(6);
            }
            case 6 -> {
                if (!(c.currentScreen instanceof AnswerScreen screen)) return;
                screen.children().stream().filter(TextFieldWidget.class::isInstance)
                        .map(TextFieldWidget.class::cast).findFirst().orElseThrow().setText(INPUTS[input]);
                require(screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0), "Could not submit");
                next(7);
            }
            case 7 -> {
                require(r.live() && !r.message().isBlank(), "Expected live feedback");
                if (input == 2) {
                    require(pending.equals(r.pending()) && r.clarify() && r.result().isBlank()
                            && c.currentScreen instanceof AnswerScreen screen && !screen.feedback.isBlank(),
                            "Clarification graded or pending task lost");
                } else {
                    require(!lesson.pending() && (input == 1 ? "fail" : "pass").equals(r.result())
                            && remaining > 0 && caption.contains(r.message()), "Unexpected result " + r.result());
                }
                System.out.printf("Natural response=%s result=%s feedback=%s%n", INPUTS[input], r.result(), r.message());
                next(8);
            }
            case 8 -> {
                capture(c, name + "-feedback-" + input);
                if (++input < INPUTS.length) {
                    next(input == 3 ? 6 : 4);
                    return;
                }
                require(lesson.calls == 7, "Expected exactly seven live requests");
                System.out.println("Natural survival passed with seven live requests");
                next(9);
                c.world.disconnect();
                c.disconnect();
                c.scheduleStop();
            }
        }
    }
}
