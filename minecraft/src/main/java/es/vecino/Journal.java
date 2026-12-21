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
    private boolean archive,searching;
    private String query="";
    private List<Word> matches=List.of();
    private static final String[] ARCHIVE={
        "Family letter · fiction\n‘Guardé tu carta en la caja del pan.’ I kept your letter in the bread tin.",
        "Context · Museo Reina Sofía\nDuring the Spanish Civil War, the bombing of Gernika in 1937 inspired Picasso’s Guernica.",
        "Context · Congreso de los Diputados\nAfter Franco’s dictatorship, Spain’s 1978 Constitution enshrined popular sovereignty.",
        "Family letter · fiction\n‘Hoy la leímos juntos.’ Today we read it together. No question this time."
    };
    private boolean studying,waiting;
    private TextFieldWidget field;
    private BlockPos bell,lantern;
    private final ArrayList<String> recent=new ArrayList<>();
    // The same concept can return in another setting. Selection never changes a grade.
    private static final Map<String,List<String>> TOPICS=Map.of(
        "mine_ines_01", List.of("coal","to_light","bread","iron_pickaxe","to_repair","cave","torch"),
        "farmer",List.of("wheat","torch","to_plant","apple","to_water_plants","bread","rain"),
        "guard",List.of("torch","north","left","to_protect","danger","bridge","night"),
        "baker",List.of("bread","three","to_bring","wheat","churros","apple","to_share"),
        "trader",List.of("market","how_much","to_buy","price","apple","to_exchange","coin"),
        "thief",List.of("bag","to_return","coin","to_hide","paper","left","street"),
        "potter",List.of("azulejo","fire","coal","to_repair","plate","to_build","water"),
        "musician",List.of("guitarra","to_hear","string","square","to_share","night","to_repeat"),
        "parody",List.of("paper","to_ask_for","to_repeat","to_wait","tomorrow","who","to_understand")
    );
    private String topic(){
        var local=scene.local();
        if(!scene.helped())return local.word();
        var choices=TOPICS.getOrDefault(local.id(),List.of("map","compass","to_return","market","bridge","to_follow","where"));
        return choices.stream().filter(active.state.due()::contains).findFirst()
                .orElse(choices.get(Math.floorMod(client.world.getTimeOfDay()/24000+local.seed(),choices.size())));
    }

    Journal(){super(Text.literal("De guiri a vecino"));}
    @Override public boolean shouldPause(){return false;}

    private void button(int col,int row,String label,Runnable action){
        var button=ButtonWidget.builder(Text.literal(label),b->{turn++; action.run();})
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
        if(client.crosshairTarget instanceof BlockHitResult hit &&
                client.world.getBlockState(hit.getBlockPos()).isOf(Blocks.LANTERN)) lantern=hit.getBlockPos();
        if(archive && !opts.history){ archive=false;line="Letters closed."; }
        if(opts.saveFailed) line="Settings unavailable. Restore your settings backup to reconnect your learner.";
        else if(!waiting && !active.busy){
            if(searching) searchControls();
            else if(archive && opts.history) {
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
    private void searchControls(){
        field=new TextFieldWidget(textRenderer,x+9,y+101,282,18,Text.literal("Find a word in English or Spanish"));
        field.setMaxLength(48);
        field.setText(query);
        field.setChangedListener(this::filter);
        addDrawableChild(field);
        setInitialFocus(field);
        filter(query);
        button(0,1,"Next match",()->{
            if(matches.isEmpty()) return;
            var rotated=new ArrayList<>(matches);
            Collections.rotate(rotated,-1);
            matches=rotated;
            describeMatch();
        });
        button(1,1,"Select",()->{
            if(matches.isEmpty())return;
            index=new ArrayList<>(words.values()).indexOf(matches.getFirst());
            searching=false;studying=true;browse(0);
        });
        button(2,1,"Back",()->{searching=false;back();});
    }
    private void filter(String value){
        query=value;
        String q=value.strip().toLowerCase(Locale.ROOT);
        matches=words.values().stream().filter(w->w.en().toLowerCase(Locale.ROOT).contains(q)
                || w.es().toLowerCase(Locale.ROOT).contains(q)
                || Arrays.stream(w.aliases()).anyMatch(a->a.toLowerCase(Locale.ROOT).contains(q))).toList();
        describeMatch();
    }
    private void describeMatch(){
        if(matches.isEmpty()){line="No match. Try another spelling.";expression="confused";return;}
        var w=matches.getFirst();
        line=matches.size()+" matches  ·  "+w.en()+"\nType in English or Spanish.";
        if(!query.isBlank() && !w.en().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))
            active.exposed.add(w.id());
        expression="think";
    }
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
    private void book(){
        if(active.pending())request("sync","");
        else {studying=true;browse(0);}
    }
    private void visitControls(){
        var l=scene.local();
        if(l==null){
            if(bell!=null) button(0,0,"Invite here",()->world("invite",null,bell));
            else if(lantern!=null)button(0,0,"Call Inés",()->world("mine",null,lantern));
            else button(0,0,"Mine",()->line="Face a lantern at your mine and open the journal to invite Inés.");
            button(1,0,"Review",this::review);
            button(2,0,"Word book",this::book);
            if(!active.pending()) button(2,1,"Find word",()->{searching=true;refresh();});
            var held=lookup(client.player.getMainHandStack());
            if(held!=null && !active.pending()) button(2,2,"In hand",()->{
                index=new ArrayList<>(words.values()).indexOf(held);book();
            });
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
        button(1,2,active.pending()?"Resume":"Practise",()->request("ask",l==null?selected().id():topic()));
        if(l!=null)button(2,2,"Antonio",this::book);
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
        line=spanish || stage==2 ? es : stage==1?en+"\n"+es:en;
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
        if(scene.helped()){
            var w=words.get(topic());
            authored=scene.reputation()>=6?"We saved you a seat at the fiesta! ":
                    scene.reputation()>=3?"Come sit with us. ":"Good to see you again. ";
            if(level(w)>0){
                authored+=w.example();
                active.exposed.add(w.id());
            } else authored+="Today’s word is “"+w.en()+"”. Ask Antonio if you fancy trying it.";
        }
        line=authored;
        if(opts.model.equals("off") || opts.quiet)return;
        int token=++turn;
        var context=Map.of("speaker",l,"scene","Speaking to a "+opts.difficulty+" learner in the Overworld. Goal: "+l.goal(),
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
        if(!active.pending() && words.containsKey(word)) index=new ArrayList<>(words.keySet()).indexOf(word);
        turn++; studying=true; active.busy=true; refresh();
        var task=active.request(action,word,draft,opts.threshold);
        task.whenComplete((reply,error)->client.execute(()->{
            active.busy=false;
            if(active!=lesson)return;
            if(reply!=null){
                active.state=reply;
                if(reply.pending().isEmpty() && !reply.result().isBlank()) active.exposed.add(selected().id());
                if(!reply.word().isBlank() && words.containsKey(reply.word()))
                    index=new ArrayList<>(words.keySet()).indexOf(reply.word());
            }
            if(!current())return;
            if(error!=null){line="Lesson unavailable. Sync to resume. You can keep playing.";expression="sorry";}
            else {
                line=reply.message().isBlank()?"Ready. Choose a word.":reply.message();
                if(active.pending() && !action.equals("ask") && !action.equals("sync"))
                    line="How do you say "+selected().en()+" in Spanish?\n"+line;
                expression=action.equals("hint")?"hint":active.pending()?"listen":
                        !reply.result().equals("pass")?"explain":reply.independent()?"yes":"proud";
                if(!active.pending()){
                    draft="";
                    if(reply.result().equals("pass")){
                        if(reply.independent() && active.level(selected().id())==2) expression="cheer";
                        else if(!reply.independent()) expression="explain";
                    }
                }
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
        if(studying && active.pending() && getFocused()==field && key==257){submit();return true;}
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
