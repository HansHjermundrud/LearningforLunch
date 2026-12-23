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
    static KeyBinding phrases,quiet,later,settings,answer;

    static KeyBinding bind(String name,int key){
        return KeyBindingHelper.registerKeyBinding(new KeyBinding("key.vecino."+name,
                InputUtil.Type.KEYSYM,key,"category.vecino"));
    }
    public void onInitializeClient() {
        Vecino.loadWords();
        phrases=bind("phrases",GLFW.GLFW_KEY_J);
        answer=bind("answer",GLFW.GLFW_KEY_R);
        quiet=bind("quiet",GLFW.GLFW_KEY_K);
        later=bind("later",GLFW.GLFW_KEY_H);
        settings=bind("settings",GLFW.GLFW_KEY_UNKNOWN);
        ClientTickEvents.END_CLIENT_TICK.register(VecinoClient::tick);
        HudRenderCallback.EVENT.register((draw,delta)->hud(draw));
        ItemTooltipCallback.EVENT.register((stack,ctx,type,lines)->{
            var w=lookup(stack);
            if(w==null || lesson.pending() && lesson.state.word().equals(w.id())) return;
            if(level(w)>0 && !lines.isEmpty())
                lines.add(1,Text.literal(w.example()).formatted(Formatting.DARK_AQUA));
        });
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
    private static void tick(MinecraftClient c){
        if(c.player==null || c.getServer()==null || !c.isInSingleplayer()){
            if(lesson!=null)lesson.close();
            sessionServer=null; Antonio.reset(); lesson=null; opts=null; remaining=0; pacing=new Pacing();
            return;
        }
        if(sessionServer!=c.getServer()){
            if(lesson!=null)lesson.close();
            sessionServer=c.getServer();
            Antonio.reset(); opts=null; remaining=0; pacing=new Pacing();
        }
        if(opts==null){
            opts=Options.forWorld(Lessons.home.resolve("settings"),
                    sessionServer.getSavePath(net.minecraft.util.WorldSavePath.ROOT));
            // Older installs saved the former unbound default. Respect any later rebind or unbind.
            if(!opts.dismissKeyChecked && !opts.saveFailed){
                if(later.isUnbound() && Arrays.stream(c.options.allKeys).noneMatch(k->k.matchesKey(GLFW.GLFW_KEY_H,0))){
                    c.options.setKeyCode(later,later.getDefaultKey());
                    KeyBinding.updateKeysByCode();
                }
                opts.dismissKeyChecked=true;
                opts.save();
            }
            lesson=new Lessons(opts.profile);
            var active=lesson;
            if(!opts.saveFailed){
                active.busy=true;
                active.request("sync","","",opts.threshold).whenComplete((reply,error)->c.execute(()->{
                    active.busy=false;
                    if(lesson==active && reply!=null){
                        active.state=reply;
                        Antonio.progress=Antonio.summary(reply.progress());
                    }
                }));
            }
        }
        if(!opts.tutorialComplete && !opts.saveFailed){
            if(c.currentScreen==null && c.getOverlay()==null && c.player.isAlive())
                c.setScreen(new TutorialScreen());
            return;
        }
        while(quiet.wasPressed()) toggle();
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
        else if(Antonio.danger(c)) Antonio.suspend();
        else if(!interrupt && !Antonio.restore() && remaining>0) remaining--;
        if(!opts.voice || opts.volume==0)Lessons.stopSpeech();
        // Continuous mining is safe. Combat and dangerous falls are handled by danger().
        boolean busy=interrupt || c.player.isUsingItem();
        if(Antonio.tick(c,busy)) return;
        var w=busy?null:lookup(c.player.getMainHandStack());
        var prompt=pacing.tick(opts.quiet,busy || lesson.busy,lesson.pending(),
                !lesson.state.due().isEmpty(),w!=null && level(w)>0,opts.reviewPace,opts.frequency);
        switch(prompt){
            case REVIEW -> show("proud","A word from last time is ready to review. ["+
                    answer.getBoundKeyLocalizedText().getString()+"]");
            case EXAMPLE -> {
                lesson.expose(w.id());
                if(opts.personality.equals("playful") && opts.jokes && w.id().equals("torch")
                        && c.player.getMainHandStack().getCount()==1){
                    show("pout","¡La última antorcha! · Your last torch!");
                    Antonio.narrate("¡La última antorcha!");
                }else{
                    show(opts.personality.equals("playful")?"wink":"talk",w.example());
                    Antonio.narrate(w.example());
                }
            }
            default -> {}
        }
    }
    static void show(String expression,String line){
        show(expression,line,"");
    }
    static void show(String expression,String line,String footer){
        pose=expression;
        caption=footer.isEmpty()?line:footer+"\n"+line;
        remaining=opts.duration;
        pacing.captionShown();
        TutorHud.begin(line,footer);
    }
    private static void hud(DrawContext d){
        var client=MinecraftClient.getInstance();
        if(opts==null || opts.quiet || client.options.hudHidden || client.currentScreen!=null) return;
        if(remaining>0)TutorHud.draw(d);
        else TutorHud.drawStatus(d,Antonio.statusLine());
    }
}
