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
    boolean quiet, left, voice, hidePortrait;
    boolean dismissKeyChecked;
    boolean hints = true, history = true, jokes = true;
    int size = 72, duration = 120, frequency = 6000, reviewPace = 12000;
    int threshold = 2, volume = 70, speed;
    String language = "auto", personality = "friendly", difficulty = "steady";
    Set<String> pins = new HashSet<>();

    static Options load(UUID playerId) {
        return load(Lessons.home.resolve("settings"), playerId);
    }

    static Options load(Path directory, UUID playerId) {
        Path path = directory.resolve(playerId + ".json");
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
            saved.frequency = saved.frequency <= 0 ? 0 : Math.max(saved.frequency, 1200);
            saved.reviewPace = saved.reviewPace <= 0 ? 0 : Math.max(saved.reviewPace, 1200);
            saved.path = path;
            return saved;
        } catch (IOException | RuntimeException error) {
            // Leave damaged settings and their original profile pointer available for recovery.
            options.readOnly = options.saveFailed = options.quiet = true;
            return options;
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

    void preset(String name) {
        difficulty = name;
        hints = !name.equals("challenge");
        threshold = switch (name) { case "gentle" -> 3; case "challenge" -> 1; default -> 2; };
        frequency = switch (name) { case "gentle" -> 12000; case "challenge" -> 3600; default -> 6000; };
        reviewPace = frequency * 2;
        language = name.equals("gentle") ? "both" : "auto";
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
        size = old.size;
        duration = old.duration;
        frequency = old.frequency;
        reviewPace = old.reviewPace;
        threshold = old.threshold;
        volume = old.volume;
        speed = old.speed;
        language = old.language;
        personality = old.personality;
        difficulty = old.difficulty;
        pins = old.pins;
    }
}
