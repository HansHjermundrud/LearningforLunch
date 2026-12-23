package es.vecino;

import java.util.*;
import net.minecraft.client.MinecraftClient;
import static es.vecino.VecinoClient.*;

final class Antonio {
    record Line(String fact,String word,String es,String en,String itemId) {
        Line(String fact,String word,String es,String en){this(fact,word,es,en,"");}
    }
    static String captionTarget="";
    private static final Line[] lines={
        new Line("log","wood","He cortado madera","I chopped wood"),
        new Line("torch","torch","He puesto una antorcha","I placed a torch"),
        new Line("chest","chest","He abierto un cofre","I opened a chest"),
        new Line("bread","bread","He comido pan","I ate bread"),
        new Line("stone","stone","He picado piedra","I mined stone")
    };
    private static final ArrayList<Line> history=new ArrayList<>();
    private static final LinkedHashSet<Line> removed=new LinkedHashSet<>();
    static boolean hidden(String word){
        if(!word.isBlank())for(var line:removed)if(word.equals(line.word()))return true;
        return false;
    }
    static boolean revealsAnswer(String word,String text){
        if(!lesson.pending())return false;
        String pending=lesson.state.word();
        if(word.equals(pending))return true;
        var target=Vecino.words.get(pending);
        return target!=null && Pacing.reveals(text,target.es());
    }
    static boolean eligibleExample(String id){
        var word=Vecino.words.get(id);
        return word!=null && !hidden(id) && !revealsAnswer(id,word.example());
    }
    static boolean canUndo(){return !removed.isEmpty();}
    static void removeCard(Line line){
        if(lesson.pending() || lesson.busy || !history.remove(line))return;
        removed.add(line);
        history.removeIf(other->hidden(other.word()));
        if(practice!=null && hidden(practice.word()))practice=null;
        if(queued!=null && hidden(queued.word()))queued=null;
        if(!line.word().isBlank() && line.word().equals(captionTarget))dismiss();
    }
    static void undoCard(){
        if(lesson.pending() || lesson.busy || removed.isEmpty())return;
        var line=removed.getLast();
        removed.remove(line);
        remember(line);
    }
    static String voiceStatus="Voice untested";
    static String progress="", lastFeedback="";
    private static net.minecraft.client.resource.language.TranslationStorage spanish;
    private static final GameplayContext context=new GameplayContext();
    private static int ticks,safe,askAt,expires,combatUntil,started;
    private static int lastTopic,lastCraft,queuedScore;
    private static final Map<String,Integer> taught=new HashMap<>();
    private static boolean queuedQuiz;
    private static String queuedId;
    private static final Map<String,Integer> encounters=new HashMap<>();
    private static void consider(String id,Line line,int tier,boolean quiz){
        if(hidden(line.word()) || revealsAnswer(line.word(),line.es()))return;
        int score=Pacing.relevance(teachingLevel(),tier,lesson.level(line.word()),
                lesson.state.priorityWords().indexOf(line.word()),lesson.state.due().contains(line.word()),
                ticks-taught.getOrDefault(line.word(),-100000),opts.frequency);
        if(score<0 || queued!=null && score<=queuedScore)return;
        queued=line;
        queuedQuiz=quiz;
        queuedId=id;
        queuedScore=score;
        expires=ticks+remaining+400;
    }
    private static int resumeTicks;
    private static boolean dismissed;
    static int speechId;
    static boolean hudSpeech;
    private static String lastSpeech="", speechQuestion="", feedbackSpeech="";
    private static long replayAt;
    private static int lastSpeed;
    private static String lastTone="neutral";
    static boolean canReplay(){
        return opts.voice && !opts.quiet && opts.volume>0 && !lastSpeech.isBlank()
                && speechQuestion.equals(lesson.state.pending());
    }
    static void replayLast(){
        if(!canReplay() || interruptCaption(MinecraftClient.getInstance()) || System.nanoTime()<replayAt)return;
        replayAt=System.nanoTime()+500_000_000L;
        if(hudSpeech && remaining>0)remaining=opts.duration;
        audio(lastSpeech,lastSpeed,lastTone);
    }
    static void replayFeedback(){
        if(!lesson.pending())narrate(feedbackSpeech);
    }
    private static String inFlight="";
    private static boolean obsolete;
    static boolean syncFailed;
    private static Line queued,practice;
    private static boolean followUp;
    private static String displayed="";
    private static int suspended, deaths;
    private static boolean respawning;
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
        var line=Personality.respawn(deaths++,opts.personality,teachingLevel());
        show(line.pose(),line.es(),line.en());
        narrate(line.es());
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
        Advancements.reset();
        TutorMusic.reset();
        captionTarget="";
        lastSpeech=speechQuestion=feedbackSpeech="";
        replayAt=0;
        hudSpeech=false;
        suspended=deaths=0;
        respawning=false;
        context.reset(); inFlight=""; obsolete=syncFailed=false;
        Lessons.stopSpeech();
        ticks=safe=askAt=expires=combatUntil=resumeTicks=0;
        lastTopic=lastCraft=-12000;
        taught.clear();
        encounters.clear();
        dismissed=false;
        queued=practice=null; followUp=false;
        history.clear();
        removed.clear();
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
        return new Line("craft",word==null?"":word.id(),es,english,id.toString());
    }
    private static void remember(Line line){
        if(removed.contains(line) || hidden(line.word()))return;
        history.remove(line);
        history.addFirst(line);
        if(history.size()>5)history.removeLast();
    }
    private static boolean firstCraft(MinecraftClient client){
        var pairs=new StringJoiner("\n");
        var spoken=new StringJoiner(". ");
        int count=0;
        String target="";
        for(var item=context.nextCraft();item!=null;item=context.nextCraft()){
            var line=craftLine(client,item);
            if(removed.contains(line) || hidden(line.word()) || revealsAnswer(line.word(),line.es()))continue;
            if(++count>3)continue;
            remember(line);
            pairs.add(line.en()+" → "+line.es());
            spoken.add(line.es());
            if(line.word().isEmpty())continue;
            if(target.isEmpty())target=line.word();
            lesson.expose(line.word());
            if(!lesson.pending() && practice==null && queued==null){
                practice=line;
                followUp=false;
                askAt=ticks+600;
            }
        }
        if(pairs.length()==0)return false;
        if(count>3)pairs.add("+"+(count-3)+" more crafted");
        lastCraft=ticks;
        show("cheer",pairs.toString());
        captionTarget=target;
        narrate(spoken.toString());
        return true;
    }
    static void dismiss(){
        if(opts!=null && opts.quiet)Advancements.reset();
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
        if(syncFailed && !dismissed)return lesson.busy?"Checking saved lesson…":"Lesson offline · ["+answer.getBoundKeyLocalizedText().getString()+"] Retry";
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
        if(syncFailed){sync(false);return;}
        if(lesson.pending()){focus();return;}
        if(!Vecino.words.containsKey(target) || hidden(target))return;
        practice=queued=null;
        followUp=false;
        MinecraftClient.getInstance().setScreen(null);
        show("think","Preparing a question…");
        send("opportunity",target,"","practice");
    }
    static PhraseCard card(){return new PhraseCard(List.copyOf(history));}
    static String question(){
        var q=lesson.state.question();
        return q==null || q.isBlank()?lesson.state.message():q;
    }
    static boolean canAdvance(){
        return remaining>0 && pose.equals("yes") && followUp && practice!=null && !lesson.busy && !lesson.pending()
                && opts.codex && opts.assessment && lesson.calls+2<=opts.budget && !lesson.recent(practice.word());
    }
    static boolean canPracticeCaption(){
        return remaining>0 && !captionTarget.isBlank() && !lesson.pending() && !lesson.busy && !opts.saveFailed;
    }
    static void respond(){
        if(syncFailed){
            if(!lesson.busy)sync(false);
        }else if(canAdvance()){
            // The player chose to continue early. Keep the next question on the HUD.
            dismiss();
            askAt=ticks;
        }else if(canPracticeCaption()){
            practiceNow(captionTarget);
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
    // Only immediate danger should interrupt an existing caption or its speech.
    // Stepping off a ledge and swimming are ordinary movement. A past attacker
    // can stay attached to the player long after the last hit.
    static boolean interruptCaption(MinecraftClient c){
        var p=c.player;
        if(p==null || !p.isAlive())return true;
        if(p.hurtTime>0 || p.isOnFire() || c.options.attackKey.isPressed() &&
                c.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult)
            combatUntil=ticks+120;
        return ticks<combatUntil || p.isSubmergedInWater() && p.getAir()<=60;
    }
    static boolean danger(MinecraftClient c){
        // Don't start a new interaction at low health. Let the player finish
        // reading an existing line once the immediate threat passes.
        return interruptCaption(c) || c.player.getHealth()<10;
    }
    static boolean tick(MinecraftClient c,boolean unsafe){
        ticks++;
        String fact=context.tick(c,ticks);
        var changes=context.takeChanges();
        // A second action during model latency must not cancel the first question.
        // Dismissal, danger and world changes still cancel explicitly.
        if(syncFailed){context.clearCrafts();return true;}
        if(Pacing.canQueue(ticks-lastTopic,opts.frequency) && inFlight.isEmpty() && practice==null){
            if(!fact.isEmpty())for(var line:lines)if(line.fact().equals(fact))consider(fact,line,0,true);
            for(var entry:changes)
                consider(entry.id(),new Line("activity",entry.word(),entry.es(),entry.en(),entry.itemId()),entry.tier(),entry.quiz());
        }
        if(!opts.history && history.size()>1) history.subList(1,history.size()).clear();
        if(opts.quiet || opts.frequency==0 || danger(c) || opts.saveFailed){
            if(opts.quiet || opts.frequency==0)context.clearCrafts();
            if(!inFlight.isEmpty() && (!inFlight.equals("practice") || followUp || danger(c) || opts.saveFailed)){
                obsolete=true;
                lesson.cancelOpportunity();
            }
            if(opts.quiet || opts.frequency==0 || opts.saveFailed)queued=null;
            practice=null;safe=0;return true;
        }
        if(queued!=null && (c.currentScreen!=null || c.options.hudHidden))expires++;
        if(queued!=null && ticks>expires) queued=null;
        if(unsafe){safe=0;return true;}
        if(++safe<5 || lesson.busy)return true;
        if(remaining>0)return true;
        if(resumeTicks>0)resumeTicks--;
        if(lesson.pending())practice=null;
        if(lesson.pending() && !displayed.equals(lesson.state.pending())){
            queued=practice=null;
            displayed=lesson.state.pending();
            lastTopic=ticks;
            dismissed=false;
            resumeTicks=600;
            String source=skill(lesson.state.mode())+" · "+(lesson.state.live()?"Live Codex":opts.codex && !lesson.status.equals("live")?status():"Offline");
            show("listen",question(),source);
            narrate(question());
            return true;
        }
        if(practice!=null && followUp && (!opts.codex || !opts.assessment || lesson.calls+2>opts.budget))
            practice=null;
        if(!lesson.pending() && practice!=null && ticks>=askAt && !lesson.recent(practice.word())){
            var target=practice;practice=null;
            send("opportunity",target.word(),"",target.fact());
            return true;
        }
        // Batch first crafts and leave reading space after the previous one.
        if(ticks-lastCraft>=Math.min(900,opts.frequency) && firstCraft(c))return true;
        if(queued!=null && ticks-lastTopic>=opts.frequency && ticks-lastCraft>=Math.min(600,opts.frequency)){
            var line=queued;queued=null;
            if(hidden(line.word()) || revealsAnswer(line.word(),line.es()))return false;
            lastTopic=ticks;
            taught.put(line.word(),ticks);
            boolean exercise=queuedQuiz && !lesson.pending();
            if(exercise && opts.codex && lesson.calls<opts.budget){
                // Live recall is generated before any visible or spoken solution.
                send("opportunity",line.word(),"",line.fact());
                return true;
            }
            String mood=opts.jokes && opts.personality.equals("playful")?"wink":"talk";
            int previous=encounters.merge(queuedId,1,Integer::sum)-1;
            var bit=lesson.pending()?null:Personality.action(queuedId,previous,opts.jokes,opts.personality,teachingLevel());
            if(bit!=null){
                mood=bit.pose();
                line=new Line(line.fact(),line.word(),bit.es(),bit.en(),line.itemId());
            }
            remember(line);
            show(mood,line.es(),line.en());
            captionTarget=line.word();
            lesson.expose(line.word());
            narrate(line.es());
            if(exercise){
                practice=line;
                followUp=false;
                askAt=ticks+600;
            }
        }
        if(remaining==0 && !lesson.pending() && Advancements.tryShow())return true;
        return remaining>0 || practice!=null || queued!=null;
    }
    // A request can fail after a durable write. Read back once, never repeat the action.
    private static void recover(MinecraftClient c,Lessons active){
        active.busy=true;
        syncFailed=true;
        queued=practice=null;
        followUp=false;
        var server=c.getServer();
        if(c.currentScreen instanceof AnswerScreen screen)screen.feedback="Checking saved lesson…";
        java.util.concurrent.CompletableFuture.delayedExecutor(2,java.util.concurrent.TimeUnit.SECONDS)
                .execute(()->c.execute(()->{
                    if(active==lesson && server==c.getServer())sync(false);
                }));
    }
    static void sync(boolean retry){
        var c=MinecraftClient.getInstance();
        var server=c.getServer();
        var active=lesson;
        active.busy=true;
        active.request("sync","","",opts.threshold).whenComplete((reply,error)->c.execute(()->{
            if(active!=lesson || server!=c.getServer())return;
            active.busy=false;
            if(error!=null || reply==null){
                if(retry){recover(c,active);return;}
                syncFailed=true;
                dismissed=false;
                if(c.currentScreen instanceof AnswerScreen)c.setScreen(null);
                return;
            }
            boolean recovered=syncFailed;
            syncFailed=false;
            active.state=reply;
            progress=summary(reply.progress());
            if(!recovered)return;
            displayed="";
            if(c.currentScreen instanceof AnswerScreen){
                if(active.pending() && !danger(c)){
                    displayed=reply.pending();
                    focus();
                    return;
                }
                c.setScreen(null);
            }
            if(!active.pending() && !opts.quiet && !danger(c) && c.currentScreen==null)
                show("ready","Lesson synced",progress);
        }));
    }
    static void send(String action,String word,String response){
        send(action,word,response,"");
    }
    private static void send(String action,String word,String response,String fact){
        if(lesson.busy || opts.saveFailed)return;
        if(syncFailed){sync(false);return;}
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
            if(error!=null || reply==null){
                if(fact.equals("practice") && !followUp)dismiss();
                recover(c,active);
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
                if(active.pending()){
                    displayed=reply.pending();
                    resumeTicks=600;
                }
                return;
            }
            if((action.equals("ask") || fact.equals("practice") && !followUp) && active.pending() && c.currentScreen==null && !danger(c)){
                displayed=reply.pending();
                focus();
                narrate(question());
                return;
            }
            if(fact.equals("practice") && !followUp && !active.pending() && reply.message().isBlank()
                    && c.currentScreen==null && !opts.quiet && !danger(c)){
                // Keep voluntary practice usable when a live explanation cannot be graded.
                send("ask",word,"");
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
                if(entry!=null && !hidden(before) && !"review".equals(reply.progress().nextMode())){
                    practice=new Line("practice",before,entry.es(),entry.en());
                    followUp=true;
                    // After a correction, let the revealed answer age out of the help window.
                    askAt=ticks+Math.max(active.recent(before)?600:0,opts.duration+100);
                }
            }
            if(action.equals("opportunity") && !active.pending() && reply.message().isBlank()
                    && !fact.equals("practice") && !opts.quiet && c.currentScreen==null && !danger(c)){
                // Mastered or not currently gradable. Offer optional rehearsal without
                // manufacturing a due review or logging a new attempt.
                var entry=Vecino.words.get(word);
                if(entry!=null)example(entry);
                return;
            }
            if(c.currentScreen instanceof AnswerScreen)c.setScreen(null);
            if(!active.pending() && !reply.message().isBlank()){
                String footer=reply.result().isBlank()?"":progress;
                if(practice!=null && followUp)footer+=" · Next: "+skill(reply.progress().nextMode());
                String message=reply.message();
                var model=Vecino.words.get(before);
                if(model!=null && !reply.result().isBlank()){
                    remember(new Line("practice",before,model.example(),model.englishExample()));
                    if(!message.contains(model.example()))message+="\n"+model.example();
                }
                String reaction=reply.result().equals("pass")?(reply.independent()?"yes":"hint"):"explain";
                String praiseSpeech="";
                if(!reply.live() && reply.result().equals("pass") &&
                        (message.startsWith("Nice work! ") || message.startsWith("¡Bien! "))){
                    int wins=reply.independent()?reply.progress().independent():reply.progress().assisted();
                    var praise=Personality.praise(wins,!reply.independent(),opts.personality,teachingLevel(),opts.jokes);
                    reaction=praise.pose();
                    praiseSpeech=praise.es()+" ";
                    message=praise.es()+(beginner()?" · "+praise.en():"")+"\n"+message.substring(message.indexOf('!')+2);
                }
                String spoken=message;
                if(!reply.result().isBlank()){
                    if(beginner() && model!=null){
                        message+="\n"+model.englishExample();
                        if(!reply.live())spoken=praiseSpeech+model.es()+". "+model.example();
                    }
                    lastFeedback=message;
                    feedbackSpeech=spoken;
                }
                if(opts.quiet || danger(c) || c.currentScreen!=null)return;
                show(reaction,message,footer);
                narrate(spoken);
            }
        }));
    }
    static void example(Vecino.Word word){
        String es=word.example(), en=word.englishExample();
        if(opts.personality.equals("playful") && opts.jokes && word.id().equals("torch")){
            var held=MinecraftClient.getInstance().player.getMainHandStack();
            if(lookup(held)==word && held.getCount()==1){
                es="¡La última antorcha!";
                en="Your last torch!";
            }
        }
        remember(new Line("practice",word.id(),es,en));
        show(opts.personality.equals("playful")?"wink":"talk",es,beginner()?en:"");
        captionTarget=word.id();
        lesson.expose(word.id());
        narrate(es);
    }
    static void speak(Line line,int speed){
        if(lesson.pending())return;
        lesson.expose(line.word());
        if(MinecraftClient.getInstance().currentScreen==null)narrate(line.es());
        else if(opts.voice && !opts.quiet && opts.volume>0)audio(line.es(),speed);
    }
    static void narrate(String text){
        // Speak only the visible tutor line. Hearing a recall prompt never reveals its answer.
        if(text.isBlank())return;
        lastSpeed=speechSpeed();
        lastSpeech=text;
        speechQuestion=lesson.state.pending();
        hudSpeech=MinecraftClient.getInstance().currentScreen==null && remaining>0;
        lastTone=hudSpeech && !opts.personality.equals("calm")?Personality.tone(pose):"neutral";
        if(opts.voice && !opts.quiet && opts.volume>0)audio(text,lastSpeed,lastTone);
    }
    static void audio(String phrase,int speed){audio(phrase,speed,"neutral");}
    private static void audio(String phrase,int speed,String tone){
        var active=lesson;
        int id=++speechId;
        TutorMusic.speech(id,true);
        voiceStatus="Testing voice...";
        Lessons.voice(Map.of("action","speak","line",phrase,"emotion",tone,"speed",speed,"volume",opts.volume))
            .whenComplete((r,e)->MinecraftClient.getInstance().execute(()->{
                TutorMusic.speech(id,false);
                if(active!=lesson || speechId!=id)return;
                if(r!=null && r.has("cancelled")){
                    voiceStatus="Speech stopped";
                    return;
                }
                if(r!=null && r.has("rendered") && r.get("rendered").getAsBoolean()){
                    voiceStatus="Speech rendered silently";
                    return;
                }
                if(r!=null && r.has("error")){
                    voiceStatus="Voice unavailable · "+r.get("error").getAsString();
                    return;
                }
                voiceStatus=e==null && r!=null && r.has("spoken") && r.get("spoken").getAsBoolean()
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
