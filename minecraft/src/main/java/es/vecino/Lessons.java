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
    private static Path runtime;
    final UUID profile, session = UUID.randomUUID();
    record Reply(boolean ok, int v, UUID id, int rev, String pending, String word, String message,
                 Map<String,Integer> levels, List<String> due, String result, int quality, boolean independent) {}
    Reply state = new Reply(true,1,null,0,"","","",Map.of(),List.of(),"",0,false);
    boolean busy;
    final Set<String> exposed=new HashSet<>();

    Lessons(UUID profile) { this.profile=profile; }
    boolean pending() { return !state.pending.isEmpty(); }
    int level(String key) { return state.levels.getOrDefault(key,0); }

    private static Path unpack() throws IOException {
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
                    if(!child.waitFor(20,TimeUnit.SECONDS) || child.exitValue()!=0) throw new IOException();
                    return JsonParser.parseString(new String(bytes.get(2,TimeUnit.SECONDS),UTF_8)).getAsJsonObject();
                } finally {
                    if(child.isAlive()) {
                        child.descendants().forEach(ProcessHandle::destroyForcibly);
                        child.destroyForcibly();
                    }
                }
            } catch(Exception error) { throw new CompletionException(error); }
        },queue);
    }
    CompletableFuture<Reply> request(String action, String word, String answer, int threshold) {
        UUID id=UUID.randomUUID();
        var payload=new HashMap<String,Object>(Map.of("v",1,"id",id,"profile",profile,"session",session,
                "action",action,"word",word,"pending",state.pending,"rev",state.rev,"answer",answer,"threshold",threshold));
        payload.put("exposed",exposed.contains(pending()?state.word:word));
        payload.put("deadline",System.currentTimeMillis()+18000);
        return invoke("worker",payload).thenApply(obj-> {
            var reply=JSON.fromJson(obj,Reply.class);
            if(!reply.ok || reply.v!=1 || !id.equals(reply.id)) throw new IllegalStateException();
            return reply;
        });
    }
}
