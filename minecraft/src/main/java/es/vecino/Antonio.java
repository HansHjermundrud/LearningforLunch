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
    static String voiceStatus="Voice untested";
    static String progress="", lastFeedback="";
    private static net.minecraft.client.resource.language.TranslationStorage spanish;
    private static final GameplayContext context=new GameplayContext();
    private static int ticks,safe,askAt,expires,combatUntil,started;
    private static int lastTopic;
    private static int resumeTicks;
    private static boolean dismissed;
    private static int speechId;
    private static String inFlight="";
    private static boolean obsolete;
    private static Line queued,practice;
    private static boolean followUp;
    private static String displayed="";
    private static int suspended, deaths;
    private static boolean respawning;
    private static final String[][] comebacks={
        {"¡Otra vez en casa! ¿Taxi gratis?", "Back home again! Free taxi?"},
        {"¿Otra siesta? ¡Arriba!", "Another nap? Up you get!"},
        {"¡Buen viaje! ¿Y tu equipaje?", "Nice trip! Where’s your luggage?"}
    };
    static boolean onLifeTick(MinecraftClient c,boolean interrupted){
        if(!c.player.isAlive()){
            if(!respawning){
                respawning=true;
                dismissMessage();
                queued=practice=null;
                displayed="";
                safe=combatUntil=0;
            }
            return true;
        }
        if(!respawning || interrupted || danger(c))return false;
        respawning=false;
        if(opts.quiet || opts.frequency==0 || !opts.jokes || opts.personality.equals("calm")
                || opts.saveFailed || remaining>0)return false;
        var line=comebacks[deaths++ % comebacks.length];
        show("tease",line[0],line[1]);
        narrate(line[0]);
        return true;
    }
    static void suspend(){
        Lessons.stopSpeech();
        if(remaining<=0)return;
        suspended=remaining;
        remaining=0;
    }
    static boolean restore(){
        if(suspended==0)return false;
        remaining=suspended;
        suspended=0;
        return true;
    }
    static void reset(){
        suspended=deaths=0;
        respawning=false;
        context.reset(); inFlight=""; obsolete=false;
        Lessons.stopSpeech();
        ticks=safe=askAt=expires=combatUntil=resumeTicks=0;
        lastTopic=-12000;
        dismissed=false;
        queued=practice=null; followUp=false;
        history.clear();
        lastFeedback=progress=displayed="";
        voiceStatus="Voice untested";
    }
    static String phrase(){return history.isEmpty()?"":history.getFirst().es();}
    private static Line craftLine(MinecraftClient client,net.minecraft.item.Item item){
        var id=net.minecraft.registry.Registries.ITEM.getId(item);
        var word=Vecino.items.get(id.toString());
        if(word==null && spanish==null)
            spanish=net.minecraft.client.resource.language.TranslationStorage.load(
                    client.getResourceManager(),List.of("es_es"),false);
        String english=word==null?id.getPath().replace('_',' '):word.en();
        String es=word==null?spanish.get(item.getTranslationKey(),english):word.es();
        return new Line("craft",word==null?"":word.id(),es,english);
    }
    private static void remember(Line line){
        history.addFirst(line);
        if(history.size()>5)history.removeLast();
    }
    private static boolean firstCraft(MinecraftClient client){
        var pairs=new StringJoiner("\n");
        var spoken=new StringJoiner(". ");
        int count=0;
        for(var item=context.nextCraft();item!=null;item=context.nextCraft()){
            var line=craftLine(client,item);
            if(lesson.pending() && line.word().equals(lesson.state.word())){
                pairs.add(line.en()+" · Try your open question");
                continue;
            }
            remember(line);
            if(++count>3)continue;
            pairs.add(line.en()+" → "+line.es());
            spoken.add(line.es());
            if(line.word().isEmpty())continue;
            lesson.expose(line.word());
            if(!lesson.pending() && practice==null && queued==null){
                practice=line;
                followUp=false;
                askAt=ticks+600;
            }
        }
        if(pairs.length()==0)return false;
        if(count>3)pairs.add("+"+(count-3)+" more crafted");
        show("cheer",pairs.toString());
        narrate(spoken.toString());
        return true;
    }
    static void dismiss(){
        suspended=remaining=resumeTicks=0;
        dismissed=true;
        Lessons.stopSpeech();
    }
    static void dismissMessage(){
        dismiss();
        if(!inFlight.isEmpty()){
            obsolete=true;
            lesson.cancelOpportunity();
        }
    }
    static String statusLine(){
        if(dismissed || opts.frequency==0 || safe<5)return "";
        if(lesson.busy && !inFlight.isEmpty() && !obsolete && ticks-started>=30)return "Antonio is thinking…";
        if(resumeTicks>0 && lesson.pending())return "["+answer.getBoundKeyLocalizedText().getString()+"] Resume";
        return "";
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
    static boolean canAdvance(){
        return remaining>0 && pose.equals("yes") && followUp && practice!=null && !lesson.busy
                && opts.codex && opts.assessment && !lesson.recent(practice.word());
    }
    static void respond(){
        if(canAdvance()){
            // The player chose to continue early. Keep the next question on the HUD.
            dismiss();
            askAt=ticks;
        }else focus();
    }
    static void focus(){
        var c=MinecraftClient.getInstance();
        if(danger(c) || lesson.busy)return;
        suspended=remaining=0;
        resumeTicks=0;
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
            if(Pacing.canQueue(ticks-lastTopic,opts.frequency) && inFlight.isEmpty() && practice==null){
                for(var line:lines) if(line.fact().equals(fact)){
                    if(lesson.pending() && line.word().equals(lesson.state.word()))break;
                    queued=line;
                    expires=ticks+remaining+400;
                    break;
                }
            }
        }
        if(!opts.history && history.size()>1) history.subList(1,history.size()).clear();
        if(opts.quiet || opts.frequency==0 || danger(c) || opts.saveFailed){
            if(opts.quiet || opts.frequency==0)context.clearCrafts();
            if(!inFlight.isEmpty() && (!inFlight.equals("practice") || followUp || danger(c) || opts.saveFailed)){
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
        if(resumeTicks>0)resumeTicks--;
        if(lesson.pending() && !displayed.equals(lesson.state.pending())){
            queued=practice=null;
            displayed=lesson.state.pending();
            lastTopic=ticks;
            dismissed=false;
            resumeTicks=600;
            String source=skill(lesson.state.mode())+(lesson.state.live()?" · Live Codex":" · Offline");
            show("listen",question(),source);
            narrate(question());
            return true;
        }
        if(practice!=null && followUp && (!opts.codex || !opts.assessment || lesson.calls+2>opts.budget))
            practice=null;
        if(!lesson.pending() && practice!=null && ticks>=askAt && (followUp || !lesson.recent(practice.word()))){
            var target=practice;practice=null;
            send("opportunity",target.word(),"",target.fact());
            return true;
        }
        if(firstCraft(c))return true;
        if(queued!=null && ticks-lastTopic>=opts.frequency){
            var line=queued;queued=null;
            lastTopic=ticks;
            if(lesson.pending()){
                // A different action can teach a phrase without replacing the open exercise.
                remember(line);
                show("talk",line.es(),line.en());
                narrate(line.es());
                return true;
            }
            // Do not announce the answer before live recall.
            if(opts.codex && lesson.calls<opts.budget){
                send("opportunity",line.word(),"",line.fact());
                return true;
            }
            remember(line);
            show(opts.jokes && opts.personality.equals("playful")?"wink":"talk",line.es(),line.en());
            practice=line;followUp=false;askAt=ticks+600;
            speak(line,opts.speed);
        }
        return remaining>0 || lesson.pending() || practice!=null || queued!=null;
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
        started=ticks;
        dismissed=false;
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
            if(action.equals("opportunity") && obsolete){
                // Preserve the durable question for R, suppress a stale pop-up.
                if(active.pending())displayed=reply.pending();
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
                lastTopic=ticks;
                progress=summary(reply.progress());
                if(!reply.independent() || !"pass".equals(reply.result()))active.expose(before);
            }
            if(transfer && !active.pending() && !opts.quiet && !danger(c) && !reply.result().isBlank()){
                var entry=Vecino.words.get(before);
                if(entry!=null && !"review".equals(reply.progress().nextMode())){
                    practice=new Line("practice",before,entry.es(),entry.en());
                    followUp=true;
                    // After a correction, let the revealed answer age out of the help window.
                    askAt=ticks+Math.max(active.recent(before)?600:0,opts.duration+100);
                }
            }
            if(c.currentScreen instanceof AnswerScreen)c.setScreen(null);
            if(!active.pending() && !reply.message().isBlank()){
                String footer=reply.result().isBlank()?"":progress;
                if(practice!=null && followUp)footer+=" · Next: "+skill(reply.progress().nextMode());
                String message=reply.message();
                var model=Vecino.words.get(before);
                if(model!=null && !reply.result().isBlank()){
                    remember(new Line("practice",before,model.example(),model.en()));
                    if(!message.contains(model.example()))message+="\n"+model.example();
                }
                if(!reply.result().isBlank())lastFeedback=message;
                if(opts.quiet || danger(c) || c.currentScreen!=null)return;
                show(reply.result().equals("pass")?(reply.independent()?"yes":"hint"):"explain",message,footer);
                narrate(message);
            }
        }));
    }
    static void speak(Line line,int speed){
        if(lesson.pending())return;
        lesson.expose(line.word());
        if(opts.voice && !opts.quiet && opts.volume>0) audio(line.es(),speed);
    }
    static void narrate(String text){
        // Speak only the visible tutor line. Hearing a recall prompt never reveals its answer.
        if(opts.voice && !opts.quiet && opts.volume>0 && !text.isBlank())audio(text,opts.speed);
    }
    static void audio(String phrase,int speed){
        var active=lesson;
        int id=++speechId;
        voiceStatus="Testing voice...";
        Lessons.invoke("voice",Map.of("action","speak","line",phrase,"speed",speed,"volume",opts.volume))
            .whenComplete((r,e)->MinecraftClient.getInstance().execute(()->{
                if(active!=lesson || speechId!=id)return;
                if(r!=null && r.has("cancelled")){
                    voiceStatus="Speech stopped";
                    return;
                }
                if(r!=null && r.has("rendered") && r.get("rendered").getAsBoolean()){
                    voiceStatus="Speech rendered silently";
                    return;
                }
                voiceStatus=e==null && r.has("spoken") && r.get("spoken").getAsBoolean()
                        ?"Spain Spanish ready":"Voice unavailable · check setup";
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
