package es.vecino;

import java.util.*;
import net.minecraft.client.MinecraftClient;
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
    static String progress="";
    private static net.minecraft.client.resource.language.TranslationStorage spanish;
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
        progress=translation=displayed="";
        voiceStatus="Voice untested";
    }
    static String phrase(){return history.isEmpty()?"":history.getFirst().es();}
    private static boolean firstCraft(MinecraftClient client){
        var item=context.nextCraft();
        if(item==null)return false;
        var id=net.minecraft.registry.Registries.ITEM.getId(item);
        var word=Vecino.items.get(id.toString());
        if(word==null && spanish==null)
            spanish=net.minecraft.client.resource.language.TranslationStorage.load(
                    client.getResourceManager(),List.of("es_es"),false);
        String english=word==null?id.getPath().replace('_',' '):word.en();
        String es=word==null?spanish.get(item.getTranslationKey(),english):word.es();
        if(lesson.pending() && word!=null && lesson.state.word().equals(word.id())){
            show("cheer","First craft · "+english+"! Try your open question.");
            return true;
        }
        var line=new Line("craft",word==null?"":word.id(),es,english);
        history.addFirst(line);
        if(history.size()>5)history.removeLast();
        show("cheer","¡Primera vez! "+english+" → "+es);
        narrate(es);
        if(word!=null){
            lesson.expose(word.id());
            if(!lesson.pending() && practice==null && queued==null){
                practice=line;
                followUp=false;
                askAt=ticks+600;
            }
        }
        return true;
    }
    static String skill(String mode){
        return switch(mode){
            case "request" -> "Ask for it";
            case "explain" -> "Explain why";
            case "review" -> "Review";
            default -> "Recall";
        };
    }
    static String summary(Lessons.Progress p){
        if(p.attempts()==0)return "";
        var entry=Vecino.words.get(p.lastWord());
        String outcome=switch(p.lastResult()){
            case "pass" -> p.lastIndependent()?"Correct":"Correct with help";
            case "partial" -> "Partial";
            default -> "Needs practice";
        };
        return (entry==null?p.lastWord():entry.en())+" · "+outcome+" · Saved";
    }
    static void practiceNow(String target){
        if(lesson.busy || danger(MinecraftClient.getInstance()))return;
        if(lesson.pending()){focus();return;}
        practice=queued=null;
        followUp=false;
        MinecraftClient.getInstance().setScreen(null);
        show("think","Preparing a question…");
        send("opportunity",target,"","practice");
    }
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
        if(lesson.calls>=opts.budget)return "Visit limit reached ("+lesson.calls+"/"+opts.budget+
                "). Raise Call limit in Speech & Codex or rejoin the world.";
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
            // Explicit practice and follow-ups belong to the lesson, even while gathering other materials.
            if(!inFlight.isEmpty() && !inFlight.equals("practice") && !inFlight.equals(fact)){
                obsolete=true;
                lesson.cancelOpportunity();
            }
            if(ticks>=next && !lesson.busy && !lesson.pending() && practice==null){
                for(var line:lines) if(line.fact().equals(fact)){
                    queued=line;
                    expires=ticks+remaining+400;
                    break;
                }
            }
        }
        if(!opts.history && history.size()>1) history.subList(1,history.size()).clear();
        if(opts.quiet || opts.frequency==0 || danger(c) || opts.saveFailed){
            if(opts.quiet || opts.frequency==0)context.clearCrafts();
            if(!inFlight.isEmpty()){
                obsolete=true;
                lesson.cancelOpportunity();
            }
            queued=practice=null;safe=0;return true;
        }
        if(queued!=null && (c.currentScreen!=null || c.options.hudHidden))expires++;
        if(queued!=null && ticks>expires) queued=null;
        if(unsafe){safe=0;return true;}
        if(++safe<5 || lesson.busy)return true;
        if(remaining>0)return true;
        if(firstCraft(c))return true;
        if(lesson.pending()){
            queued=practice=null;
            if(!displayed.equals(lesson.state.pending())){
                displayed=lesson.state.pending();
                String source=skill(lesson.state.mode())+(lesson.state.live()?" · Live Codex":" · Offline");
                show("listen",question()+"  ["+answer.getBoundKeyLocalizedText().getString()+"] · "+source);
                narrate(question());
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
        if(practice!=null && ticks>=askAt && (followUp || !lesson.recent(practice.word()))){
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
                }else if(c.currentScreen instanceof AnswerScreen screen){
                    screen.showChat(reply.live(),reply.message());
                    if(reply.live())narrate(reply.message());
                }
                return;
            }
            String before=active.state.word();
            boolean transfer=action.equals("answer") && reply.live()
                    && !"explain".equals(active.state.mode()) && !active.state.mode().isBlank()
                    && opts.codex && opts.assessment && active.calls+2<=opts.budget;
            active.state=reply;
            if(action.equals("opportunity") && obsolete && active.pending()){
                // Preserve the durable question for R, suppress a stale pop-up.
                displayed=reply.pending();
                return;
            }
            if((action.equals("ask") || fact.equals("practice") && !followUp) && active.pending() && c.currentScreen==null && !danger(c)){
                displayed=reply.pending();
                focus();
                narrate(question());
                return;
            }
            if(fact.equals("practice") && !active.pending() && reply.message().isBlank()
                    && c.currentScreen==null && !opts.quiet && !danger(c)){
                show("think","This step needs live grading. Check Speech & Codex, then try Practice now.");
                return;
            }
            if(active.pending() && c.currentScreen instanceof AnswerScreen screen){
                screen.showFeedback(reply.message(),reply.clarify());
                narrate(reply.message());
                return;
            }
            if(!active.pending() && !before.isBlank() && !reply.result().isBlank()){
                progress=summary(reply.progress());
                if(!reply.independent() || !"pass".equals(reply.result()))active.expose(before);
            }
            if(transfer && !active.pending() && !opts.quiet && !danger(c) && !reply.result().isBlank()){
                var entry=Vecino.words.get(before);
                if(entry!=null && !"review".equals(reply.progress().nextMode())){
                    practice=new Line("practice",before,entry.es(),entry.en());
                    followUp=true;
                    // After a correction, let the revealed answer age out of the help window.
                    askAt=ticks+(active.recent(before)?600:140);
                }
            }
            if(c.currentScreen instanceof AnswerScreen)c.setScreen(null);
            if(!active.pending() && !reply.message().isBlank() && !opts.quiet && !danger(c) && c.currentScreen==null){
                show(reply.result().equals("pass")?(reply.independent()?"yes":"hint"):"explain",reply.result().isBlank()?reply.message():
                        progress+(practice!=null && followUp?" · Next: "+skill(reply.progress().nextMode()):"")+"\n"+reply.message());
                narrate(reply.message());
            }
        }));
    }
    static void speak(Line line,int speed){
        if(lesson.pending())return;
        lesson.expose(line.word());
        if(opts.voice && !opts.quiet && opts.volume>0) audio(line.es(),speed);
    }
    private static void narrate(String text){
        // Speak only the visible tutor line. Hearing a recall prompt never reveals its answer.
        if(opts.voice && !opts.quiet && opts.volume>0 && !text.isBlank())audio(text,opts.speed);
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
}
