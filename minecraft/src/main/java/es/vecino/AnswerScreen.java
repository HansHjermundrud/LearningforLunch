package es.vecino;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import static es.vecino.VecinoClient.*;

final class AnswerScreen extends Screen {
    private final Lessons active=lesson;
    private TextFieldWidget input;
    String feedback="";
    AnswerScreen(){super(Text.literal("Answer Antonio"));}
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        String draft=input==null?"":input.getText();
        int x=width/2-130,y=height/2+10;
        input=new TextFieldWidget(textRenderer,x,y,260,20,Text.literal("Answer"));
        input.setMaxLength(120);input.setText(draft);
        addDrawableChild(input);setInitialFocus(input);
        addDrawableChild(ButtonWidget.builder(Text.literal("Answer"),b->submit())
            .dimensions(x,y+25,84,20).build());
        if(opts.hints)addDrawableChild(ButtonWidget.builder(Text.literal("Hint"),b->Antonio.send("hint","",""))
            .dimensions(x+88,y+25,84,20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Later"),b->close())
            .dimensions(x+176,y+25,84,20).build());
    }
    private void submit(){
        String value=input.getText().strip();
        if(!value.isEmpty())Antonio.send("answer","",value);
    }
    @Override public void tick(){
        if(Antonio.danger(client) || active!=lesson || !active.pending())close();
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_ENTER && getFocused()==input){submit();return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public void render(DrawContext d,int x,int y,float delta){
        int cx=width/2,cy=height/2;
        d.fill(cx-144,cy-77,cx+144,cy+64,0xee172629);
        int lineY=cy-66;
        for(String line:new String[]{Antonio.question(),active.busy?"Thinking…":feedback}){
            for(var wrapped:textRenderer.wrapLines(Text.literal(line),260)){
                if(lineY>cy-4) break;
                d.drawTextWithShadow(textRenderer,wrapped,cx-130,lineY,0xffe2b0);
                lineY+=10;
            }
        }
        for(var child:children())if(child instanceof net.minecraft.client.gui.Drawable w)w.render(d,x,y,delta);
    }
}
