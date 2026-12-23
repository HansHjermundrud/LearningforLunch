package es.vecino;

import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundCategory;

/** Transient mix for Antonio's voice. The player's options are never changed. */
public final class TutorMusic {
    private static volatile boolean speaking;
    private static int latest;

    private TutorMusic() {}

    public static float adjust(SoundCategory category, float volume) {
        if (speaking && (category == SoundCategory.MUSIC || category == SoundCategory.RECORDS))
            return volume * 0.2f;
        return volume;
    }

    // The voice worker is serial. Earlier completions must not unduck the next line.
    static void speech(int id, boolean starting) {
        if (starting) latest = id;
        else if (id != latest) return;
        setSpeaking(starting);
    }

    static void reset() {
        setSpeaking(false);
    }

    private static void setSpeaking(boolean value) {
        if (speaking == value) return;
        speaking = value;
        var client = MinecraftClient.getInstance();
        // In 1.21.1 a non-master refresh recomputes every running source through
        // getAdjustedVolume, including jukeboxes. Read the current slider each time.
        client.getSoundManager().updateSoundVolume(SoundCategory.MUSIC,
                client.options.getSoundVolume(SoundCategory.MUSIC));
    }
}
