package es.vecino;

import com.google.gson.*;
import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Vecino implements ModInitializer {
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    record Word(String id, String en, String es, String example, String[] aliases, String item) {}
    record Local(String id, String name, int age, String job, String region, String appearance,
                 String food, String likes, String dislikes, String goal, String routine, String style,
                 String relationships, String actions, String en, String es, String thanks,
                 String thanksEs, String word, int count, String joke, String story, String color, int version, int seed) {}

    static final Map<String,Word> words = new LinkedHashMap<>(), items = new HashMap<>();
    static final Map<String,Local> cast = new LinkedHashMap<>();
    static final Map<String,Local> visitors = new LinkedHashMap<>();
    static Identifier id(String path) { return Identifier.of("vecino",path); }
    static byte[] resource(String path) throws IOException {
        try (var stream = Vecino.class.getResourceAsStream("/"+path)) {
            if (stream == null) throw new FileNotFoundException(path);
            return stream.readAllBytes();
        }
    }
    static String data(String name) throws IOException {
        return new String(resource("assets/vecino/"+name+".json"), StandardCharsets.UTF_8);
    }
    @Override public void onInitialize() {
        Foods.register();
        try {
            for (var w : JSON.fromJson(data("words"), Word[].class)) {
                if (words.put(w.id,w)!=null) throw new IllegalArgumentException(w.id);
                if (w.item!=null) items.put(w.item,w);
            }
            for (var l : JSON.fromJson(data("cast"), Local[].class)) {
                if (!words.containsKey(l.word) || l.count<1 || cast.put(l.id,l)!=null)
                    throw new IllegalArgumentException(l.id);
            }
            visitors.put("visitor",cast.get("visitor"));
            for(var visitor:JSON.fromJson(data("visitors"),Local[].class)){
                if(!words.containsKey(visitor.word()) || visitors.put(visitor.id(),visitor)!=null)
                    throw new IllegalArgumentException(visitor.id());
            }
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
}
