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
    private String replySource="";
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
            replySource="";
            feedback=Antonio.chatUnavailable();
            return;
        }
        submitted=input.getText();
        replySource="";
        Antonio.send(chat?"chat":"answer","",value);
    }
    void showChat(boolean live,String message){
        replySource=live?"Live Codex":Antonio.status();
        feedback=message;
        if(live && input.getText().equals(submitted))input.setText("");
        setFocused(input);
    }
    void showFeedback(String message,boolean clarification){
        feedback=message;
        if(clarification && input.getText().equals(submitted)) input.setText("");
        setFocused(input);
    }
    @Override public void tick(){
        if(Antonio.danger(client) || active!=lesson || chat==active.pending())close();
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_ENTER && getFocused()==input){submit();return true;}
        return super.keyPressed(key,scan,mods);
    }
    private void drawChat(DrawContext d,int cx,int cy){
        String message=active.busy?"Thinking…":feedback;
        if(message.isEmpty()) message=Antonio.chatUnavailable();
        if(message.isEmpty()) message="Ask about Spanish, request a translation or get help.";
        var lines=textRenderer.wrapLines(Text.literal(message),260);
        int spacing=Math.clamp((cy-36)/Math.max(1,lines.size()),textRenderer.fontHeight,13);
        int top=Math.max(2,Math.min(cy-54,cy-36-lines.size()*spacing));
        int left=cx-130;
        d.fill(cx-144,top,cx+144,cy+64,0xfa142326);
        d.drawTextWithShadow(textRenderer,"Ask Antonio · Ungraded",left,top+10,0xffe2b0);
        if(!active.busy && !replySource.isEmpty()){
            int right=cx+130;
            int start=right-textRenderer.getWidth(replySource);
            d.drawTextWithShadow(textRenderer,replySource,start,top+10,0x9ee3d4);
        }
        d.fill(left,top+25,cx+130,top+26,0xff426064);
        beginText(d,left,top+34,cy+5,lines.size()*spacing);
        int lineY=0;
        for(var line:lines){
            d.drawTextWithShadow(textRenderer,line,0,lineY,0xfff8ea);
            lineY+=spacing;
        }
        d.getMatrices().pop();
    }
    private void beginText(DrawContext d,int left,int top,int bottom,int contentHeight){
        var matrices=d.getMatrices();
        matrices.push();
        matrices.translate(left,top,0);
        // Keep even unusually wide glyphs and multi-line help above the input.
        if(contentHeight>bottom-top){
            float scale=(float)(bottom-top)/contentHeight;
            matrices.scale(scale,scale,1);
        }
    }
    private void drawLesson(DrawContext d,int cx,int cy){
        var question=textRenderer.wrapLines(Text.literal(Antonio.question()),260);
        String help=active.busy?"Thinking…":feedback;
        var response=textRenderer.wrapLines(Text.literal(help),260);
        int count=question.size()+response.size();
        int spacing=Math.clamp((cy-24)/Math.max(1,count),9,13);
        int top=Math.max(2,Math.min(cy-68,cy-24-count*spacing));
        d.fill(cx-144,top,cx+144,cy+64,0xfa142326);
        d.drawTextWithShadow(textRenderer,Antonio.skill(active.state.mode()),cx-130,top+7,0xffce76);
        String source=active.state.live()?"Live Codex":"Offline practice";
        d.drawTextWithShadow(textRenderer,source,cx+130-textRenderer.getWidth(source),top+7,0x9ee3d4);
        beginText(d,cx-130,top+22,cy+5,count*spacing+4);
        int row=0;
        for(var line:question){
            d.drawTextWithShadow(textRenderer,line,0,row,0xfff8ea);
            row+=spacing;
        }
        row+=4;
        for(var line:response){
            d.drawTextWithShadow(textRenderer,line,0,row,0x9ee3d4);
            row+=spacing;
        }
        d.getMatrices().pop();
    }
    @Override public void render(DrawContext d,int x,int y,float delta){
        if(chat)drawChat(d,width/2,height/2);
        else drawLesson(d,width/2,height/2);
        for(var child:children())if(child instanceof net.minecraft.client.gui.Drawable w)w.render(d,x,y,delta);
    }
}
