package es.vecino;

import java.util.concurrent.CompletableFuture;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.stat.Stats;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import static es.vecino.VecinoClient.*;

/** Disposable, staged survival actions. No injected stats, tutor calls or model access. */
final class ScenarioCheck {
    private int phase, ticks, revision;
    private BlockPos target;
    private CompletableFuture<Boolean> action;
    private int jumpAt, visibleFor;
    private String movingCaption;
    private boolean airborne;

    boolean finished() { return phase == 14; }

    private void advance() {
        System.out.println("Offline scenario completed phase " + phase++);
        ticks = 0;
    }

    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    void tick(MinecraftClient c) {
        require(++ticks < 600, "Scenario timeout in phase " + phase);
        if (lesson == null || c.player == null || c.getServer() == null || c.getOverlay() != null) return;
        var server = c.getServer();
        var id = c.player.getUuid();
        var dimension = c.world.getRegistryKey();
        switch (phase) {
            case 0 -> {
                if (c.player.age < 100 || lesson.busy || !c.player.isOnGround() || c.currentScreen != null) return;
                require(c.interactionManager.getCurrentGameMode() == GameMode.SURVIVAL, "Expected survival");
                require(!opts.codex && !opts.quiet && !lesson.pending(), "Expected fresh offline profile");
                require(opts.left,"Default tutor overlaps movement tutorial");
                require(opts.budget==1000,"Unexpected default budget");
                opts.codex = true;
                opts.budget = 0;
                require("usage_limit".equals(lesson.testConnection().getNow("")) && lesson.calls == 0,
                        "Zero budget must prevent connection requests");
                opts.voice = false;
                opts.frequency = 160;
                revision = lesson.state.rev();
                target = c.player.getBlockPos().south(2);
                action = server.submit(() -> {
                    var player = server.getPlayerManager().getPlayer(id);
                    var world = server.getWorld(dimension);
                    player.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                    world.setBlockState(target.down(), Blocks.STONE.getDefaultState());
                    for (int i = -1; i <= 1; i++) {
                        var pos = target.east(i);
                        world.setBlockState(pos, Blocks.STONE.getDefaultState());
                        if (!player.interactionManager.tryBreakBlock(pos)) return false;
                    }
                    return true;
                });
                advance();
            }
            case 1 -> {
                if (!action.isDone()) return;
                require(action.join(), "Survival mining failed");
                if (remaining <= 0 || !Antonio.phrase().contains("piedra")) return;
                require(c.world.isAir(target), "Stone was not harvested");
                action = server.submit(() -> {
                    var player = server.getPlayerManager().getPlayer(id);
                    return player.damage(player.getDamageSources().generic(), 2.0f);
                });
                advance();
            }
            case 2 -> {
                if (!action.isDone()) return;
                require(action.join(), "Damage was rejected");
                if (c.player.hurtTime == 0 || remaining != 0) return;
                require(Antonio.danger(c), "No danger suppression");
                advance();
            }
            case 3 -> {
                if (ticks <= 90) require(remaining == 0 && c.currentScreen == null, "Interrupted recovery");
                if (ticks < 200 || Antonio.danger(c)) return;
                require(remaining>0 && caption.contains("piedra"), "Lost caption after danger");
                require(lesson.state.rev() == revision && !lesson.pending(), "Unexpected grade or question");
                action = server.submit(() -> {
                    var world = server.getWorld(dimension);
                    var player = server.getPlayerManager().getPlayer(id);
                    var torches = new ItemStack(Items.TORCH, 2);
                    player.setStackInHand(Hand.MAIN_HAND, torches);
                    var hit = new BlockHitResult(Vec3d.ofCenter(target.down()).add(0, 0.5, 0),
                            Direction.UP, target.down(), false);
                    var result = player.interactionManager.interactBlock(player, world, torches, Hand.MAIN_HAND, hit);
                    return result.isAccepted() && torches.getCount() == 1 && world.getBlockState(target).isOf(Blocks.TORCH);
                });
                advance();
            }
            case 4 -> {
                if (!action.isDone()) return;
                require(action.join(), "Survival torch placement failed");
                if (jumpAt==0) {
                    if (remaining <= 0 || !Antonio.phrase().contains("antorcha")) return;
                    jumpAt=ticks;
                    visibleFor=remaining;
                    movingCaption=caption;
                    c.options.jumpKey.setPressed(true);
                    c.options.forwardKey.setPressed(true);
                    c.options.sprintKey.setPressed(true);
                    return;
                }
                require(remaining==visibleFor-(ticks-jumpAt) && caption.equals(movingCaption),
                        "Movement interrupted the torch caption");
                airborne |= !c.player.isOnGround();
                c.options.jumpKey.setPressed(false);
                if(ticks-jumpAt<4)return;
                c.options.forwardKey.setPressed(false);
                c.options.sprintKey.setPressed(false);
                require(airborne && c.player.isSprinting(), "Expected a sprint jump");
                net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory,
                        "sprint-jump.png",c.getFramebuffer(),ignored -> {});
                System.out.println("Movement check passed: torch caption survived sprint jump");
                require(lesson.calls == 0 && lesson.state.rev() == revision, "Unexpected call or grading");
                System.out.println("Scenario passed: three stone harvests, damage suppression and torch placement");
                KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_R, 0));
                advance();
            }
            case 5 -> {
                if (!(c.currentScreen instanceof AnswerScreen screen)) return;
                if(screen.feedback.isEmpty()){
                    screen.showChat(true,"¡Ey! ¿Qué tal? ¿Hoy toca practicar español o seguimos con el «hello»?");
                    return;
                }
                if(ticks<12)return;
                net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory,
                        "simulated-chat.png",c.getFramebuffer(),ignored -> {});
                action = server.submit(() -> {
                    var player = server.getPlayerManager().getPlayer(id);
                    var zombie = EntityType.ZOMBIE.create(server.getWorld(dimension));
                    if(zombie == null) return false;
                    zombie.setPosition(player.getPos().add(0,0,1));
                    return zombie.tryAttack(player);
                });
                advance();
            }
            case 6 -> {
                if(!action.isDone()) return;
                require(action.join(), "Mob attack failed");
                if(c.player.hurtTime==0 || c.currentScreen!=null) return;
                require(Antonio.danger(c) && remaining==0, "Tutor interrupted combat");
                advance();
            }
            case 7 -> {
                if(ticks<60) return;
                require(c.currentScreen==null && remaining==0 && lesson.state.rev()==revision,
                        "Combat changed learning evidence");
                System.out.println("Combat check passed: zombie attack closed tutor without grading");
                KeyBinding.onKeyPressed(InputUtil.fromKeyCode(GLFW.GLFW_KEY_J,0));
                advance();
            }
            case 8 -> {
                if(ticks<80)return;
                require(c.currentScreen instanceof PhraseCard,"J panel closed early");
                c.currentScreen.keyPressed(GLFW.GLFW_KEY_J,0,0);
                require(c.currentScreen==null,"Second J did not close panel");
                advance();
            }
            case 9 -> {
                if(Antonio.danger(c))return;
                action = server.submit(() -> {
                    var player = server.getPlayerManager().getPlayer(id);
                    var stats = player.getStatHandler();
                    var sticks = Stats.CRAFTED.getOrCreateStat(Items.STICK);
                    var tables = Stats.CRAFTED.getOrCreateStat(Items.CRAFTING_TABLE);
                    if (stats.getStat(sticks) != 0 || stats.getStat(tables) != 0) return false;
                    // One server task keeps both vanilla crafts in the same sampling interval.
                    new ItemStack(Items.STICK,4).onCraftByPlayer(server.getWorld(dimension),player,4);
                    new ItemStack(Items.CRAFTING_TABLE).onCraftByPlayer(server.getWorld(dimension),player,1);
                    return stats.getStat(sticks) == 4 && stats.getStat(tables) == 1;
                });
                advance();
            }
            case 10 -> {
                if (!action.isDone()) return;
                require(action.join(),"First craft did not change vanilla crafted count");
                if(remaining==0)return;
                require(caption.contains("palo") && caption.contains("mesa de trabajo"),
                        "First crafts must share one Spanish caption");
                if(ticks<30)return;
                require(caption.contains("stick") && caption.contains("crafting table")
                        && (Antonio.phrase().contains("palo") || Antonio.phrase().contains("mesa de trabajo"))
                        && !c.options.hudHidden && c.currentScreen==null, "First craft missing bilingual HUD");
                net.minecraft.client.util.ScreenshotRecorder.saveScreenshot(c.runDirectory,
                        "first-craft.png",c.getFramebuffer(),ignored -> {});
                remaining=0;
                action = server.submit(() -> {
                    var player = server.getPlayerManager().getPlayer(id);
                    new ItemStack(Items.STICK,4).onCraftByPlayer(server.getWorld(dimension),player,4);
                    new ItemStack(Items.CRAFTING_TABLE).onCraftByPlayer(server.getWorld(dimension),player,1);
                    var stats = player.getStatHandler();
                    return stats.getStat(Stats.CRAFTED.getOrCreateStat(Items.STICK)) == 8
                            && stats.getStat(Stats.CRAFTED.getOrCreateStat(Items.CRAFTING_TABLE)) == 2;
                });
                advance();
            }
            case 11 -> {
                require(remaining==0,"Repeated first-craft prompt");
                if(!action.isDone() || ticks<40)return;
                require(action.join(),"Repeat did not change vanilla crafted count");
                require(lesson.calls==0 && lesson.state.rev()==revision,"Craft used budget or awarded progress");
                System.out.println("J toggle, grouped first crafts and repeat suppression passed");
                action=server.submit(()->{
                    var player=server.getPlayerManager().getPlayer(id);
                    player.kill();
                    return true;
                });
                advance();
            }
            case 12 -> {
                if(!action.isDone() || c.player.isAlive())return;
                require(action.join() && remaining==0,"Death interrupted by tutor");
                c.player.requestRespawn();
                c.setScreen(null);
                advance();
            }
            case 13 -> {
                if(!c.player.isAlive() || remaining==0)return;
                require(pose.equals("tease") && caption.contains("Taxi") && caption.contains("Free taxi"),
                        "Missing bilingual respawn joke");
                require(lesson.state.rev()==revision,"Respawn changed progress");
                System.out.println("Respawn joke passed");
                advance();
                c.world.disconnect();
                c.disconnect();
                c.setScreen(new TitleScreen());
            }
        }
    }
}
