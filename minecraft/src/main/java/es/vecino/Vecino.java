package es.vecino;

import com.google.gson.*;
import net.minecraft.util.Identifier;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Vecino {
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    record Word(String id, String en, String es, String example, String englishExample, String[] aliases, String item) {}
    static final Map<String,Word> words = new LinkedHashMap<>(), items = new HashMap<>();
    static Identifier id(String path) { return Identifier.of("vecino",path); }
    static byte[] resource(String path) throws IOException {
        // Other mods can ship files named runtime/index.txt or worker/bridge.py.
        // Load executable resources only from this mod's own Fabric container.
        var mod=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("vecino").orElseThrow();
        return java.nio.file.Files.readAllBytes(mod.findPath(path).orElseThrow(()->new FileNotFoundException(path)));
    }
    static String data(String name) throws IOException {
        return new String(resource("assets/vecino/"+name+".json"), StandardCharsets.UTF_8);
    }
    static void loadWords() {
        try {
            for (var w : JSON.fromJson(data("words"), Word[].class)) {
                if (words.put(w.id,w)!=null) throw new IllegalArgumentException(w.id);
                if (w.item!=null) items.put(w.item,w);
            }
        } catch (IOException ex) { throw new UncheckedIOException(ex); }
    }
}
