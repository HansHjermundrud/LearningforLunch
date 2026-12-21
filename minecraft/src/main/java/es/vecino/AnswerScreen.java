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
    private final boolean chat=!active.pending();
    private TextFieldWidget input;
    String feedback="";
    private String submitted="";
    AnswerScreen(){super(Text.literal(lesson.pending()?"Answer Antonio":"Ask Antonio"));}
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        String draft=input==null?"":input.getText();
        int x=width/2-130,y=height/2+10;
        input=new TextFieldWidget(textRenderer,x,y,260,20,Text.literal(chat?"Question":"Answer"));
        input.setMaxLength(120);input.setText(draft);
        addDrawableChild(input);setInitialFocus(input);
        addDrawableChild(ButtonWidget.builder(Text.literal(chat?"Ask":"Answer"),b->submit())
            .dimensions(x,y+25,84,20).build());
        if(chat && !active.state.due().isEmpty())
            addDrawableChild(ButtonWidget.builder(Text.literal("Review"),b->{
                if(active.busy)return;
                close();
                Antonio.send("ask",active.state.due().getFirst(),"");
            }).dimensions(x+88,y+25,84,20).build());
        if(!chat && opts.hints)addDrawableChild(ButtonWidget.builder(Text.literal("Hint"),b->Antonio.send("hint","",""))
            .dimensions(x+88,y+25,84,20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Later"),b->close())
            .dimensions(x+176,y+25,84,20).build());
    }
    private void submit(){
        String value=input.getText().strip();
        if(value.isEmpty() || active.busy)return;
        if(chat && !Antonio.chatUnavailable().isEmpty()){
            feedback=Antonio.chatUnavailable();
            return;
        }
        submitted=input.getText();
        Antonio.send(chat?"chat":"answer","",value);
    }
    void showChat(boolean live,String message){
        feedback=live?"Live Codex · "+message:Antonio.status()+" · "+message;
        if(live && input.getText().equals(submitted))input.setText("");
        setFocused(input);
    }
    @Override public void tick(){
        if(Antonio.danger(client) || active!=lesson || chat==active.pending())close();
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_ENTER && getFocused()==input){submit();return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public void render(DrawContext d,int x,int y,float delta){
        int cx=width/2,cy=height/2;
        d.fill(cx-144,cy-77,cx+144,cy+64,0xee172629);
        int lineY=cy-66;
        String heading=chat?"Ask Antonio · Spanish, translations or help":Antonio.question();
        if(chat && feedback.isEmpty() && !active.busy && !Antonio.chatUnavailable().isEmpty())
            heading=Antonio.chatUnavailable();
        if(chat && !feedback.isEmpty() && !active.busy)heading="Ask Antonio";
        for(String line:new String[]{heading,active.busy?"Thinking…":feedback}){
            for(var wrapped:textRenderer.wrapLines(Text.literal(line),260)){
                if(lineY>cy-4) break;
                d.drawTextWithShadow(textRenderer,wrapped,cx-130,lineY,0xffe2b0);
                lineY+=10;
            }
        }
        for(var child:children())if(child instanceof net.minecraft.client.gui.Drawable w)w.render(d,x,y,delta);
    }
}
