package es.vecino;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import static es.vecino.VecinoClient.*;

/** A paused reading view. Never display an old solution alongside a new exercise. */
final class FeedbackScreen extends Screen {
    private final Screen parent;
    private final String message;

    FeedbackScreen(Screen parent,String message){
        super(Text.literal("Last feedback"));
        this.parent=parent;
        this.message=message;
    }
    @Override protected void init(){
        var replay=addDrawableChild(ButtonWidget.builder(Text.literal("Replay"),button->{
            if(!lesson.pending())Antonio.replayFeedback();
        }).dimensions(width/2-125,height/2+60,120,20).build());
        replay.active=opts.voice && !opts.quiet && opts.volume>0;
        addDrawableChild(ButtonWidget.builder(Text.literal("Back"),button->close())
                .dimensions(width/2+5,height/2+60,120,20).build());
    }
    @Override public void tick(){
        if(lesson==null || lesson.pending())client.setScreen(null);
    }
    @Override public void close(){client.setScreen(parent);}
    @Override public void render(DrawContext d,int x,int y,float delta){
        if(lesson==null || lesson.pending())return;
        int cx=width/2,cy=height/2;
        d.fill(cx-144,cy-94,cx+144,cy+92,0xfa142326);
        d.drawCenteredTextWithShadow(textRenderer,title,cx,cy-80,0xffce76);
        int row=cy-58;
        for(var line:textRenderer.wrapLines(Text.literal(message),260)){
            d.drawTextWithShadow(textRenderer,line,cx-130,row,0xfff8ea);
            row+=12;
        }
        for(var child:children())if(child instanceof ButtonWidget b)b.render(d,x,y,delta);
    }
}
