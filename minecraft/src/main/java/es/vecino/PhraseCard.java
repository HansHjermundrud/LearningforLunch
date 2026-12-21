package es.vecino;

import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import static es.vecino.VecinoClient.*;

final class PhraseCard extends Screen {
    private final List<Antonio.Line> lines;
    private int index;
    private ButtonWidget talk;
    PhraseCard(List<Antonio.Line> lines){
        super(Text.literal("Antonio"));
        this.lines=lines;
    }
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        talk=addDrawableChild(ButtonWidget.builder(Text.literal("Ask Antonio"),button->Antonio.focus())
                .dimensions(width/2-100,height/2+42,200,20).build());
        for(int i=0;i<2;i++){
            int speed=i==0?opts.speed:-3;
            var b=ButtonWidget.builder(Text.literal(i==0?"Replay":"Slow"),
                    button->Antonio.speak(lines.get(index),speed))
                    .dimensions(width/2-100+i*104,height/2+18,96,20).build();
            b.active=!lines.isEmpty() && !lesson.pending() && opts.voice && !opts.quiet && opts.volume>0;
            addDrawableChild(b);
        }
    }
    @Override public void tick(){
        if(Antonio.danger(client) || lesson==null){close();return;}
        talk.active=!lesson.busy;
        talk.setMessage(Text.literal(lesson.pending()?"Resume question":"Ask Antonio"));
        if(lesson.pending())for(var child:children())if(child instanceof ButtonWidget b && b!=talk)b.active=false;
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(phrases.matchesKey(key,scan)){close();return true;}
        if(quiet.matchesKey(key,scan)){toggle();close();return true;}
        if(!lines.isEmpty() && (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT)){
            index=Math.floorMod(index+(key==GLFW.GLFW_KEY_LEFT?-1:1),lines.size());
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void render(DrawContext d,int x,int y,float delta){
        int cx=width/2,cy=height/2;
        d.fill(cx-125,cy-55,cx+125,cy+69,0xee172629);
        boolean hide=lesson.pending() || lines.isEmpty();
        String title=lesson.pending()?"Your question is still open.":lines.isEmpty()?
                "Try chopping wood when it's safe.":lines.get(index).es();
        String subtitle=hide?"":lines.get(index).en();
        d.drawCenteredTextWithShadow(textRenderer,"Antonio"+(hide?"":"   ‹ "+(index+1)+" / "+lines.size()+" ›"),cx,cy-45,0xc4ddd8);
        d.drawCenteredTextWithShadow(textRenderer,title,cx,cy-26,0xffcc61);
        d.drawCenteredTextWithShadow(textRenderer,subtitle,cx,cy-10,0xffffff);
        for(var child:children())if(child instanceof ButtonWidget b)b.render(d,x,y,delta);
    }
}
