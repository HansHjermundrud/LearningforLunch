package es.vecino;

import java.util.*;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.stat.Stats;
import static es.vecino.VecinoClient.*;

final class Antonio {
    record Line(String fact,String word,String es,String en) {}
    private static final Line[] lines={
        new Line("log","wood","He cortado madera","I chopped wood"),
        new Line("torch","torch","He puesto una antorcha","I placed a torch"),
        new Line("chest","chest","He abierto un cofre","I opened a chest"),
        new Line("bread","bread","He comido pan","I ate bread"),
        new Line("stone","stone","He picado piedra","I mined stone")
    };
    private static final ArrayList<Line> history=new ArrayList<>();
    static String translation="",connection="Offline",voiceStatus="Voice untested";
    private static int[] last;
    private static int ticks,safe,next,askAt,expires,combatUntil;
    private static boolean sampling;
    private static Line queued,practice;
    private static String displayed="";
    static void reset(){
        last=null; sampling=false;
        ticks=safe=next=askAt=expires=combatUntil=0;
        queued=practice=null;
        history.clear();
        translation=displayed="";
        connection="Offline"; voiceStatus="Voice untested";
    }
    static String phrase(){return history.isEmpty()?"":history.getFirst().es();}
    static Screen card(){return new PhraseCard(List.copyOf(history));}
    static String question(){
        var q=lesson.state.question();
        return q==null || q.isBlank()?lesson.state.message():q;
    }
    static void focus(){
        var c=MinecraftClient.getInstance();
        if(danger(c) || lesson.busy)return;
        if(!lesson.pending() && !lesson.state.due().isEmpty()){
            send("ask",lesson.state.due().getFirst(),"");
            return;
        }
        if(lesson.pending()){
            remaining=0;
            c.setScreen(new AnswerScreen());
        }
    }
    static boolean danger(MinecraftClient c){
        var p=c.player;
        if(p==null || !p.isAlive())return true;
        if(p.hurtTime>0 || p.getAttacker()!=null || p.isOnFire() || p.isSubmergedInWater()
                || p.fallDistance>2 || c.options.attackKey.isPressed() &&
                c.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult)
            combatUntil=ticks+120;
        return ticks<combatUntil || p.getHealth()<10;
    }
    // Only count completed actions recorded by the logical server.
    private static void sample(MinecraftClient c){
        var server=c.getServer();
        var id=c.player.getUuid();
        var active=lesson;
        sampling=true;
        server.execute(()->{
            var p=server.getPlayerManager().getPlayer(id);
            int[] totals=new int[lines.length];
            if(p!=null){
                var stats=p.getStatHandler();
                for(var b:Registries.BLOCK.iterateEntries(BlockTags.LOGS))
                    totals[0]+=stats.getStat(Stats.MINED.getOrCreateStat(b.value()));
                totals[1]=stats.getStat(Stats.USED.getOrCreateStat(Items.TORCH));
                totals[2]=stats.getStat(Stats.CUSTOM.getOrCreateStat(Stats.OPEN_CHEST));
                totals[3]=stats.getStat(Stats.USED.getOrCreateStat(Items.BREAD));
                totals[4]=stats.getStat(Stats.MINED.getOrCreateStat(Blocks.STONE));
            }
            c.execute(()->{
                if(lesson!=active)return;
                sampling=false;
                if(p==null || c.getServer()!=server)return;
                if(last!=null && !opts.quiet && opts.frequency>0 && ticks>=next &&
                        !active.pending() && !danger(c) && queued==null && practice==null){
                    for(int i=0;i<lines.length;i++) if(totals[i]>last[i]){
                        queued=lines[i]; expires=ticks+400; break;
                    }
                }
                last=totals;
            });
        });
    }
    static boolean tick(MinecraftClient c,boolean unsafe){
        ticks++;
        if(!sampling && (last==null || ticks%10==0)) sample(c);
        if(!opts.history && history.size()>1) history.subList(1,history.size()).clear();
        if(opts.quiet || opts.frequency==0 || danger(c) || opts.saveFailed){
            queued=practice=null;safe=0;return true;
        }
        if(queued!=null && ticks>expires) queued=null;
        if(unsafe){safe=0;return true;}
        if(++safe<5 || lesson.busy)return true;
        if(lesson.pending()){
            queued=practice=null;
            if(!displayed.equals(lesson.state.pending())){
                displayed=lesson.state.pending();
                connection=lesson.state.live()?"Live Codex":"Offline";
                show("listen",question()+"  ["+answer.getBoundKeyLocalizedText().getString()+"] · "+connection);
                remaining=Math.max(240,remaining);
            }
            return true;
        }
        if(queued!=null){
            var line=queued;queued=null;
            history.addFirst(line);
            if(history.size()>5)history.removeLast();
            show(opts.jokes && opts.personality.equals("playful")?"wink":"talk",line.es());
            translation=line.en();
            next=ticks+opts.frequency;
            practice=line;askAt=ticks+600;
            speak(line,opts.speed);
        }
        if(practice!=null && ticks>=askAt && !lesson.recent(practice.word())){
            var target=practice;practice=null;
            send("opportunity",target.word(),"",target.fact());
        }
        return remaining>0 || practice!=null;
    }
    static void send(String action,String word,String response){
        send(action,word,response,"");
    }
    private static void send(String action,String word,String response,String fact){
        if(lesson.busy || opts.saveFailed)return;
        var active=lesson;
        var c=MinecraftClient.getInstance();
        var server=c.getServer();
        var rev=active.state.rev();
        active.busy=true;
        active.request(action,word,response,opts.threshold,fact).whenComplete((reply,error)->c.execute(()->{
            active.busy=false;
            if(active!=lesson || c.getServer()!=server || rev!=active.state.rev())return;
            if(error!=null){
                connection="Offline";
                if(c.currentScreen instanceof AnswerScreen s)s.feedback="Offline. Reopen the world to sync.";
                else if(!opts.quiet)show("sorry","Lesson unavailable. Reopen the world to sync.");
                return;
            }
            String before=active.state.word();
            active.state=reply;
            if(action.equals("opportunity") || action.equals("answer"))
                connection=reply.live()?"Live Codex":"Offline";
            if(action.equals("ask") && active.pending() && c.currentScreen==null && !danger(c)){
                focus();
                return;
            }
            if(active.pending() && c.currentScreen instanceof AnswerScreen screen){
                screen.feedback=reply.message();
                return;
            }
            if(!active.pending() && !before.isBlank())active.expose(before);
            if(c.currentScreen instanceof AnswerScreen)c.setScreen(null);
            if(!active.pending() && !opts.quiet && !danger(c) && c.currentScreen==null)
                show(reply.result().equals("pass")?"yes":"explain",reply.message());
        }));
    }
    static void speak(Line line,int speed){
        if(lesson.pending())return;
        lesson.expose(line.word());
        if(opts.voice && !opts.quiet && opts.volume>0) audio(line.es(),speed);
    }
    static void audio(String phrase,int speed){
        var active=lesson;
        voiceStatus="Testing voice...";
        Lessons.invoke("voice",Map.of("action","speak","line",phrase,"speed",speed,"volume",opts.volume))
            .whenComplete((r,e)->MinecraftClient.getInstance().execute(()->{
                if(active==lesson)voiceStatus=e==null && r.has("spoken") && r.get("spoken").getAsBoolean()
                        ?"Spain Spanish ready":"Install es-ES speech, then Retry";
            }));
    }
    static void probe(){
        if(!opts.codex || lesson==null || lesson.busy || lesson.calls>=opts.budget)return;
        var active=lesson;
        active.calls++;active.busy=true;
        connection="Testing...";
        Lessons.invoke("codex_tutor",Map.of("action","probe","model","codex"))
            .whenComplete((r,e)->MinecraftClient.getInstance().execute(()->{
                active.busy=false;
                if(lesson==active)connection=e==null && r.has("live") && r.get("live").getAsBoolean()
                        ?"Live Codex":"Offline";
            }));
    }
    static void drawPhrase(DrawContext d,int x,int y,int size){
        var font=MinecraftClient.getInstance().textRenderer;
        int center=d.getScaledWindowWidth()/2,bottom=d.getScaledWindowHeight()-52;
        d.drawTexture(Vecino.id("textures/tutor/"+pose+".png"),x,y,size,size,0,0,512,512,512,512);
        int half=Math.max(font.getWidth(caption),font.getWidth(translation))/2+8;
        d.fill(center-half,bottom-29,center+half,bottom,0xd3172629);
        d.drawCenteredTextWithShadow(font,caption,center,bottom-25,0xffcc61);
        var m=d.getMatrices();
        m.push();m.translate(center,bottom-12,0);m.scale(.85f,.85f,1);
        d.drawCenteredTextWithShadow(font,translation,0,0,0xfff6dc);
        m.pop();
    }
}
