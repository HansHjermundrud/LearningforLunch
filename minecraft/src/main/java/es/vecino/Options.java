package es.vecino;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

final class Options {
    private transient Path path;
    private transient boolean readOnly;
    transient boolean saveFailed;
    UUID profile = UUID.randomUUID();
    boolean codex, assessment;
    int budget=1000;
    // Vanilla movement and recipe notifications occupy the right side.
    boolean quiet, left = true, voice, hidePortrait;
    boolean dismissKeyChecked, tutorialComplete, autoSpeed;
    boolean celebrations = true;
    boolean hints = true, history = true, jokes = true;
    int size = 72, duration = 300, frequency = 1800, reviewPace = 12000;
    int threshold = 2, volume = 70, speed;
    private int labelVersion = 1;
    String language = "auto", personality = "friendly", difficulty = "steady";
    Set<String> pins = new HashSet<>();

    // Offline launchers can change the player's UUID at every start. Keep only
    // a random identifier in the save. Online preferences stay on this device.
    static UUID worldId(Path save) throws IOException {
        Path marker = save.resolve("vecino-world-id.txt");
        if (Files.notExists(marker, LinkOption.NOFOLLOW_LINKS))
            Files.writeString(marker, UUID.randomUUID().toString(), StandardOpenOption.CREATE_NEW);
        if (!Files.isRegularFile(marker, LinkOption.NOFOLLOW_LINKS) || Files.size(marker) != 36)
            throw new IOException("Invalid Antonio world identifier");
        return UUID.fromString(Files.readString(marker));
    }

    static Options forWorld(Path directory, Path save) {
        try {
            // Keep legacy player UUID files out of the world lookup namespace.
            return load(directory.resolve("worlds"), worldId(save));
        } catch (IOException | RuntimeException error) {
            return unavailable();
        }
    }

    private static Options unavailable() {
        Options options = new Options();
        options.readOnly = options.saveFailed = options.quiet = true;
        return options;
    }

    static Options load(Path directory, UUID worldId) {
        Path path = directory.resolve(worldId + ".json");
        Options options = new Options();
        try {
            if (Files.notExists(path)) {
                options.voice = true;
                options.path = path;
                options.save();
                return options;
            }
            var json = com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            if (!json.has("profile")) throw new IllegalArgumentException("Missing profile");
            Options saved = Vecino.JSON.fromJson(json, Options.class);
            if (saved.profile == null || saved.pins == null ||
                !List.of("auto", "both", "english", "spanish").contains(saved.language) ||
                !List.of("calm", "friendly", "playful").contains(saved.personality) ||
                !List.of("gentle", "steady", "challenge").contains(saved.difficulty))
                throw new IllegalArgumentException("Invalid preferences");
            saved.budget = Math.clamp(saved.budget, 0, 1000);
            saved.size = Math.clamp(saved.size, 32, 120);
            saved.duration = Math.clamp(saved.duration, 20, 600);
            saved.threshold = Math.clamp(saved.threshold, 1, 10);
            saved.speed = Math.clamp(saved.speed, -3, 3);
            saved.volume = Math.clamp(saved.volume, 0, 100);
            saved.frequency = saved.frequency <= 0 ? 0 : Math.max(saved.frequency, 600);
            saved.reviewPace = saved.reviewPace <= 0 ? 0 : Math.max(saved.reviewPace, 1200);
            saved.path = path;
            // Older beginner worlds forced Both for every item. They did not
            // record whether a player had deliberately selected that same mode.
            // Store the migration once so future explicit choices survive reload.
            if (!json.has("labelVersion") || saved.labelVersion < 1) {
                saved.labelVersion = 1;
                if (saved.difficulty.equals("gentle") && saved.language.equals("both")) {
                    saved.language = "auto";
                    saved.save();
                }
            }
            return saved;
        } catch (IOException | RuntimeException error) {
            // Leave damaged settings and their original profile pointer available for recovery.
            return unavailable();
        }
    }

    void save() {
        if (readOnly || path == null) return;
        try {
            Files.createDirectories(path.getParent());
            var tmp = Files.createTempFile(path.getParent(), "options-", ".tmp");
            try {
                Files.writeString(tmp, Vecino.JSON.toJson(this));
                try {
                    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
                }
                saveFailed = false;
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException | SecurityException error) {
            saveFailed = true;
        }
    }

    static int speedFor(String name){
        return switch(name){ case "gentle" -> -3; case "challenge" -> 0; default -> -1; };
    }

    void preset(String name) {
        difficulty = name;
        autoSpeed = true;
        speed = speedFor(name);
        duration = name.equals("gentle") ? 400 : 300;
        hints = !name.equals("challenge");
        threshold = switch (name) { case "gentle" -> 3; case "challenge" -> 1; default -> 2; };
        frequency = switch (name) { case "gentle" -> 3600; case "challenge" -> 1200; default -> 1800; };
        reviewPace = frequency * 2;
        language = "auto";
    }

    void restore(String json) {
        Options old = Vecino.JSON.fromJson(json, Options.class);
        codex=old.codex; assessment=old.assessment; budget=old.budget;
        quiet = old.quiet;
        hidePortrait = old.hidePortrait;
        left = old.left;
        voice = old.voice;
        hints = old.hints;
        history = old.history;
        jokes = old.jokes;
        celebrations = old.celebrations;
        size = old.size;
        duration = old.duration;
        frequency = old.frequency;
        reviewPace = old.reviewPace;
        threshold = old.threshold;
        volume = old.volume;
        autoSpeed = old.autoSpeed;
        speed = old.speed;
        language = old.language;
        personality = old.personality;
        difficulty = old.difficulty;
        pins = old.pins;
    }
}
