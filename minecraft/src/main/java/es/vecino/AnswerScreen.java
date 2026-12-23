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
    private final String questionId=active.state.pending();
    private TextFieldWidget input;
    private ButtonWidget replay,unknown;
    private boolean confirming;
    String feedback="";
    private String submitted="";
    private String replySource="";
    private final Portrait portrait=new Portrait();
    private String responseMood="sorry";
    private int textWidth(){return opts.hidePortrait?260:190;}
    private Text portraitLabel(){return Text.literal(opts.hidePortrait?"Show Antonio":"Hide Antonio");}
    AnswerScreen(){super(Text.literal(lesson.pending()?"Answer Antonio":"Ask Antonio"));}
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        String draft=input==null?"":input.getText();
        int x=width/2-130,y=centerY()+10;
        if(confirming){
            // Confirmation is on the opposite side from the first click.
            addDrawableChild(ButtonWidget.builder(Text.literal("Show answer"),button->{
                if(active!=lesson || active.busy || !questionId.equals(active.state.pending()))return;
                confirming=false;
                clearAndInit();
                Antonio.send("unknown","","");
            }).dimensions(x,y+25,128,20).build());
            setInitialFocus(addDrawableChild(ButtonWidget.builder(Text.literal("Keep trying"),button->{
                confirming=false;
                clearAndInit();
            }).dimensions(x+132,y+25,128,20).build()));
            return;
        }
        input=new TextFieldWidget(textRenderer,x,y,chat?260:176,20,Text.literal(chat?"Question":"Answer"));
        input.setMaxLength(120);input.setText(draft);
        addDrawableChild(input);setInitialFocus(input);
        if(!chat){
            unknown=addDrawableChild(ButtonWidget.builder(Text.literal("I don't know"),button->{
                if(active!=lesson || active.busy || !questionId.equals(active.state.pending()))return;
                confirming=true;
                clearAndInit();
            }).dimensions(x+180,y,80,20).build());
            unknown.active=!active.busy;
        }
        addDrawableChild(ButtonWidget.builder(Text.literal(chat?"Ask":"Answer"),b->submit())
            .dimensions(x,y+25,48,20).build());
        String review=chat?active.state.due().stream().filter(Antonio::eligibleExample).findFirst().orElse(""):"";
        if(!review.isEmpty())
            addDrawableChild(ButtonWidget.builder(Text.literal("Review"),b->{
                if(active!=lesson || active.busy || active.pending() || !Antonio.eligibleExample(review))return;
                close();
                Antonio.send("ask",review,"");
            }).dimensions(x+51,y+25,42,20).build());
        if(!chat && opts.hints)addDrawableChild(ButtonWidget.builder(Text.literal("Hint"),b->Antonio.send("hint","",""))
            .dimensions(x+51,y+25,42,20).build());
        replay=addDrawableChild(ButtonWidget.builder(Text.literal("Replay"),button->{
            if(canReplay()){
                portrait.react(feedback.isBlank()?"ready":responseMood);
                Antonio.audio(feedback.isBlank()?Antonio.question():feedback,speechSpeed());
            }
            setFocused(input);
        }).dimensions(x+96,y+25,43,20).build());
        replay.active=canReplay();
        addDrawableChild(ButtonWidget.builder(portraitLabel(),button->{
            opts.hidePortrait=!opts.hidePortrait;
            opts.save();
            button.setMessage(portraitLabel());
            setFocused(input);
        }).dimensions(x+142,y+25,75,20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Later"),b->close())
            .dimensions(x+220,y+25,40,20).build());
    }
    private boolean canReplay(){
        return active==lesson && !active.busy && opts.voice && !opts.quiet && opts.volume>0
            && (!chat || !feedback.isBlank());
    }
    private int centerY(){
        // Reserve the top tutorial row and keep health and hunger visible below the buttons.
        return Math.max(height/2,Math.min(151,height-116));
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
        responseMood=!live?"sorry":opts.jokes && opts.personality.equals("playful")?"wink":"talk";
        portrait.react(responseMood);
        replySource=live?"Live Codex":Antonio.status();
        feedback=message;
        if(live && input.getText().equals(submitted))input.setText("");
        setFocused(input);
    }
    void showFeedback(String message,boolean clarification){
        responseMood=clarification?"explain":"hint";
        portrait.react(responseMood);
        feedback=message;
        if(clarification && active.state.live() && input.getText().equals(submitted)) input.setText("");
        setFocused(input);
    }
    @Override public void tick(){
        if(Antonio.danger(client) || active!=lesson || !questionId.equals(active.state.pending())){close();return;}
        if(confirming)return;
        replay.active=canReplay();
        if(unknown!=null)unknown.active=!active.busy;
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(confirming && key==GLFW.GLFW_KEY_ESCAPE){
            confirming=false;
            clearAndInit();
            return true;
        }
        if(!confirming && key==GLFW.GLFW_KEY_ENTER && getFocused()==input){submit();return true;}
        return super.keyPressed(key,scan,mods);
    }
    /** A new reaction starts once per change, never once per frame or keystroke. */
    private static final class Portrait {
        private String mood="ready";
        private long since=System.nanoTime();
        void react(String next){
            mood=next;
            since=System.nanoTime();
        }
        void draw(DrawContext d,int x,int y,int size){
            double t=(System.nanoTime()-since)*1e-9;
            boolean waiting=mood.equals("waiting");
            String frame=Personality.frame(mood,t,opts.jokes,opts.personality);
            double lift=size*Personality.lift(mood,t,opts.personality);
            var m=d.getMatrices();
            m.push();
            m.translate(x,(float)(y-lift),0);
            m.scale(size/62f,size/62f,1);
            d.drawTexture(Vecino.id("textures/tutor/"+frame+".png"),0,0,62,62,0,0,512,512,512,512);
            if(waiting)for(int i=0;i<3;i++){
                int left=45+i*5;
                int top=4-(int)(2*Math.sin(t*6-i));
                d.fill(left,top,left+3,top+3,0xff9ee3d4);
            }
            m.pop();
        }
    }
    private void panel(DrawContext d,int cx,int cy,int top,String title,String source){
        d.fill(cx-144,top,cx+144,cy+64,0xfa142326);
        d.drawTextWithShadow(textRenderer,title,cx-130,top+9,0xffce76);
        d.drawTextWithShadow(textRenderer,source,cx+130-textRenderer.getWidth(source),top+9,0x9ee3d4);
        d.fill(cx-130,top+22,cx+130,top+23,0xff426064);
        if(opts.hidePortrait)return;
        String mood=feedback.isEmpty()?"ready":responseMood;
        boolean reacting=portrait.mood.equals(responseMood) && System.nanoTime()-portrait.since<2_000_000_000L;
        if(active.busy)mood="waiting";
        else if(!reacting && !input.getText().isEmpty())mood="typing";
        if(!mood.equals(portrait.mood))portrait.react(mood);
        int size=Math.min(62,cy-top-23);
        portrait.draw(d,cx-101-size/2,(top+25+cy+5-size)/2,size);
    }
    private void drawChat(DrawContext d,int cx,int cy){
        String message=active.busy?"Thinking…":feedback;
        if(message.isEmpty()) message=Antonio.chatUnavailable();
        if(message.isEmpty()) message="Ask about Spanish, request a translation or get help.";
        var lines=textRenderer.wrapLines(Text.literal(message),textWidth());
        int spacing=beginMessage(d,cx,cy,lines.size(),"Ask Antonio · Ungraded",active.busy?"":replySource);
        int lineY=0;
        for(var line:lines){
            d.drawTextWithShadow(textRenderer,line,0,lineY,0xfff8ea);
            lineY+=spacing;
        }
        d.getMatrices().pop();
    }
    private int beginMessage(DrawContext d,int cx,int cy,int count,String title,String source){
        int spacing=Math.clamp((cy-30)/Math.max(1,count),textRenderer.fontHeight,13);
        int content=count*spacing+4;
        // Two stacked vanilla notifications occupy the first 64 scaled pixels.
        int top=Math.max(Math.min(66,cy-84),Math.min(cy-87,cy-26-content));
        if(cy<150 && count<=4)top=66;
        spacing=Math.clamp((cy-top-27)/Math.max(1,count),textRenderer.fontHeight,13);
        content=count*spacing+4;
        panel(d,cx,cy,top,title,source);
        int y=Math.max(top+29,(top+29+cy+5-content)/2);
        beginText(d,cx+130-textWidth(),y,cy+5,content);
        return spacing;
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
        var question=textRenderer.wrapLines(Text.literal(Antonio.question()),textWidth());
        String help=active.busy?"Thinking…":feedback;
        var response=textRenderer.wrapLines(Text.literal(help),textWidth());
        int count=question.size()+response.size();
        String source=active.state.live()?"Live Codex":"Offline practice";
        int spacing=beginMessage(d,cx,cy,count,Antonio.skill(active.state.mode()),source);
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
        if(confirming){
            int cx=width/2,cy=centerY();
            d.fill(cx-144,cy-45,cx+144,cy+54,0xfa142326);
            d.drawCenteredTextWithShadow(textRenderer,"Record a missed answer?",cx,cy-33,0xffce76);
            d.drawCenteredTextWithShadow(textRenderer,"Antonio will show the answer and save",cx,cy-13,0xfff8ea);
            d.drawCenteredTextWithShadow(textRenderer,"this word for more practice.",cx,cy,0xfff8ea);
        }else if(chat)drawChat(d,width/2,centerY());
        else drawLesson(d,width/2,centerY());
        for(var child:children())if(child instanceof net.minecraft.client.gui.Drawable w)w.render(d,x,y,delta);
    }
}
