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
    private ButtonWidget talk,practice;
    private boolean openingPress;
    PhraseCard(List<Antonio.Line> lines){
        super(Text.literal("Antonio"));
        this.lines=lines;
    }
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        var binding=net.minecraft.client.util.InputUtil.fromTranslationKey(phrases.getBoundKeyTranslationKey());
        openingPress=binding.getCategory()==net.minecraft.client.util.InputUtil.Type.KEYSYM
                && binding.getCode()>=0 && GLFW.glfwGetKey(client.getWindow().getHandle(),binding.getCode())==GLFW.GLFW_PRESS;
        talk=addDrawableChild(ButtonWidget.builder(Text.literal("Ask Antonio"),button->Antonio.focus())
                .dimensions(width/2-130,height/2+53,128,20).build());
        practice=addDrawableChild(ButtonWidget.builder(Text.literal("Practice now"),button->Antonio.practiceNow(target()))
                .dimensions(width/2+2,height/2+53,128,20).build());
        if(!Antonio.lastFeedback.isBlank() && !lesson.pending()){
            addDrawableChild(ButtonWidget.builder(Text.literal("Read feedback"),button->{
                if(!lesson.pending())client.setScreen(new FeedbackScreen(this,Antonio.lastFeedback));
            }).dimensions(width/2-65,height/2+84,130,20).build());
        }
        for(int i=0;i<2;i++){
            int speed=i==0?opts.speed:-3;
            var b=ButtonWidget.builder(Text.literal(i==0?"Replay":"Slow"),
                    button->Antonio.speak(lines.get(index),speed))
                    .dimensions(width/2-130+i*132,height/2+30,128,20).build();
            b.active=!lines.isEmpty() && !lesson.pending() && opts.voice && !opts.quiet && opts.volume>0;
            addDrawableChild(b);
        }
    }
    private String target(){
        if(!lesson.state.due().isEmpty())return lesson.state.due().getFirst();
        if(!lines.isEmpty() && !lines.get(index).word().isBlank())return lines.get(index).word();
        var p=lesson.state.progress();
        if(p.attempts()>0 && !p.nextMode().equals("review"))return p.lastWord();
        for(String id:List.of("wood","torch","stone","bread","chest"))
            if(lesson.level(id)==0)return id;
        for(String id:Vecino.words.keySet())if(lesson.level(id)==0)return id;
        return "wood";
    }
    @Override public void tick(){
        if(lesson==null || client.player==null || !client.player.isAlive()){close();return;}
        talk.active=!lesson.busy && !Antonio.danger(client);
        practice.active=talk.active && !lesson.pending();
        talk.setMessage(Text.literal(lesson.pending()?"Resume question":"Ask Antonio"));
        if(lesson.pending())for(var child:children())if(child instanceof ButtonWidget b && b!=talk)b.active=false;
    }
    @Override public boolean keyReleased(int key,int scan,int mods){
        if(phrases.matchesKey(key,scan)){openingPress=false;return true;}
        return super.keyReleased(key,scan,mods);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(phrases.matchesKey(key,scan)){if(!openingPress)close();return true;}
        if(quiet.matchesKey(key,scan)){toggle();return true;}
        if(!lines.isEmpty() && (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT)){
            index=Math.floorMod(index+(key==GLFW.GLFW_KEY_LEFT?-1:1),lines.size());
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void render(DrawContext d,int x,int y,float delta){
        int cx=width/2,cy=height/2;
        var p=lesson.state.progress();
        d.fill(cx-142,cy-85,cx+142,cy+81,0xfa142326);
        d.drawTextWithShadow(textRenderer,"Antonio",cx-130,cy-76,0xffce76);
        String visit="This visit "+p.visit()+" · "+lesson.state.due().size()+" due";
        d.drawTextWithShadow(textRenderer,visit,cx+130-textRenderer.getWidth(visit),cy-76,0x9ee3d4);
        d.fill(cx-130,cy-62,cx+130,cy-61,0xff426064);
        String[] labels={"Words tried","Unaided wins","With help"};
        int[] values={p.practiced(),p.independent(),p.assisted()};
        for(int i=0;i<3;i++){
            int column=cx+(i-1)*89;
            d.drawCenteredTextWithShadow(textRenderer,Integer.toString(values[i]),column,cy-55,0xfff8ea);
            d.drawCenteredTextWithShadow(textRenderer,labels[i],column,cy-43,0xa4c3c9);
        }
        d.fill(cx-130,cy-29,cx+130,cy-28,0xff426064);
        String summary=Antonio.progress.isBlank()?"Start with one word. Then use it.":Antonio.progress;
        d.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(summary,258),cx,cy-22,0x9ee3d4);
        var entry=Vecino.words.get(lesson.pending()?lesson.state.word():target());
        String step=lesson.pending()?"Resume · "+Antonio.skill(lesson.state.mode()):
                !lesson.state.due().isEmpty()?"Review":entry.id().equals(p.lastWord())?
                Antonio.skill(p.nextMode()):"Recall";
        d.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(step+" · "+entry.en(),258),cx,cy-9,0xffce76);
        if(entry.id().equals(p.lastWord())){
            int completed=switch(p.nextMode()){
                case "request" -> 1;
                case "explain" -> 2;
                case "review" -> 3;
                default -> 0;
            };
            for(int i=0;i<3;i++){
                int x0=cx-58+40*i;
                d.fill(x0,cy+3,x0+36,cy+5,i<completed?0xff7cf2bc:0xff426064);
            }
        }
        String phrase=lesson.pending()?"Resume when you're ready":lines.isEmpty()?
                "Practice earns progress. Chat is ungraded.":lines.get(index).es()+" · "+lines.get(index).en();
        if(!lesson.pending() && lines.size()>1)phrase="‹ "+(index+1)+"/"+lines.size()+" ›  "+phrase;
        d.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(phrase,258),cx,cy+9,0xfff8ea);
        for(var child:children())if(child instanceof ButtonWidget b)b.render(d,x,y,delta);
    }
}
