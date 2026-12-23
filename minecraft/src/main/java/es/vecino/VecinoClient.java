package es.vecino;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static es.vecino.Vecino.*;

public final class VecinoClient implements ClientModInitializer {
    private static net.minecraft.server.MinecraftServer sessionServer;
    static Options opts;
    static Lessons lesson;
    static String caption="",pose="ready";
    static int remaining;
    private static Pacing pacing=new Pacing();
    static KeyBinding phrases,quiet,later,settings,answer,replay;

    static KeyBinding bind(String name,int key){
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.vecino."+name,
                InputUtil.Type.KEYSYM,key,"category.vecino"));
    }
    public void onInitializeClient() {
        Vecino.loadWords();
        phrases=bind("phrases",GLFW.GLFW_KEY_J);
        answer=bind("answer",GLFW.GLFW_KEY_R);
        replay=bind("replay",GLFW.GLFW_KEY_V);
        quiet=bind("quiet",GLFW.GLFW_KEY_K);
        later=bind("later",GLFW.GLFW_KEY_H);
        settings=bind("settings",GLFW.GLFW_KEY_UNKNOWN);
        ClientTickEvents.END_CLIENT_TICK.register(VecinoClient::tick);
        HudRenderCallback.EVENT.register((draw,delta)->hud(draw));
        ItemTooltipCallback.EVENT.register((stack,ctx,type,lines)->{
            if(!ClientNames.active())return;
            var w=lookup(stack);
            if(w!=null && level(w)>0 && !lines.isEmpty() && !lesson.busy && !Antonio.syncFailed && Antonio.eligibleExample(w.id()))
                lines.add(1,Text.literal(w.example()+(beginner()?" · "+w.englishExample():"")).formatted(Formatting.DARK_AQUA));
        });
    }

    static String teachingLevel(){
        String level=lesson.state.teachingLevel();
        return lesson.state.progress().attempts()==0 || level==null || level.isBlank()?opts.difficulty:level;
    }
    static int speechSpeed(){
        return opts.autoSpeed?Options.speedFor(teachingLevel()):opts.speed;
    }
    static boolean beginner(){
        return opts.difficulty.equals("gentle") || teachingLevel().equals("gentle");
    }
    static Word lookup(ItemStack stack){
        if(opts==null || lesson==null || stack.isEmpty() || stack.contains(DataComponentTypes.CUSTOM_NAME)
                || stack.contains(DataComponentTypes.ITEM_NAME)) return null;
        return items.get(Registries.ITEM.getId(stack.getItem()).toString());
    }
    static int level(Word w){
        if(opts.pins.contains(w.id())) return 1;
        return switch(opts.language){
            case "english" -> 0;
            case "both" -> 1;
            case "spanish" -> 2;
            default -> lesson.level(w.id());
        };
    }
    static void toggle(){
        opts.quiet=!opts.quiet;
        opts.save();
        Antonio.dismiss();
        MinecraftClient.getInstance().player.sendMessage(Text.literal(opts.quiet ?
                "Quiet · reminders paused" : "Antonio · reminders on"),true);
    }
    // Key bindings belong to the installation. Migrate the old unbound
    // default just once, even if the player creates several new saves.
    private static void migrateDismissKey(MinecraftClient c){
        var marker=Lessons.home.resolve("dismiss-key-migrated");
        try{
            java.nio.file.Files.createFile(marker);
        }catch(java.io.IOException ignored){return;}
        if(!opts.dismissKeyChecked && later.isUnbound() &&
                Arrays.stream(c.options.allKeys).noneMatch(k->k.matchesKey(GLFW.GLFW_KEY_H,0))){
            c.options.setKeyCode(later,later.getDefaultKey());
            KeyBinding.updateKeysByCode();
        }
    }
    private static void tick(MinecraftClient c){
        if(c.getServer()==null || !c.isInSingleplayer()){
            if(sessionServer==null && lesson==null)return;
            if(lesson!=null)lesson.close();
            sessionServer=null; Antonio.reset(); lesson=null; opts=null; remaining=0; pacing=new Pacing();
            return;
        }
        if(c.player==null)return;
        if(sessionServer!=c.getServer()){
            if(lesson!=null)lesson.close();
            sessionServer=c.getServer();
            Antonio.reset(); opts=null; remaining=0; pacing=new Pacing();
        }
        if(opts==null){
            opts=Options.forWorld(Lessons.home.resolve("settings"),
                    sessionServer.getSavePath(net.minecraft.util.WorldSavePath.ROOT));
            if(!opts.saveFailed)migrateDismissKey(c);
            lesson=new Lessons(opts.profile);
            if(!opts.saveFailed)Antonio.sync(true);
        }
        if(opts.saveFailed){
            if(remaining>0)Antonio.dismiss();
            while(phrases.wasPressed() || answer.wasPressed() || quiet.wasPressed() ||
                    replay.wasPressed() || settings.wasPressed() || later.wasPressed()){}
            return;
        }
        if(!opts.tutorialComplete){
            if(c.currentScreen==null && c.getOverlay()==null && c.player.isAlive())
                c.setScreen(new TutorialScreen());
            return;
        }
        while(quiet.wasPressed()) toggle();
        while(replay.wasPressed()) if(c.currentScreen==null) Antonio.replayLast();
        while(answer.wasPressed()) if(c.currentScreen==null) Antonio.respond();
        while(later.wasPressed()) Antonio.dismissMessage();
        while(settings.wasPressed()) c.setScreen(new SettingsScreen(c.currentScreen,opts));
        while(phrases.wasPressed()){
            if(c.currentScreen!=null) continue;
            c.setScreen(Antonio.card());
        }
        // Count visible gameplay ticks only. A menu or hidden HUD pauses the caption.
        boolean interrupt=c.currentScreen!=null || c.options.hudHidden;
        if(Antonio.onLifeTick(c,interrupt)) return;
        if(opts.quiet) Antonio.dismiss();
        else if(Antonio.interruptCaption(c)) Antonio.suspend();
        else if(!interrupt && !Antonio.restore() && remaining>0) remaining--;
        if(!opts.voice || opts.volume==0)Lessons.stopSpeech();
        // Movement, swimming and continuous mining don't interrupt a caption.
        boolean busy=interrupt || c.player.isUsingItem();
        if(Antonio.tick(c,busy)) return;
        var w=busy?null:lookup(c.player.getMainHandStack());
        // Pending questions suppress reviews, but leave unrelated examples available.
        String reviewId=lesson.pending()?"":pacing.review(lesson.state.due(),Antonio::eligibleExample);
        var prompt=pacing.tick(opts.quiet,busy || lesson.busy,
                !reviewId.isEmpty(),w!=null && level(w)>0,opts.reviewPace,opts.frequency);
        if(prompt==Pacing.Prompt.REVIEW){
            var review=words.get(reviewId);
            if(review!=null){
                pacing.reviewed(reviewId);
                show("proud","¿Repasamos?","Ready to review "+review.en()+"?");
                Antonio.captionTarget=review.id();
                Antonio.narrate("¿Repasamos?");
            }
        }else if(prompt==Pacing.Prompt.EXAMPLE){
            String id=pacing.topic(words.keySet(),lesson.state.priorityWords(),
                    w==null?"":w.id(),Antonio::eligibleExample);
            var topic=words.get(id);
            if(topic!=null)Antonio.example(topic);
        }
    }
    static void show(String expression,String line){
        show(expression,line,"");
    }
    static void show(String expression,String line,String footer){
        Antonio.captionTarget="";
        Antonio.hudSpeech=false;
        pose=expression;
        caption=footer.isEmpty()?line:footer+"\n"+line;
        remaining=opts.duration;
        pacing.captionShown();
        TutorHud.begin(line,footer);
    }
    private static void hud(DrawContext d){
        var client=MinecraftClient.getInstance();
        if(opts==null || client.options.hudHidden || client.currentScreen!=null || client.player==null)return;
        if(opts.saveFailed){
            TutorHud.drawStatus(d,"Antonio paused · Check save permissions");
            return;
        }
        if(opts.quiet)return;
        if(remaining>0){if(!Advancements.draw(d))TutorHud.draw(d);}
        else TutorHud.drawStatus(d,Antonio.statusLine());
    }
}
