package es.vecino;

import java.util.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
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
    static String translation="",voiceStatus="Voice untested";
    private static final GameplayContext context=new GameplayContext();
    private static int ticks,safe,next,askAt,expires,combatUntil;
    private static String inFlight="";
    private static boolean obsolete;
    private static Line queued,practice;
    private static boolean followUp;
    private static String displayed="";
    static void reset(){
        context.reset(); inFlight=""; obsolete=false;
        ticks=safe=next=askAt=expires=combatUntil=0;
        queued=practice=null; followUp=false;
        history.clear();
        translation=displayed="";
        voiceStatus="Voice untested";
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
        remaining=0;
        c.setScreen(new AnswerScreen());
    }
    static String chatUnavailable(){
        if(opts.saveFailed)return "Settings unavailable.";
        if(!opts.codex || !opts.assessment)return "Enable Codex and Send free text in Speech & Codex.";
        if(lesson.calls>=opts.budget)return "Codex request budget reached for this visit.";
        return "";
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
    static boolean tick(MinecraftClient c,boolean unsafe){
        ticks++;
        String fact=context.tick(c,ticks);
        if(!fact.isEmpty()){
            if(followUp && practice!=null && !practice.fact().equals(fact)) practice=null;
            if(!inFlight.isEmpty() && !inFlight.equals(fact)){
                obsolete=true;
                lesson.cancelOpportunity();
            }
            if(ticks>=next && !lesson.busy && !lesson.pending() && practice==null){
                for(var line:lines) if(line.fact().equals(fact)){
                    queued=line;
                    expires=ticks+400;
                    break;
                }
            }
        }
        if(!opts.history && history.size()>1) history.subList(1,history.size()).clear();
        if(opts.quiet || opts.frequency==0 || danger(c) || opts.saveFailed){
            if(!inFlight.isEmpty()){
                obsolete=true;
                lesson.cancelOpportunity();
            }
            queued=practice=null;safe=0;return true;
        }
        if(queued!=null && ticks>expires) queued=null;
        if(unsafe){safe=0;return true;}
        if(++safe<5 || lesson.busy)return true;
        if(lesson.pending()){
            queued=practice=null;
            if(!displayed.equals(lesson.state.pending())){
                displayed=lesson.state.pending();
                String source=lesson.state.live()?"Live Codex":"Offline fallback";
                show("listen",question()+"  ["+answer.getBoundKeyLocalizedText().getString()+"] · "+source);
                remaining=Math.max(240,remaining);
            }
            return true;
        }
        if(queued!=null){
            var line=queued;queued=null;
            next=ticks+opts.frequency;
            // Do not announce the answer before live recall.
            if(opts.codex && lesson.calls<opts.budget){
                send("opportunity",line.word(),"",line.fact());
                return true;
            }
            history.addFirst(line);
            if(history.size()>5)history.removeLast();
            show(opts.jokes && opts.personality.equals("playful")?"wink":"talk",line.es());
            translation=line.en();
            practice=line;followUp=false;askAt=ticks+600;
            speak(line,opts.speed);
        }
        if(practice!=null && followUp && (!opts.codex || !opts.assessment || lesson.calls+2>opts.budget))
            practice=null;
        if(practice!=null && ticks>=askAt && remaining==0 && !lesson.recent(practice.word())){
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
        if(action.equals("chat") && (lesson.pending() || !chatUnavailable().isEmpty()))return;
        var active=lesson;
        var c=MinecraftClient.getInstance();
        var server=c.getServer();
        var rev=active.state.rev();
        active.busy=true;
        active.context=context.recent();
        inFlight=fact;
        obsolete=false;
        active.request(action,word,response,opts.threshold,fact).whenComplete((reply,error)->c.execute(()->{
            active.busy=false;
            if(active!=lesson || c.getServer()!=server || rev!=active.state.rev())return;
            inFlight="";
            if(error!=null){
                if(c.currentScreen instanceof AnswerScreen s)s.feedback="Offline. Reopen the world to sync.";
                else if(!opts.quiet && !danger(c))show("sorry","Lesson unavailable. Reopen the world to sync.");
                return;
            }
            if(action.equals("chat")){
                if(!reply.pending().isBlank()){
                    active.state=reply;
                    if(c.currentScreen instanceof AnswerScreen)focus();
                }else if(c.currentScreen instanceof AnswerScreen screen)
                    screen.showChat(reply.live(),reply.message());
                return;
            }
            String before=active.state.word();
            boolean transfer=action.equals("answer") && active.state.live() && reply.live()
                    && !"explain".equals(active.state.mode()) && !active.state.mode().isBlank()
                    && opts.codex && opts.assessment && active.calls+2<=opts.budget;
            active.state=reply;
            if(action.equals("opportunity") && obsolete && active.pending()){
                // Preserve the durable question for R, suppress a stale pop-up.
                displayed=reply.pending();
                return;
            }
            if(action.equals("ask") && active.pending() && c.currentScreen==null && !danger(c)){
                focus();
                return;
            }
            if(active.pending() && c.currentScreen instanceof AnswerScreen screen){
                screen.feedback=reply.message();
                return;
            }
            if(!active.pending() && !before.isBlank())active.expose(before);
            if(transfer && !active.pending() && !opts.quiet && !danger(c) && !reply.result().isBlank()){
                for(var line:lines) if(line.word().equals(before)){
                    practice=line;
                    followUp=true;
                    askAt=ticks+600;
                    break;
                }
            }
            if(c.currentScreen instanceof AnswerScreen)c.setScreen(null);
            if(!active.pending() && !reply.message().isBlank() && !opts.quiet && !danger(c) && c.currentScreen==null)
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
    static String status(){
        if(lesson==null || !opts.codex)return "Offline fallback";
        return switch(lesson.status){
            case "live" -> "Live Codex";
            case "connecting" -> "Connecting";
            case "auth_required" -> "Authentication required";
            case "usage_limit" -> "Usage limit reached";
            case "connection_failure" -> "Connection failure";
            default -> "Offline fallback";
        };
    }
    static void probe(){
        if(!opts.codex || lesson==null || lesson.busy || lesson.calls>=opts.budget)return;
        var active=lesson;
        active.busy=true;
        active.testConnection().whenComplete((r,e)->MinecraftClient.getInstance().execute(()->active.busy=false));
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
