package es.vecino;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static es.vecino.Vecino.*;

final class Lessons {
    static final Path home = FabricLoader.getInstance().getGameDir().resolve("vecino").toAbsolutePath();
    private static final ExecutorService queue = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("Vecino lessons").factory());
    // Pipe reads can block until the child exits. Do not occupy the game's common pool.
    private static final ExecutorService readers = Executors.newVirtualThreadPerTaskExecutor();
    private static final ExecutorService audio = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("Antonio voice").factory());
    // Only the audio thread owns the warm voice worker. New lines wait their
    // turn. Explicit stops invalidate both the active line and pending lines.
    private static final java.util.concurrent.atomic.AtomicLong generation = new java.util.concurrent.atomic.AtomicLong();
    private static Process voice;
    private static BufferedReader voiceReader;

    static void stopSpeech() {
        generation.incrementAndGet();
    }

    private static JsonObject cancelledSpeech() {
        JsonObject result = new JsonObject();
        result.addProperty("cancelled", true);
        result.addProperty("spoken", false);
        return result;
    }

    private static void closeVoice() {
        if (voice == null) return;
        try {
            if (voice.isAlive()) {
                // The Windows system voice uses a PowerShell subprocess.
                voice.descendants().toList().reversed().forEach(ProcessHandle::destroyForcibly);
            }
        } finally {
            voice.destroyForcibly();
            voice=null;
            voiceReader=null;
        }
    }

    private static Path runtime;
    final UUID profile, session = UUID.randomUUID();
    record Progress(int attempts,int independent,int assisted,int practiced,int visit,
                    String lastWord,String lastMode,String lastResult,boolean lastIndependent,String nextMode) {}
    record Reply(boolean ok, int v, UUID id, int rev, String pending, String word, String message,
                 Map<String,Integer> levels, List<String> due, String result, int quality, boolean independent,
                 String question, String mode, boolean live, boolean clarify,Progress progress,String teachingLevel,List<String> priorityWords) {
        Reply {
            if(priorityWords==null)priorityWords=List.of();
        }
    }
    Reply state = new Reply(true,1,null,0,"","","",Map.of(),List.of(),"",0,false,"","",false,false,
            new Progress(0,0,0,0,0,"","","",false,"name"),"",List.of());
    boolean busy;
    private final Map<String,Long> exposed=new HashMap<>();
    volatile int calls;
    volatile String status="offline";
    volatile long latencyMs;
    List<String> context=List.of();
    private volatile Process bridge;
    private volatile UUID opportunity, cancelled;
    private final Object writerLock = new Object();
    private volatile boolean closed;
    private BufferedReader reader;

    private void stopBridge(boolean drain) {
        Process child=bridge;
        if(child!=null && child.isAlive()) {
            try {
                child.getOutputStream().close();
                // Give an accepted write time to finish on a normal disconnect.
                // A failed request has already exceeded its deadline.
                if(child.waitFor(drain ? 85 : 2,TimeUnit.SECONDS)) return;
            } catch(IOException ignored) {
                if(!child.isAlive()) return;
            } catch(InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
            child.descendants().forEach(ProcessHandle::destroyForcibly);
            child.destroyForcibly();
        }
    }
    void close() {
        stopSpeech();
        audio.execute(Lessons::closeVoice);
        cancelOpportunity();
        closed=true;
        CompletableFuture.runAsync(()->stopBridge(true), readers);
    }
    void cancelOpportunity(){
        UUID id=opportunity;
        if(id==null || id.equals(cancelled)) return;
        cancelled=id;
        CompletableFuture.runAsync(()->{
            synchronized(writerLock){
                if(!id.equals(opportunity) || bridge==null) return;
                try {
                    var out=bridge.getOutputStream();
                    out.write(("{\"cancel\":\""+id+"\"}\n").getBytes(UTF_8));
                    out.flush();
                } catch(IOException ignored) { /* The bridge closed with the session. */ }
            }
        });
    }

    private static CompletableFuture<String> readReply(BufferedReader stream,int limit){
        return CompletableFuture.supplyAsync(()->{
            try {
                StringBuilder line=new StringBuilder();
                for(int ch;(ch=stream.read())!=-1;){
                    if(ch=='\n')return line.toString();
                    if(line.length()>=limit)throw new IOException("Worker reply too large");
                    line.append((char)ch);
                }
                throw new EOFException("Worker exited before completing its reply");
            }catch(IOException e){throw new UncheckedIOException(e);}
        },readers);
    }

    private static ProcessBuilder worker(Path dir,String script,String... args){
        String python=System.getenv("VECINO_PYTHON");
        if(python==null || python.isBlank())python=File.separatorChar=='\\'?"python.exe":"python3";
        var process=new ProcessBuilder(python,"-I","-B","-X","utf8",dir.resolve("worker").resolve(script).toString());
        process.command().addAll(List.of(args));
        return process.directory(dir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
    }

    private CompletableFuture<JsonObject> exchange(Map<String,Object> payload) {
        var opts=VecinoClient.opts;
        payload.put("context",List.copyOf(context));
        if(opts!=null) {
            payload.put("personality",opts.personality);
            payload.put("jokes",opts.jokes);
        }
        boolean live=Boolean.TRUE.equals(payload.get("live"));
        UUID id=(UUID)payload.get("id");
        if("opportunity".equals(payload.get("action"))) opportunity=id;
        if(live) status="connecting";
        return CompletableFuture.supplyAsync(()->{
            long start=System.nanoTime();
            boolean unconfirmed=false;
            try {
                if(closed) throw new CancellationException();
                if(bridge==null || !bridge.isAlive()) {
                    var dir=unpack();
                    bridge=worker(dir,"bridge.py",home.resolve("profiles").toString(),
                            dir.resolve("words.json").toString()).start();
                    reader=bridge.inputReader(UTF_8);
                }
                if(closed) throw new CancellationException();
                synchronized(writerLock){
                    if(id.equals(cancelled)) {
                        payload.put("action","sync");
                        payload.put("live",false);
                    }
                    // Time spent waiting behind the previous world is not a model timeout.
                    payload.put("deadline",System.currentTimeMillis()+(live?80000:18000));
                    byte[] line=(JSON.toJsonTree(payload)+"\n").getBytes(UTF_8);
                    if(line.length>16384)throw new IOException("Request too large");
                    var out=bridge.getOutputStream();
                    out.write(line);
                    out.flush();
                    unconfirmed=Boolean.TRUE.equals(payload.get("live"));
                }
                String result=readReply(reader,65536).get(live?85:25,TimeUnit.SECONDS);
                if(closed)throw new CancellationException();
                var response=JsonParser.parseString(result).getAsJsonObject();
                if(!payload.get("id").toString().equals(response.get("id").getAsString())) throw new IOException();
                if(live) {
                    if(response.get("submitted").getAsBoolean()) calls++;
                    unconfirmed=false;
                    latencyMs=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
                    status=response.get("status").getAsString();
                }
                return response;
            } catch(Exception e) {
                // A missing acknowledgement cannot safely refund a possible live turn.
                if(unconfirmed)calls++;
                stopBridge(false);
                bridge=null;
                status="connection_failure";
                throw new CompletionException(e);
            } finally {
                if(id.equals(opportunity)) opportunity=null;
            }
        },queue);
    }

    CompletableFuture<String> testConnection() {
        if(calls>=VecinoClient.opts.budget) return CompletableFuture.completedFuture(status="usage_limit");
        return exchange(new HashMap<>(Map.of("id",UUID.randomUUID(),"session",session,
                "profile",profile,"action","probe","live",true))).handle((obj,error)->status);
    }
    void expose(String word){ exposed.put(word,System.nanoTime()); }
    boolean recent(String word){
        Long time=exposed.get(word);
        return time!=null && System.nanoTime()-time<30_000_000_000L;
    }

    Lessons(UUID profile) { this.profile=profile; }
    boolean pending() { return !state.pending.isEmpty(); }
    int level(String key) { return state.levels.getOrDefault(key,0); }

    private static synchronized Path unpack() throws IOException {
        if (runtime!=null) return runtime;
        Files.createDirectories(home);
        Path dir=Files.createTempDirectory(home,"engine-");
        dir.toFile().deleteOnExit();
        for(String name:new String(resource("runtime/index.txt"),UTF_8).lines().toList()) {
            if(!name.matches("(worker|dashboard|scripts)/[a-z_]+[.]py"))throw new IOException("Invalid runtime entry");
            Path dest=dir.resolve(name).normalize();
            if (!dest.startsWith(dir)) throw new IOException();
            Files.createDirectories(dest.getParent()).toFile().deleteOnExit();
            Files.write(dest,resource("runtime/"+name)).toFile().deleteOnExit();
        }
        Files.writeString(dir.resolve("words.json"),data("words")).toFile().deleteOnExit();
        return runtime=dir;
    }

    // Launchers often only inherit the normal Python path. Detect the documented
    // per-user Piper install without changing the interpreter for lesson state.
    private static void configureVoice(ProcessBuilder builder) {
        var env=builder.environment();
        var python=env.get("VECINO_VOICE_PYTHON");
        boolean explicit=python!=null && !python.isBlank();
        if(explicit)builder.command().set(0,python);
        var local=env.get("LOCALAPPDATA");
        if(File.separatorChar!='\\' || local==null || local.isBlank())return;
        var root=Path.of(local,"LearningForLunch","piper");
        if(!root.isAbsolute())return;
        var executable=root.resolve("Scripts/python.exe");
        var model=root.resolve("es_ES-davefx-medium.onnx");
        // Resolve missing halves independently. A launcher may set the model
        // path without putting the dedicated Piper interpreter on PATH.
        if(!explicit && Files.isRegularFile(executable))builder.command().set(0,executable.toString());
        if(env.getOrDefault("VECINO_PIPER_MODEL","").isBlank()
                && (explicit || Files.isRegularFile(executable))
                && Files.isReadable(model) && Files.isReadable(Path.of(model+".json")))
            env.put("VECINO_PIPER_MODEL",model.toString());
    }

    private static void startVoice() throws IOException {
        var dir=unpack();
        var builder=worker(dir,"voice.py","--serve");
        configureVoice(builder);
        voice=builder.start();
        voiceReader=voice.inputReader(UTF_8);
    }

    private static JsonObject play(String line,long ticket) {
        if(ticket!=generation.get())return cancelledSpeech();
        try {
            if(voice==null || !voice.isAlive())startVoice();
            if(ticket!=generation.get())return cancelledSpeech();
            var out=voice.getOutputStream();
            out.write(line.getBytes(UTF_8));
            out.flush();
            var result=readReply(voiceReader,4096);
            long limit=System.nanoTime()+TimeUnit.SECONDS.toNanos(75);
            while(!result.isDone() && ticket==generation.get()){
                if(System.nanoTime()>=limit)throw new IOException("Voice timeout");
                Thread.sleep(30);
            }
            if(ticket!=generation.get()){
                closeVoice();
                return cancelledSpeech();
            }
            return JsonParser.parseString(result.join()).getAsJsonObject();
        } catch(Exception error) {
            closeVoice();
            if(ticket!=generation.get())return cancelledSpeech();
            var failed=new JsonObject();
            failed.addProperty("spoken",false);
            failed.addProperty("error","Voice stopped. Try Replay.");
            return failed;
        }
    }

    static CompletableFuture<JsonObject> voice(Object request) {
        long ticket=generation.get();
        String line=JSON.toJsonTree(request).toString()+"\n";
        return CompletableFuture.supplyAsync(()->play(line,ticket),audio);
    }
    CompletableFuture<Reply> request(String action, String word, String answer, int threshold) {
        return request(action,word,answer,threshold,"");
    }
    CompletableFuture<Reply> request(String action,String word,String answer,int threshold,String fact) {
        UUID id=UUID.randomUUID();
        var payload=new HashMap<String,Object>(Map.of("v",1,"id",id,"profile",profile,"session",session,
                "action",action,"word",word,"pending",state.pending,"rev",state.rev,"answer",answer,"threshold",threshold));
        payload.put("exposed",recent(pending()?state.word:word));
        var o=VecinoClient.opts;
        boolean assess=(action.equals("answer") || action.equals("chat")) && o!=null && o.assessment;
        boolean live=o!=null && o.codex && calls<o.budget && (assess || action.equals("opportunity"));
        payload.put("canExplain",live && o.assessment && calls+1<o.budget);
        if(!fact.isEmpty()) payload.put("fact",fact);
        payload.put("difficulty",o==null?"steady":o.difficulty);
        payload.put("model",live?"codex":"off");
        payload.put("live",live);
        payload.put("assessment",assess && live);
        if(o!=null && o.codex && !live && calls>=o.budget) status="usage_limit";
        return exchange(payload).thenApply(obj-> {
            var reply=JSON.fromJson(obj,Reply.class);
            if(!reply.ok || reply.v!=1 || !id.equals(reply.id) || reply.rev<0
                    || reply.pending==null || reply.word==null || reply.message==null
                    || reply.levels==null || reply.due==null || reply.result==null
                    || reply.mode==null || reply.question==null || reply.progress==null
                    || (!reply.pending.isBlank() && (!words.containsKey(reply.word) || reply.question.isBlank())))
                throw new IllegalStateException("Incomplete lesson reply");
            return reply;
        });
    }
}
