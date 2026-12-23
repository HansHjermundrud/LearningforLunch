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
    private static final ExecutorService audio = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("Antonio voice").factory());
    // Only the audio thread touches the speech process. Replacing its ticket also
    // invalidates older utterances waiting in the executor's queue.
    private static volatile Object currentSpeech;

    static void stopSpeech() {
        currentSpeech = null;
    }

    private static JsonObject cancelledSpeech() {
        JsonObject result = new JsonObject();
        result.addProperty("cancelled", true);
        result.addProperty("spoken", false);
        return result;
    }

    private static boolean awaitSpeech(Process child, Object ticket) throws InterruptedException, IOException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(75);
        while (currentSpeech == ticket) {
            if (child.waitFor(35, TimeUnit.MILLISECONDS)) return currentSpeech == ticket;
            if (System.nanoTime() >= deadline) throw new IOException("Speech timeout");
        }
        return false;
    }

    private static Path runtime;
    final UUID profile, session = UUID.randomUUID();
    record Progress(int attempts,int independent,int assisted,int practiced,int visit,
                    String lastWord,String lastMode,String lastResult,boolean lastIndependent,String nextMode) {}
    record Reply(boolean ok, int v, UUID id, int rev, String pending, String word, String message,
                 Map<String,Integer> levels, List<String> due, String result, int quality, boolean independent,
                 String question, String mode, boolean live, boolean clarify,Progress progress) {}
    Reply state = new Reply(true,1,null,0,"","","",Map.of(),List.of(),"",0,false,"","",false,false,
            new Progress(0,0,0,0,0,"","","",false,"name"));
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

    private void stopBridge() {
        Process child=bridge;
        if(child!=null && child.isAlive()) {
            try {
                child.getOutputStream().close();
                if(child.waitFor(85,TimeUnit.SECONDS)) return;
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
        cancelOpportunity();
        closed=true;
        CompletableFuture.runAsync(this::stopBridge);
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
        // Settings use pretty printing. The bridge requires exactly one line per request.
        String line=JSON.toJsonTree(payload).toString()+"\n";
        return CompletableFuture.supplyAsync(()->{
            long start=System.nanoTime();
            try {
                if(closed) throw new CancellationException();
                if(bridge==null || !bridge.isAlive()) {
                    var dir=unpack();
                    var python=System.getenv().getOrDefault("VECINO_PYTHON",
                            File.separatorChar=='\\' ? "python.exe":"python3");
                    bridge=new ProcessBuilder(python,"-I","-B","-X","utf8",
                            dir.resolve("worker/bridge.py").toString(),home.resolve("profiles").toString(),
                            dir.resolve("words.json").toString())
                            .directory(dir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
                    reader=bridge.inputReader(UTF_8);
                }
                if(closed) throw new CancellationException();
                synchronized(writerLock){
                    if(id.equals(cancelled)) {
                        payload.put("action","sync");
                        payload.put("live",false);
                    }
                    var out=bridge.getOutputStream();
                    out.write((id.equals(cancelled)?JSON.toJsonTree(payload)+"\n":line).getBytes(UTF_8));
                    out.flush();
                }
                var input=reader;
                String result=CompletableFuture.supplyAsync(()->{
                    try { return input.readLine(); }
                    catch(IOException e){throw new UncheckedIOException(e);}
                }).get(live?85:25,TimeUnit.SECONDS);
                if(closed || result==null || result.length()>65536) throw new IOException();
                var response=JsonParser.parseString(result).getAsJsonObject();
                if(!payload.get("id").toString().equals(response.get("id").getAsString())) throw new IOException();
                if(live) {
                    if(response.get("submitted").getAsBoolean()) calls++;
                    latencyMs=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
                    status=response.get("status").getAsString();
                }
                return response;
            } catch(Exception e) {
                stopBridge();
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
        if(python!=null && !python.isBlank()){
            builder.command().set(0,python);
            return;
        }
        var local=env.get("LOCALAPPDATA");
        if(File.separatorChar!='\\' || local==null || env.containsKey("VECINO_PIPER_MODEL"))return;
        var root=Path.of(local,"LearningForLunch","piper");
        var executable=root.resolve("Scripts/python.exe");
        var model=root.resolve("es_ES-davefx-medium.onnx");
        if(root.isAbsolute() && Files.isRegularFile(executable) && Files.isReadable(model)
                && Files.isReadable(Path.of(model+".json"))){
            builder.command().set(0,executable.toString());
            env.put("VECINO_PIPER_MODEL",model.toString());
        }
    }

    static CompletableFuture<JsonObject> invoke(String module, Object request) {
        String input=JSON.toJson(request);
        boolean speech=module.equals("voice") && request instanceof Map<?,?> params && "speak".equals(params.get("action"));
        Object ticket = speech ? new Object() : null;
        if (speech) currentSpeech = ticket;
        return CompletableFuture.supplyAsync(()->{
            try {
                if (speech && ticket != currentSpeech) return cancelledSpeech();
                var dir=unpack();
                String python=System.getenv().getOrDefault("VECINO_PYTHON",
                        File.separatorChar=='\\' ? "python.exe":"python3");
                var builder=new ProcessBuilder(python,"-I","-X","utf8",
                        dir.resolve("worker/"+module+".py").toString(),
                        home.resolve("profiles").toString(), dir.resolve("words.json").toString());
                if(module.equals("voice"))configureVoice(builder);
                builder.directory(dir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
                if (speech && ticket != currentSpeech) return cancelledSpeech();
                var child=builder.start();
                try {
                    try(var out=child.getOutputStream()){ out.write(input.getBytes(UTF_8)); }
                    var bytes=CompletableFuture.supplyAsync(()->{
                        try(var in=child.getInputStream()){return in.readNBytes(65537);}
                        catch(IOException e){throw new UncheckedIOException(e);}
                    });
                    if (speech) {
                        if (!awaitSpeech(child, ticket)) return cancelledSpeech();
                    } else if (!child.waitFor(module.equals("voice") ? 45 : 85,TimeUnit.SECONDS)) {
                        throw new IOException();
                    }
                    if (child.exitValue()!=0) throw new IOException();
                    var reply = JsonParser.parseString(new String(bytes.get(2,TimeUnit.SECONDS),UTF_8)).getAsJsonObject();
                    return speech && ticket != currentSpeech ? cancelledSpeech() : reply;
                } finally {
                    if(child.isAlive()) {
                        // Snapshot first so terminating the Windows voice process
                        // cannot hide any of its own children during enumeration.
                        try {
                            child.descendants().toList().reversed().forEach(ProcessHandle::destroyForcibly);
                        } finally {
                            child.destroyForcibly();
                        }
                    }
                }
            } catch(Exception error) {
                if (speech && ticket != currentSpeech) return cancelledSpeech();
                throw new CompletionException(error);
            }
        },speech ? audio : queue);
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
        payload.put("deadline",System.currentTimeMillis()+(live?80000:18000));
        if(o!=null && o.codex && !live && calls>=o.budget) status="usage_limit";
        return exchange(payload).thenApply(obj-> {
            var reply=JSON.fromJson(obj,Reply.class);
            if(!reply.ok || reply.v!=1 || !id.equals(reply.id)) throw new IllegalStateException();
            return reply;
        });
    }
}
