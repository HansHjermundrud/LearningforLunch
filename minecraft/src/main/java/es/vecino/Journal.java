package es.vecino;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.*;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.block.Blocks;
import java.util.*;
import static es.vecino.Vecino.*;
import static es.vecino.VecinoClient.*;

final class Journal extends Screen {
    private final Lessons active=lesson;
    private Village.Scene scene=Village.notice("");
    private String line="Face a bell to invite neighbours, or a local to talk. Ordinary trades still use right-click.";
    private String expression="ready",draft="",spoken="";
    private int x,y,index,turn,historyPage;
    private boolean archive;
    private static final String[] ARCHIVE={
        "Family letter · fiction\n‘Guardé tu carta en la caja del pan.’ I kept your letter in the bread tin.",
        "Context · Museo Reina Sofía\nDuring the Spanish Civil War, the bombing of Gernika in 1937 inspired Picasso’s Guernica.",
        "Context · Congreso de los Diputados\nAfter Franco’s dictatorship, Spain’s 1978 Constitution enshrined popular sovereignty.",
        "Family letter · fiction\n‘Hoy la leímos juntos.’ Today we read it together. No question this time."
    };
    private boolean studying,waiting;
    private TextFieldWidget field;
    private BlockPos bell;
    private final ArrayList<String> recent=new ArrayList<>();

    Journal(){super(Text.literal("De guiri a vecino"));}
    @Override public boolean shouldPause(){return false;}

    private void button(int col,int row,String label,Runnable action){
        var button=ButtonWidget.builder(Text.literal(label),b->action.run())
                .dimensions(x+8+96*col,y+101+row*22,92,20).build();
        addDrawableChild(button);
    }
    private void refresh(){
        if(client.currentScreen==this){ clearChildren(); init(); }
    }
    @Override protected void init(){
        x=width/2-150; y=height/2-98;
        if(client.crosshairTarget instanceof BlockHitResult hit &&
                client.world.getBlockState(hit.getBlockPos()).isOf(Blocks.BELL)) bell=hit.getBlockPos();
        if(opts.saveFailed) line="Settings unavailable. Restore your settings backup to reconnect your learner.";
        else if(!waiting && !active.busy){
            if(archive && opts.history) {
                line=ARCHIVE[historyPage];
                button(0,0,"Previous",()->{historyPage=Math.max(0,historyPage-1);refresh();});
                button(1,0,"Next",()->{historyPage=Math.min(ARCHIVE.length-1,historyPage+1);refresh();});
                button(2,0,"Back",()->{archive=false;back();});
            } else if(studying && active.pending()) answerControls();
            else if(studying) studyControls();
            else visitControls();
        }
        button(0,3,"Settings",()->client.setScreen(new SettingsScreen(this,opts)));
        button(1,3,opts.quiet?"Unquiet":"Quiet",()->{toggle();close();});
        button(2,3,"Later",this::close);
    }
    private Word selected(){return words.values().stream().skip(index).findFirst().orElseThrow();}
    private void studyControls(){
        Word w=selected();
        button(0,0,"‹ Previous",()->browse(-1));
        button(1,0,"Recall",()->request("ask",w.id()));
        button(2,0,"Next ›",()->browse(1));
        button(0,1,"Example",()->preview(w));
        button(1,1,"Hear slowly",()->{preview(w);speak(w.example(),-2);});
        button(2,1,"Back",this::back);
        button(0,2,"Review",this::review);
        button(1,2,"Sync",()->request("sync",""));
        button(2,2,"Pin both",()->{opts.pins.add(w.id());opts.save();line="Pinned in both languages.";});
    }
    private void browse(int delta){
        index=Math.floorMod(index+delta,words.size());
        line="Word "+(index+1)+" / "+words.size()+"   ·   "+selected().en();
        expression="think";refresh();
    }
    private void preview(Word w){
        line=w.en()+"  ·  "+w.es()+"\n"+w.example();
        expression="explain";
        active.exposed.add(w.id());
    }
    private void back(){
        studying=false;
        if(scene.local()!=null) say(false);
        else {line="Welcome back. What shall we do?";expression="talk";}
        refresh();
    }
    private void review(){
        if(active.state.due().isEmpty()){line="Nothing due. Enjoy the village.";expression="relief";return;}
        request("ask",active.state.due().getFirst());
    }
    private void answerControls(){
        field=new TextFieldWidget(textRenderer,x+9,y+101,282,18,Text.literal("Spanish answer"));
        field.setMaxLength(160);
        field.setText(draft);
        field.setChangedListener(s->draft=s);
        addDrawableChild(field);
        setInitialFocus(field);
        button(0,1,"Answer",this::submit);
        if(opts.hints) button(1,1,"Private clue",()->request("hint",""));
        button(2,1,"I don't know",()->request("unknown",""));
        button(0,2,"Back",this::back);
        button(1,2,"Sync",()->request("sync",""));
    }
    private void submit(){
        if(!draft.isBlank() && !active.busy) request("answer","");
    }
    private void visitControls(){
        var l=scene.local();
        if(l==null){
            if(bell!=null) button(0,0,"Invite here",()->world("invite",null,bell));
            else button(0,0,"Find village",()->world("locate",null,null));
            button(1,0,"Review",this::review);
            button(2,0,"Word book",()->{studying=true;browse(0);});
            button(0,1,"Locate bell",()->world("locate",null,null));
            button(1,1,"Sync",()->request("sync",""));
        } else {
            if(!scene.helped()) button(0,0,"Give ×"+l.count(),()->world("give",scene.actor(),null));
            else button(0,0,"Thanks",()->say(false));
            button(1,0,"English",()->{line=scene.helped()?l.thanks():l.en();});
            button(2,0,"Español",()->{say(true);speak(spoken,opts.speed);});
            if(opts.history)button(0,1,"Local story",()->{line=l.story();expression="listen";});
            if(opts.jokes)button(1,1,"Banter",this::joke);
            button(2,1,"Chat",this::chat);
            button(0,2,"Slow replay",()->{say(true);speak(spoken,-2);});
        }
        if(l==null && opts.history) button(0,2,"Letters",()->{archive=true;expression="listen";refresh();});
        button(1,2,active.pending()?"Resume":"Practise",()->request("ask",l==null?selected().id():l.word()));
        if(l!=null)button(2,2,"Antonio",()->{studying=true;browse(0);});
    }
    private void joke(){
        var l=scene.local();
        expression="laugh";line=l.joke();
        if(opts.theft && l.id().equals("thief")){
            line="Your imaginary purse! ... Here, have it back. I only wanted the recipe.";
            expression="shock";
        } else if(opts.tomatoes && l.id().equals("farmer")){
            line="Duck! A tomato sails past. The scarecrow gets a new nose.";expression="panic";
        } else if(opts.insults && scene.reputation()>=3){
            line="¡Qué despiste, guiri!  ·  "+line; expression="tease";
        }
    }
    private void say(boolean spanish){
        var l=scene.local();
        String en=scene.helped()?l.thanks():l.en(),es=scene.helped()?l.thanksEs():l.es();
        spoken=es;
        int stage=level(words.get(l.word()));
        if(opts.language.equals("auto") && !opts.pins.contains(l.word())){
            if(opts.difficulty.equals("gentle")) stage=1;
            if(opts.difficulty.equals("challenge")) stage=2;
        }
        line=spanish || stage==2 ? es : stage==1?en+"  ·  "+es:en;
        if(spanish || stage>0)active.exposed.add(l.word());
        expression=scene.helped()?"proud":"talk";
    }
    private void speak(String phrase,int speed){
        if(!opts.voice || opts.quiet){line=phrase+"  ·  Voice off";return;}
        Lessons.invoke("voice",Map.of("action","speak","line",phrase,"volume",opts.volume,"speed",speed));
    }
    private void chat(){
        var l=scene.local();
        String authored=scene.helped()?l.thanks():l.en();
        line=authored;
        if(opts.model.equals("off")){line=l.goal()+"  ·  "+authored;return;}
        int token=++turn;
        var context=Map.of("speaker",l,"scene","Village square, speaking to a learner",
                "memory",scene.helped()?"Completed my request":"No completed favour",
                "known",words.values().stream().filter(w->active.level(w.id())==2).limit(20).map(Word::es).toList(),
                "recent",List.copyOf(recent));
        recent.add(authored);
        if(recent.size()>3)recent.removeFirst();
        active.exposed.add(l.word());
        Lessons.invoke("voice",Map.of("action","talk","model",opts.model,"context",context,"line",authored))
                .thenAccept(reply->client.execute(()->{
                    if(current() && token==turn && !studying){
                        line=reply.get("line").getAsString();
                        expression=reply.get("expression").getAsString();
                    }
                }));
    }
    private boolean current(){return client.currentScreen==this && active==lesson;}
    void world(String action,UUID actor,BlockPos pos){
        var server=client.getServer();
        if(server==null || waiting || opts.saveFailed)return;
        UUID player=client.player.getUuid();
        waiting=true;refresh();
        server.execute(()->{
            var result=Village.interact(server,player,active.profile,actor,pos,action);
            client.execute(()->{
                waiting=false;
                if(!current())return;
                scene=result;
                if(scene.local()!=null) say(false);
                if(!scene.message().isBlank()) line=scene.message();
                refresh();
            });
        });
    }
    private void request(String action,String word){
        if(active.busy)return;
        turn++; studying=true; active.busy=true; refresh();
        var task=active.request(action,word,draft,opts.threshold);
        task.whenComplete((reply,error)->client.execute(()->{
            active.busy=false;
            if(active!=lesson)return;
            if(reply!=null)active.state=reply;
            if(!current())return;
            if(error!=null){line="Lesson unavailable. Sync to resume. You can keep playing.";expression="sorry";}
            else {
                line=reply.message().isBlank()?"Ready. Choose a word.":reply.message();
                expression=action.equals("hint")?"hint":active.pending()?"listen":
                        reply.independent()?"yes":reply.result().equals("pass")?"cheer":"explain";
                if(!active.pending())draft="";
            }
            refresh();
        }));
    }
    @Override public void tick(){
        if(active!=lesson || client.player==null || client.player.hurtTime>0){close();return;}
        if(scene.actor()!=null && client.world.getEntitiesByClass(net.minecraft.entity.passive.VillagerEntity.class,
                client.player.getBoundingBox().expand(6),e->scene.actor().equals(e.getUuid())).isEmpty()){close();return;}
        if(!waiting && !active.busy && children().size()==3 && !opts.saveFailed)refresh();
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(studying && active.pending() && key==257){submit();return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public void render(DrawContext d,int mouseX,int mouseY,float delta){
        d.fill(x,y,x+300,y+195,0xfa12262a);
        d.fill(x,y,x+4,y+195,0xffe69350);
        boolean local=scene.local()!=null && !studying;
        String name=local?scene.local().name()+" · "+scene.local().job()+"   ♥ "+scene.reputation():"Antonio   /   De guiri a vecino";
        d.drawTextWithShadow(textRenderer,name,x+10,y+9,0xffffc582);
        var lines=textRenderer.wrapLines(Text.literal(waiting || active.busy?"One moment…":line),193);
        int top=y+28;
        for(var row:lines.stream().limit(6).toList()){
            d.drawTextWithShadow(textRenderer,row,x+10,top,0xfff9f3dc);top+=11;
        }
        String path=local?"locals/"+scene.local().id():"tutor/"+expression;
        int px=local?32:512;
        int size=local?68:Math.min(opts.size,80);
        d.drawTexture(id("textures/"+path+".png"),x+248-size/2,y+94-size,size,size,0,0,px,px,px,px);
        for(var child:children()) if(child instanceof net.minecraft.client.gui.Drawable widget)
            widget.render(d,mouseX,mouseY,delta);
    }
}
