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
    private static Path runtime;
    final UUID profile, session = UUID.randomUUID();
    record Reply(boolean ok, int v, UUID id, int rev, String pending, String word, String message,
                 Map<String,Integer> levels, List<String> due, String result, int quality, boolean independent,
                 String question, String mode, boolean live, boolean clarify) {}
    Reply state = new Reply(true,1,null,0,"","","",Map.of(),List.of(),"",0,false,"","",false,false);
    boolean busy;
    private final Map<String,Long> exposed=new HashMap<>();
    int calls;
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

    static CompletableFuture<JsonObject> invoke(String module, Object request) {
        String input=JSON.toJson(request);
        boolean speech=module.equals("voice") && request instanceof Map<?,?> params && "speak".equals(params.get("action"));
        return CompletableFuture.supplyAsync(()->{
            try {
                var dir=unpack();
                String python=System.getenv().getOrDefault("VECINO_PYTHON",
                        File.separatorChar=='\\' ? "python.exe":"python3");
                var builder=new ProcessBuilder(python,"-I","-X","utf8",
                        dir.resolve("worker/"+module+".py").toString(),
                        home.resolve("profiles").toString(), dir.resolve("words.json").toString());
                builder.directory(dir.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
                var child=builder.start();
                try {
                    try(var out=child.getOutputStream()){ out.write(input.getBytes(UTF_8)); }
                    var bytes=CompletableFuture.supplyAsync(()->{
                        try(var in=child.getInputStream()){return in.readNBytes(65537);}
                        catch(IOException e){throw new UncheckedIOException(e);}
                    });
                    if(!child.waitFor(module.equals("voice") ? 20 : 85,TimeUnit.SECONDS) || child.exitValue()!=0) throw new IOException();
                    return JsonParser.parseString(new String(bytes.get(2,TimeUnit.SECONDS),UTF_8)).getAsJsonObject();
                } finally {
                    if(child.isAlive()) {
                        child.descendants().forEach(ProcessHandle::destroyForcibly);
                        child.destroyForcibly();
                    }
                }
            } catch(Exception error) { throw new CompletionException(error); }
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
        boolean assess=action.equals("answer") && o!=null && o.assessment && answer.strip().contains(" ");
        boolean live=o!=null && o.codex && calls<o.budget && (assess || action.equals("opportunity"));
        if(live) calls++;
        if(!fact.isEmpty()) payload.put("fact",fact);
        payload.put("difficulty",o==null?"steady":o.difficulty);
        payload.put("model",live?"codex":"off");
        payload.put("live",live);
        payload.put("assessment",assess && live);
        payload.put("deadline",System.currentTimeMillis()+(live?80000:18000));
        return invoke("worker",payload).thenApply(obj-> {
            var reply=JSON.fromJson(obj,Reply.class);
            if(!reply.ok || reply.v!=1 || !id.equals(reply.id)) throw new IllegalStateException();
            return reply;
        });
    }
}
