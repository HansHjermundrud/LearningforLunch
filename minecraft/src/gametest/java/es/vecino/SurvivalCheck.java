package es.vecino;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import java.util.concurrent.CompletableFuture;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;

import net.minecraft.block.Blocks;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static es.vecino.VecinoClient.*;

/** Fresh survival world with one staged log for a repeatable vanilla mining test. */
final class SurvivalCheck {
    private final boolean live = Boolean.getBoolean("vecino.liveCheck");
    private final boolean loop = live && Boolean.getBoolean("vecino.loopCheck");
    private final boolean voiceCheck = loop && Boolean.getBoolean("vecino.voiceCheck");
    private static final String RESPONSE = Boolean.getBoolean("vecino.wordCheck")
            ? "madera" : "Para fabricar una mesa necesito madera.";
    private int visibleTicks, beforeMenu;
    private int step, ticks, rev;
    private long chopped;
    private BlockPos target;
    private String pending;
    private UUID profile;
    private double scale;
    private List<String> inventory;

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private void advance() {
        System.out.println("Survival phase " + ++step);
        ticks = 0;
    }

    private static void key(int code) {
        KeyBinding.onKeyPressed(InputUtil.fromKeyCode(code, 0));
    }

    private static void capture(MinecraftClient c, String name, String tag) {
        ScreenshotRecorder.saveScreenshot(c.runDirectory, name + "-" + tag + ".png",
                c.getFramebuffer(), ignored -> {});
    }

    private static List<String> items(MinecraftClient c) {
        var inv = c.player.getInventory();
        return java.util.stream.IntStream.range(0, inv.size())
                .mapToObj(i -> inv.getStack(i).toString()).toList();
    }

    boolean finished() { return step == 16; }

    private static void checkProgress(boolean success, int visit) {
        var p = lesson.state.progress();
        check(p.attempts() == 1 && p.practiced() == 1 && p.visit() == visit
                && p.assisted() == 0 && p.independent() == (success ? 1 : 0),
                "Progress counts inconsistent with the single attempt");
        check("wood".equals(p.lastWord()) && "name".equals(p.lastMode())
                && (success ? "pass" : "fail").equals(p.lastResult())
                && (success ? "request" : "name").equals(p.nextMode()), "Progress objective mismatch");
        if (success) check(p.lastIndependent(), "Missing independent credit");
    }

    private CompletableFuture<Boolean> mined;

    void tick(MinecraftClient c, String name) {
        if (++ticks < 6 || c.getOverlay() != null) return;
        if (step != 12 && step != 22 && (lesson == null || c.player == null)) return;
        if (ticks % 300 == 0)
            System.out.println("Survival waiting phase " + step + " tick " + ticks + " target " + target);
        switch (step) {
            case 0 -> {
                if (lesson.busy || c.currentScreen != null || !c.player.isOnGround() || ticks < 80) return;
                check(c.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL, "Expected survival");
                check(!lesson.pending() && !opts.codex && !opts.quiet, "Expected fresh offline profile");
                profile = opts.profile;
                opts.codex = live;
                opts.assessment = loop;
                opts.voice = voiceCheck;
                if(voiceCheck){
                    opts.volume=15;
                    opts.duration=600;
                }
                check(later.matchesKey(GLFW.GLFW_KEY_H,0),"Dismiss key not assigned");
                opts.save();
                check(Vecino.words.size() == 220, "Vocabulary unavailable");
                var torch = new ItemStack(Items.TORCH);
                var original = torch.getName();
                opts.language = "both";
                check(torch.getName().getString().contains("antorcha"), "Bilingual label missing");
                opts.language = "auto";
                check(torch.getName().equals(original), "Original label missing");
                target = c.player.getBlockPos().up().south();
                var server = c.getServer();
                var world = c.world.getRegistryKey();
                server.execute(() -> server.getWorld(world).setBlockState(target, Blocks.OAK_LOG.getDefaultState()));
                scale = c.getWindow().getScaleFactor();
                capture(c, name, "spawn");
                advance();
            }
            case 1 -> {
                check(ticks < 300, "Survival mining failed");
                if (mined == null) {
                    if (!c.world.getBlockState(target).isOf(Blocks.OAK_LOG)) return;
                    // Use the integrated server's normal survival harvest path.
                    // No synthetic statistic or direct HUD invocation.
                    var server = c.getServer();
                    var id = c.player.getUuid();
                    chopped = System.nanoTime();
                    mined = server.submit(() -> server.getPlayerManager().getPlayer(id)
                            .interactionManager.tryBreakBlock(target));
                }
                if (!mined.isDone()) return;
                check(mined.join(), "Server rejected harvest");
                advance();
            }
            case 2 -> {
                if (live) {
                    check(ticks < 2000, "Live HUD timeout (" + lesson.status + ")");
                    if (lesson.busy || !lesson.pending()) return;
                    var reply = lesson.state;
                    check(reply.live() && "live".equals(lesson.status), "Expected live generation (" + lesson.status + ")");
                    check("wood".equals(reply.word()) && "name".equals(reply.mode())
                            && reply.question().toLowerCase(Locale.ROOT).contains("wood"),
                            "Expected a wood recall question");
                    check(c.currentScreen == null, "Unexpected screen during gameplay");
                    if (remaining <= 0 || c.options.hudHidden || !caption.contains(reply.question())) {
                        visibleTicks = 0;
                        return;
                    }
                    if(voiceCheck && !voiceReady())return;
                    if (++visibleTicks < 10) return;
                    capture(c, name, "live-wood");
                    System.out.printf(Locale.ROOT,
                            "Live survival HUD: staged oak log harvested, %.3fs, question=%s%n",
                            (System.nanoTime() - chopped) / 1e9, reply.question());
                    if (loop) {
                        pending = reply.pending();
                        rev = reply.rev();
                        key(GLFW.GLFW_KEY_R);
                        step = 17;
                        ticks = visibleTicks = 0;
                        return;
                    }
                    step = 16;
                    c.world.disconnect();
                    c.disconnect();
                    c.setScreen(new TitleScreen());
                    return;
                }
                check(ticks < 100, "No automatic wood phrase");
                if (remaining <= 0 || !Antonio.phrase().contains("madera")) return;
                System.out.printf(Locale.ROOT, "Survival wood HUD after %.3fs, voice enabled=%s%n",
                        (System.nanoTime() - chopped) / 1e9, opts.voice);
                advance();
            }
            case 17 -> {
                check(c.currentScreen instanceof AnswerScreen, "R failed to open response screen");
                var field = c.currentScreen.children().stream().filter(TextFieldWidget.class::isInstance)
                        .map(TextFieldWidget.class::cast).findFirst().orElseThrow();
                field.setText(RESPONSE);
                advance();
            }
            case 18 -> {
                capture(c, name, "live-response");
                check(c.currentScreen instanceof AnswerScreen &&
                        c.currentScreen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0), "Answer submit failed");
                advance();
            }
            case 19 -> {
                check(ticks < 1700, "No live feedback (" + lesson.status + ")");
                if (lesson.busy) return;
                var reply = lesson.state;
                check(!lesson.pending() && reply.live() && reply.independent() && "pass".equals(reply.result())
                        && reply.rev() > rev, "Expected independent live pass (" + lesson.status + ")");
                check(!reply.message().isBlank() && remaining > 0 && caption.contains(reply.message())
                        && !c.options.hudHidden && c.currentScreen == null, "Missing feedback on HUD");
                if(voiceCheck && !voiceReady())return;
                if (++visibleTicks < 10) return;
                visibleTicks = 0;
                checkProgress(true, 1);
                check(Antonio.progress.contains("Correct") && Antonio.progress.endsWith("Saved")
                          && caption.startsWith(Antonio.progress) && caption.contains("Next: Ask for it"),
                        "Missing live progress and transfer notice");
                capture(c, name, "live-feedback");
                System.out.printf("Live independent pass: response=%s feedback=%s%n", RESPONSE, reply.message());
                check(Antonio.canAdvance(),"Independent answer missing early continuation");
                if(voiceCheck){
                    check(remaining>200,"Feedback expired before early continuation");
                    key(GLFW.GLFW_KEY_R);
                }
                advance();
            }
            case 20 -> {
                if(voiceCheck)check(c.currentScreen==null && (lesson.busy || lesson.pending()),
                        "R should request the next question without opening chat");
                check(ticks < 2500, "No automatic follow-up (" + lesson.status + ")");
                if (lesson.busy || !lesson.pending()) return;
                var reply = lesson.state;
                check(reply.live() && !pending.equals(reply.pending()) && "request".equals(reply.mode())
                        && "wood".equals(reply.word()) && reply.question().toLowerCase(Locale.ROOT).contains("wood"),
                        "Expected new live request for wood");
                if (remaining <= 0 || !caption.contains(reply.question()) || c.options.hudHidden
                        || c.currentScreen != null) return;
                if(voiceCheck && !voiceReady())return;
                if (++visibleTicks < 10) return;
                capture(c, name, "live-follow-up");
                System.out.println("Live "+(voiceCheck?"accelerated":"automatic")+" wood request on HUD: " + reply.question());
                if(voiceCheck){
                    Antonio.audio("La madera sirve para fabricar una mesa de trabajo.",-2);
                    step=31;
                    ticks=0;
                    return;
                }
                step = 16;
                c.world.disconnect();
                c.disconnect();
                c.setScreen(new TitleScreen());
            }
            case 3 -> {
                capture(c, name, "wood");
                beforeMenu=remaining;
                key(GLFW.GLFW_KEY_J);
                advance();
            }
            case 4 -> {
                check(c.currentScreen != null, "J did not open");
                var buttons = c.currentScreen.children().stream().filter(ButtonWidget.class::isInstance)
                        .map(ButtonWidget.class::cast).toList();
                check(buttons.stream().map(b -> b.getMessage().getString()).sorted().toList()
                        .equals(List.of("Ask Antonio", "Practice now", "Replay last", "Replay phrase", "Slow")), "Unexpected card controls");
                capture(c, name, "phrase");
                check(buttons.stream().noneMatch(b -> b.active && List.of("Replay last","Replay phrase","Slow").contains(b.getMessage().getString())),
                        "Muted replay should be disabled");
                c.getWindow().setScaleFactor(1);
                c.currentScreen.resize(c, c.getWindow().getScaledWidth(), c.getWindow().getScaledHeight());
                advance();
            }
            case 5 -> {
                check(remaining==beforeMenu && remaining>0,"J consumed caption time");
                capture(c, name, "phrase-1x");
                c.getWindow().setScaleFactor(scale);
                c.currentScreen.close();
                advance();
            }
            case 6 -> {
                check(remaining==beforeMenu-ticks,"Caption did not resume on close");
                check(Antonio.phrase().contains("madera"), "Phrase history lost");
                advance();
            }
            case 7 -> {
                check(ticks < 1600, "No question after exposure expired");
                if (!lesson.pending() || lesson.busy) return;
                pending = lesson.state.pending();
                rev = lesson.state.rev();
                if (remaining <= 0 || !caption.contains(lesson.state.question())) return;
                if(visibleTicks==0)check(remaining==opts.duration,"Question ignored display duration");
                // END_CLIENT_TICK can still see the framebuffer from before the HUD appeared.
                if (++visibleTicks < 10) return;
                capture(c, name, "question");
                advance();
            }
            case 8 -> {
                if (ticks < 60) return;
                check(pending.equals(lesson.state.pending()) && rev == lesson.state.rev(), "Ignoring changed grade");
                check(later.matchesKey(GLFW.GLFW_KEY_H,0),"Missing default dismiss key");
                check(remaining==Math.max(0,opts.duration-visibleTicks+1-ticks),"Question timer drifted");
                if(ticks<opts.duration+10)return;
                check(Antonio.statusLine().contains("Resume"),"No unobtrusive resume prompt");
                capture(c,name,"resume");
                key(GLFW.GLFW_KEY_H);
                step=28;
                ticks=0;
            }
            case 28 -> {
                check(remaining==0 && lesson.pending() && lesson.state.rev()==rev,"H changed question");
                check(Antonio.statusLine().isEmpty(),"H left a prompt visible");
                key(GLFW.GLFW_KEY_R);
                step=9;
                ticks=0;
            }
            case 9 -> {
                check(c.currentScreen != null, "R did not open");
                if(ticks<18)return;
                capture(c, name, "answer");
                c.getWindow().setScaleFactor(1);
                c.currentScreen.resize(c, c.getWindow().getScaledWidth(), c.getWindow().getScaledHeight());
                step=27;
                ticks=0;
            }
            case 27 -> {
                if(ticks<18)return;
                capture(c, name, "answer-1x");
                c.currentScreen.children().stream().filter(ButtonWidget.class::isInstance)
                        .map(ButtonWidget.class::cast).filter(b -> b.getMessage().getString().equals("Hide Antonio"))
                        .findFirst().orElseThrow().onPress();
                check(opts.hidePortrait,"Portrait did not hide");
                step=29;
                ticks=0;
            }
            case 29 -> {
                capture(c,name,"portrait-hidden");
                c.getWindow().setScaleFactor(scale);
                c.currentScreen.close();
                step=10;
                ticks=0;
            }
            case 10 -> {
                check(lesson.state.rev() == rev, "Escape changed grade");
                inventory = items(c);
                advance();
            }
            case 11 -> {
                advance();
                c.world.disconnect();
                c.disconnect();
                c.setScreen(new TitleScreen());
            }
            case 12 -> {
                if (!(c.currentScreen instanceof TitleScreen) || c.getServer() != null) return;
                advance();
                c.createIntegratedServerLoader().start(name, () -> { throw new AssertionError("Reload failed"); });
            }
            case 13 -> {
                if (ticks < 60 || lesson.busy || c.currentScreen != null) return;
                check(profile.equals(opts.profile) && pending.equals(lesson.state.pending()), "Lost pending task");
                check(inventory.equals(items(c)), "Inventory changed on reload");
                check(remaining>0,"Restored question did not appear");
                key(GLFW.GLFW_KEY_H);
                step=30;
                ticks=0;
            }
            case 30 -> {
                check(remaining==0 && Antonio.statusLine().isBlank() && lesson.pending(),"H did not dismiss the full panel");
                key(GLFW.GLFW_KEY_R);
                step=14;
                ticks=0;
            }
            case 14 -> {
                check(c.currentScreen != null, "No answer screen on resume");
                check(opts.hidePortrait,"Portrait setting lost on reload");
                c.currentScreen.children().stream().filter(ButtonWidget.class::isInstance)
                        .map(ButtonWidget.class::cast).filter(b -> b.getMessage().getString().equals("Show Antonio"))
                        .findFirst().orElseThrow().onPress();
                check(!opts.hidePortrait,"Portrait did not return");
                for (var child : c.currentScreen.children())
                    if (child instanceof TextFieldWidget field) field.setText("piedra");
                var submit = c.currentScreen.children().stream().filter(ButtonWidget.class::isInstance)
                        .map(ButtonWidget.class::cast).filter(b -> b.getMessage().getString().equals("Answer"))
                        .findFirst().orElseThrow();
                submit.onPress();
                visibleTicks=0;
                advance();
            }
            case 15 -> {
                check(ticks < 600, "Pending answer did not complete");
                if (lesson.busy || lesson.pending()) return;
                check(lesson.state.rev() > rev && lesson.state.quality() <= 2, "Expected correction");
                check(inventory.equals(items(c)), "Answer changed inventory");
                check(remaining > 0 && !c.options.hudHidden && c.currentScreen == null
                        && Antonio.progress.contains("Needs practice") && Antonio.progress.endsWith("Saved")
                        && caption.startsWith(Antonio.progress) && caption.contains(lesson.state.message()),
                        "Missing correction or saved progress on HUD");
                if (++visibleTicks < 8) return;
                checkProgress(false, 1);
                capture(c, name, "feedback");
                rev = lesson.state.rev();
                key(GLFW.GLFW_KEY_J);
                step = 21;
                ticks = 0;
            }
            case 21 -> {
                check(c.currentScreen instanceof PhraseCard, "J summary did not open");
                check(Antonio.progress.contains("Needs practice") && Antonio.progress.endsWith("Saved")
                        && c.textRenderer.getWidth(Antonio.progress) <= 238, "J summary missing or truncated");
                check(lesson.state.rev() == rev && !lesson.pending(), "J changed the learning record");
                check(c.currentScreen.children().stream().anyMatch(child -> child instanceof ButtonWidget b
                        && b.active && b.getMessage().getString().equals("Ask Antonio")), "Missing chat control");
                capture(c, name, "progress-summary");
                c.currentScreen.children().stream().filter(ButtonWidget.class::isInstance)
                        .map(ButtonWidget.class::cast).filter(b->b.getMessage().getString().equals("Read feedback"))
                        .findFirst().orElseThrow().onPress();
                check(c.currentScreen instanceof FeedbackScreen && c.currentScreen.shouldPause()
                        && Antonio.lastFeedback.contains(lesson.state.message()),"Missing paused feedback");
                c.currentScreen.close();
                c.currentScreen.keyPressed(GLFW.GLFW_KEY_J, 0, 0);
                check(c.currentScreen == null, "J summary did not close");
                System.out.println("Survival check passed: staged log, J, R, ignore, escape, reload, answer");
                c.world.disconnect();
                c.disconnect();
                c.setScreen(new TitleScreen());
                advance();
            }
            case 22 -> {
                if (!(c.currentScreen instanceof TitleScreen) || c.getServer() != null) return;
                advance();
                c.createIntegratedServerLoader().start(name, () -> { throw new AssertionError("Progress reload failed"); });
            }
            case 23 -> {
                if (ticks < 60 || lesson.busy || c.currentScreen != null) return;
                check(profile.equals(opts.profile) && !lesson.pending(), "Lost post-answer profile");
                checkProgress(false, 0);
                key(GLFW.GLFW_KEY_J);
                advance();
            }
            case 24 -> {
                check(c.currentScreen instanceof PhraseCard, "Restored J summary unavailable");
                capture(c, name, "restored-summary");
                System.out.println("Saved progress and new visit verified after reopening");
                c.currentScreen.children().stream().filter(ButtonWidget.class::isInstance)
                        .map(ButtonWidget.class::cast).filter(b -> b.active && b.getMessage().getString().equals("Practice now"))
                        .findFirst().orElseThrow().onPress();
                advance();
            }
            case 25 -> {
                check(ticks < 600, "Practice now did not open an exercise");
                if(lesson.busy || !(c.currentScreen instanceof AnswerScreen))return;
                check(lesson.pending() && lesson.state.word().equals("wood"), "Practice missed the repair target");
                checkProgress(false, 0);
                System.out.println("Practice now opened a wood repair without changing evidence");
                c.currentScreen.children().stream().filter(ButtonWidget.class::isInstance)
                        .map(ButtonWidget.class::cast).filter(b -> b.getMessage().getString().equals("Hint"))
                        .findFirst().orElseThrow().onPress();
                visibleTicks=0;
                advance();
            }
            case 26 -> {
                check(ticks<600,"No hint on answer screen");
                if(lesson.busy || !(c.currentScreen instanceof AnswerScreen screen) || screen.feedback.isBlank())return;
                if(++visibleTicks<32)return;
                checkProgress(false,0);
                capture(c,name,"portrait-hint");
                c.world.disconnect();
                c.disconnect();
                c.setScreen(new TitleScreen());
                step = 16;
            }
            case 31 -> {
                if(ticks<12)return;
                check(Antonio.voiceStatus.startsWith("Testing"),"Expected active narration");
                key(GLFW.GLFW_KEY_H);
                advance();
            }
            case 32 -> {
                check(ticks<80,"H did not cancel narration");
                if(!Antonio.voiceStatus.equals("Speech stopped"))return;
                check(remaining==0 && lesson.pending() && lesson.calls==3,"Speech stop changed lesson");
                System.out.println("Dismissal stopped speech and preserved the live question");
                step=16;
                c.world.disconnect();
                c.disconnect();
                c.setScreen(new TitleScreen());
            }
        }
    }
    private boolean voiceReady(){
        if(Antonio.voiceStatus.startsWith("Testing"))return false;
        check(Antonio.voiceStatus.equals("Speech rendered silently"),"Speech failed: "+Antonio.voiceStatus);
        if(visibleTicks==0)System.out.println("Non-silent voice rendered without playback in phase "+step);
        return true;
    }
}
