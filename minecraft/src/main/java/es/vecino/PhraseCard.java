package es.vecino;

import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import static es.vecino.VecinoClient.*;

final class PhraseCard extends Screen {
    private final List<Antonio.Line> lines;
    private final List<ItemStack> pictures;
    private int index;
    private ButtonWidget talk,practice,repeat;
    private boolean openingPress;
    PhraseCard(List<Antonio.Line> lines){
        super(Text.literal("Antonio"));
        this.lines=lines;
        pictures=lines.stream().map(PhraseCard::picture).toList();
    }
    private static ItemStack picture(Antonio.Line line){
        // Prefer the item used in play. A vocabulary entry such as "wood"
        // can otherwise stand for several vanilla items or an action.
        var word=Vecino.words.get(line.word());
        String id=line.itemId();
        if((id==null || id.isBlank()) && word!=null)id=word.item();
        if(id!=null && !id.isBlank()){
            var key=Identifier.tryParse(id);
            if(key!=null){
                var stack=Registries.ITEM.get(key).getDefaultStack();
                if(!stack.isEmpty())return stack;
            }
        }
        return (switch(line.word()){
            case "wood" -> Items.OAK_LOG;
            case "tree","forest" -> Items.OAK_SAPLING;
            case "water","to_water_plants","thirst" -> Items.WATER_BUCKET;
            case "milk" -> Items.MILK_BUCKET;
            case "soup" -> Items.MUSHROOM_STEW;
            case "bottle","to_drink" -> Items.GLASS_BOTTLE;
            case "door","to_enter","to_close" -> Items.OAK_DOOR;
            case "window" -> Items.GLASS_PANE;
            case "to_exchange","to_buy","to_sell","to_pay","price" -> Items.EMERALD;
            case "village","to_hear" -> Items.BELL;
            case "farm","vegetable_garden","to_plant" -> Items.WHEAT_SEEDS;
            case "to_climb" -> Items.LADDER;
            case "to_swim" -> Items.TURTLE_HELMET;
            case "to_go","to_cross" -> Items.OAK_BOAT;
            case "to_carry" -> Items.SADDLE;
            case "to_return","where" -> Items.COMPASS;
            case "to_run","to_walk" -> Items.LEATHER_BOOTS;
            case "far","to_see","to_find","to_look_for" -> Items.SPYGLASS;
            case "danger","to_protect" -> Items.SHIELD;
            case "to_open","inside" -> Items.BARREL;
            case "to_sleep","to_rest" -> Items.RED_BED;
            case "to_eat","hunger" -> Items.BREAD;
            case "to_cook" -> Items.SMOKER;
            case "to_build","house" -> Items.BRICKS;
            case "to_repair" -> Items.ANVIL;
            case "to_fill","to_empty" -> Items.BUCKET;
            case "to_dig" -> Items.IRON_SHOVEL;
            case "mine","to_break" -> Items.IRON_PICKAXE;
            case "fire","heat" -> Items.CAMPFIRE;
            case "light" -> Items.LANTERN;
            case "cold" -> Items.SNOWBALL;
            case "to_wait","when" -> Items.CLOCK;
            default -> Items.BOOK;
        }).getDefaultStack();
    }
    ItemStack selectedItem(){
        // The player may have opened J before an asynchronous question arrived.
        return lesson.pending() || pictures.isEmpty()?ItemStack.EMPTY:pictures.get(index);
    }
    private void drawPhrase(DrawContext d,int cx,int cy){
        if(lesson.pending() || lines.isEmpty()){
            String hint=lesson.pending()?"Resume when you're ready":Antonio.canUndo()?"Card removed. Undo to restore.":"Practice earns progress. Chat is ungraded.";
            d.drawCenteredTextWithShadow(textRenderer,hint,cx,cy,0xfff8ea);
            return;
        }
        var line=lines.get(index);
        if(lines.size()>1)
            d.drawCenteredTextWithShadow(textRenderer,"‹ "+(index+1)+"/"+lines.size()+" ›",cx-110,cy-35,0xa4c3c9);
        d.fill(cx-130,cy-18,cx-90,cy+22,0xff426064);
        d.fill(cx-129,cy-17,cx-91,cy+21,0xff0b181c);
        var m=d.getMatrices();
        m.push();
        m.translate(cx-126,cy-14,0);
        m.scale(2,2,1);
        d.drawItem(selectedItem(),0,0);
        m.pop();

        // Keep the example and its translation together even at small GUI scales.
        var es=textRenderer.wrapLines(Text.literal(line.es()),212);
        var en=textRenderer.wrapLines(Text.literal(line.en()),212);
        int height=(es.size()+en.size())*10+2;
        float scale=Math.min(1f,42f/height);
        m.push();
        m.translate(cx-82,cy+2-height*scale/2,0);
        m.scale(scale,scale,1);
        int y=0;
        for(var row:es){
            d.drawTextWithShadow(textRenderer,row,0,y,0xfff8ea);
            y+=10;
        }
        y+=2;
        for(var row:en){
            d.drawTextWithShadow(textRenderer,row,0,y,0x9ee3d4);
            y+=10;
        }
        m.pop();
    }
    // Leave the vanilla movement tutorial clear of the visit counter.
    private int centerY(){return Math.min(height-105,Math.max(132,height/2));}
    @Override public boolean shouldPause(){return false;}
    @Override protected void init(){
        var binding=net.minecraft.client.util.InputUtil.fromTranslationKey(phrases.getBoundKeyTranslationKey());
        openingPress=binding.getCategory()==net.minecraft.client.util.InputUtil.Type.KEYSYM
                && binding.getCode()>=0 && GLFW.glfwGetKey(client.getWindow().getHandle(),binding.getCode())==GLFW.GLFW_PRESS;
        talk=addDrawableChild(ButtonWidget.builder(Text.literal("Ask Antonio"),button->Antonio.focus())
                .dimensions(width/2-130,centerY()+53,128,20).build());
        practice=addDrawableChild(ButtonWidget.builder(Text.literal("Practice now"),button->Antonio.practiceNow(target()))
                .dimensions(width/2+2,centerY()+53,128,20).build());
        practice.active=!lesson.pending() && !target().isEmpty();
        repeat=addDrawableChild(ButtonWidget.builder(Text.literal("Replay last"),button->Antonio.replayLast())
                .dimensions(width/2-130,centerY()+78,128,20).build());
        repeat.active=Antonio.canReplay();
        if(!Antonio.lastFeedback.isBlank() && !lesson.pending()){
            addDrawableChild(ButtonWidget.builder(Text.literal("Read feedback"),button->{
                if(!lesson.pending())client.setScreen(new FeedbackScreen(this,Antonio.lastFeedback));
            }).dimensions(width/2+2,centerY()+78,128,20).build());
        }
        var remove=addDrawableChild(ButtonWidget.builder(Text.literal("Remove"),button->{
            if(lesson.pending() || lesson.busy || lines.isEmpty())return;
            Antonio.removeCard(lines.get(index));
            client.setScreen(Antonio.card());
        }).dimensions(width/2+17,centerY()+30,62,20).build());
        remove.active=!lines.isEmpty() && !lesson.pending() && !lesson.busy;
        var undo=addDrawableChild(ButtonWidget.builder(Text.literal("Undo"),button->{
            Antonio.undoCard();
            client.setScreen(Antonio.card());
        }).dimensions(width/2+81,centerY()+30,49,20).build());
        undo.active=Antonio.canUndo() && !lesson.pending() && !lesson.busy;
        for(int i=0;i<2;i++){
            int speed=i==0?speechSpeed():-3;
            var b=ButtonWidget.builder(Text.literal(i==0?"Replay phrase":"Slow"),
                    button->Antonio.speak(lines.get(index),speed))
                    .dimensions(width/2-130+i*95,centerY()+30,i==0?93:50,20).build();
            b.active=!lines.isEmpty() && !lesson.pending() && opts.voice && !opts.quiet && opts.volume>0;
            addDrawableChild(b);
        }
    }
    private static boolean available(String id){
        return Vecino.words.containsKey(id) && !Antonio.hidden(id);
    }
    private String target(){
        if(!lines.isEmpty()){
            String selected=lines.get(index).word();
            return available(selected)?selected:"";
        }
        for(String id:lesson.state.due())if(available(id))return id;
        for(String id:lesson.state.priorityWords())if(available(id))return id;
        var p=lesson.state.progress();
        if(p.attempts()>0 && !p.nextMode().equals("review") && available(p.lastWord()))return p.lastWord();
        for(String id:Vecino.words.keySet())if(available(id) && lesson.level(id)==0)return id;
        for(String id:Vecino.words.keySet())if(available(id))return id;
        return "";
    }
    @Override public void tick(){
        if(lesson==null || client.player==null || !client.player.isAlive()){close();return;}
        repeat.active=Antonio.canReplay();
        talk.active=!lesson.busy && !Antonio.danger(client);
        practice.active=talk.active && !lesson.pending() && !target().isEmpty();
        talk.setMessage(Text.literal(lesson.pending()?"Resume question":"Ask Antonio"));
        if(lesson.pending())for(var child:children())if(child instanceof ButtonWidget b && b!=talk && b!=repeat)b.active=false;
    }
    @Override public boolean keyReleased(int key,int scan,int mods){
        if(phrases.matchesKey(key,scan)){openingPress=false;return true;}
        return super.keyReleased(key,scan,mods);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(phrases.matchesKey(key,scan)){if(!openingPress)close();return true;}
        if(replay.matchesKey(key,scan)){Antonio.replayLast();return true;}
        if(quiet.matchesKey(key,scan)){toggle();return true;}
        if(!lines.isEmpty() && (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT)){
            index=Math.floorMod(index+(key==GLFW.GLFW_KEY_LEFT?-1:1),lines.size());
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void render(DrawContext d,int x,int y,float delta){
        int cx=width/2,cy=centerY();
        var p=lesson.state.progress();
        d.fill(cx-142,cy-105,cx+142,cy+103,0xfa142326);
        String level=switch(teachingLevel()){case "gentle" -> "Beginner"; case "challenge" -> "Advanced"; default -> "Intermediate";};
        d.drawTextWithShadow(textRenderer,"Antonio · "+level,cx-130,cy-98,0xffce76);
        String visit="This visit "+p.visit()+" · "+lesson.state.due().size()+" due";
        d.drawTextWithShadow(textRenderer,visit,cx+130-textRenderer.getWidth(visit),cy-98,0x9ee3d4);
        d.fill(cx-130,cy-86,cx+130,cy-85,0xff426064);
        String[] labels={"Words tried","Unaided wins","With help"};
        int[] values={p.practiced(),p.independent(),p.assisted()};
        for(int i=0;i<3;i++){
            int column=cx+(i-1)*89;
            d.drawCenteredTextWithShadow(textRenderer,Integer.toString(values[i]),column,cy-81,0xfff8ea);
            d.drawCenteredTextWithShadow(textRenderer,labels[i],column,cy-69,0xa4c3c9);
        }
        d.fill(cx-130,cy-56,cx+130,cy-55,0xff426064);
        String summary=Antonio.progress.isBlank()?"Start with one word. Then use it.":Antonio.progress;
        d.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(summary,258),cx,cy-49,0x9ee3d4);
        var entry=Vecino.words.get(lesson.pending()?lesson.state.word():target());
        if(entry!=null)drawStep(d,cx,cy,entry,p);
        drawPhrase(d,cx,cy);
        for(var child:children())if(child instanceof ButtonWidget b)b.render(d,x,y,delta);
    }
    private void drawStep(DrawContext d,int cx,int cy,Vecino.Word entry,Lessons.Progress p){
        String step=lesson.pending()?"Resume · "+Antonio.skill(lesson.state.mode()):
                lesson.state.due().contains(entry.id())?"Review":entry.id().equals(p.lastWord())?
                Antonio.skill(p.nextMode()):"Recall";
        d.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(step+" · "+entry.en(),170),cx,cy-35,0xffce76);
        if(entry.id().equals(p.lastWord())){
            int completed=switch(p.nextMode()){
                case "request" -> 1;
                case "explain" -> 2;
                case "review" -> 3;
                default -> 0;
            };
            for(int i=0;i<3;i++){
                int x0=cx-58+40*i;
                d.fill(x0,cy-24,x0+36,cy-22,i<completed?0xff7cf2bc:0xff426064);
            }
        }
    }
}
