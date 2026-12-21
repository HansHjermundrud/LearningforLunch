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
        later=bind("later",GLFW.GLFW_KEY_UNKNOWN);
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
        remaining=0;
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
            opts=Options.load(c.player.getUuid());
            lesson=new Lessons(opts.profile);
            var active=lesson;
            if(!opts.saveFailed){
                active.busy=true;
                active.request("sync","","",opts.threshold).whenComplete((reply,error)->c.execute(()->{
                    active.busy=false;
                    if(lesson==active && reply!=null) active.state=reply;
                }));
            }
        }
        while(quiet.wasPressed()) toggle();
        while(answer.wasPressed()) if(c.currentScreen==null) Antonio.focus();
        while(later.wasPressed()) remaining=0;
        while(settings.wasPressed()) c.setScreen(new SettingsScreen(c.currentScreen,opts));
        while(phrases.wasPressed()){
            if(c.currentScreen!=null) continue;
            remaining=0;
            c.setScreen(Antonio.card());
        }
        if(remaining>0) remaining--;
        boolean unsafe=c.currentScreen!=null || !c.player.isOnGround() || c.player.isUsingItem()
                || c.player.hurtTime>0 || c.player.isOnFire() || c.player.isSprinting()
                || c.options.attackKey.isPressed() || c.options.useKey.isPressed()
                || c.player.getHealth()<10 || c.player.getAttacker()!=null;
        if(unsafe || opts.quiet || Antonio.danger(c)) remaining=0;
        if(Antonio.tick(c,unsafe)) return;
        var w=unsafe?null:lookup(c.player.getMainHandStack());
        var prompt=pacing.tick(opts.quiet,unsafe || lesson.busy,lesson.pending(),
                !lesson.state.due().isEmpty(),w!=null && level(w)>0,opts.reviewPace,opts.frequency);
        switch(prompt){
            case REVIEW -> show("proud","A word from last time is ready to review. ["+
                    answer.getBoundKeyLocalizedText().getString()+"]");
            case EXAMPLE -> {
                lesson.expose(w.id());
                if(opts.personality.equals("playful") && opts.jokes && w.id().equals("torch")
                        && c.player.getMainHandStack().getCount()==1)
                    show("pout","¡La última antorcha! · Your last torch!");
                else show(opts.personality.equals("playful")?"wink":"talk",w.example());
            }
            default -> {}
        }
    }
    static void show(String expression,String line){
        Antonio.translation=""; pose=expression; caption=line; remaining=opts.duration;
    }
    private static void hud(DrawContext d){
        if(opts==null || remaining<=0 || opts.quiet || MinecraftClient.getInstance().options.hudHidden) return;
        var font=MinecraftClient.getInstance().textRenderer;
        int width=d.getScaledWindowWidth(),height=d.getScaledWindowHeight();
        int size=Math.min(opts.size,Math.min(width/4,height/3));
        int x=opts.left?6:width-size-6,y=height-size-52;
        if(!Antonio.translation.isEmpty()){
            Antonio.drawPhrase(d,x,y,size);
            return;
        }
        int wrap=Math.min(210,width-24);
        var lines=font.wrapLines(Text.literal(caption),wrap);
        int sx=opts.left?6:width-wrap-6,sy=Math.max(6,y-12*lines.size()-6);
        d.fill(sx-3,sy-3,sx+wrap+3,sy+12*lines.size(),0xe4172629);
        for(var line:lines){ d.drawTextWithShadow(font,line,sx,sy,0xfff0cc); sy+=12; }
        d.drawTexture(id("textures/tutor/"+pose+".png"),x,y,size,size,0,0,512,512,512,512);
    }
}
