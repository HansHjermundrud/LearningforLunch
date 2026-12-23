package es.vecino;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.AdvancementFrame;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import static es.vecino.VecinoClient.*;

/** Client-thread only. An award decorates a normal caption, never a lesson or a Screen. */
public final class Advancements {
    private static final Set<Identifier> seen = new HashSet<>();
    private static AdvancementEntry waiting, current;
    private static long ready, expires, lastFree;
    private static int freeTicks, count, duration;
    private static String heading, spanish, english;

    static void reset() {
        waiting = current = null;
        seen.clear();
        count = freeTicks = 0;
        lastFree = -1;
    }

    private static boolean enabled() {
        return opts != null && lesson != null && opts.tutorialComplete && !opts.saveFailed
                && opts.celebrations && !opts.quiet && opts.frequency > 0;
    }

    private static int rank(AdvancementEntry entry) {
        return switch (entry.value().display().orElseThrow().getFrame()) {
            case CHALLENGE -> 3;
            case GOAL -> 2;
            case TASK -> 1;
        };
    }

    public static void earned(AdvancementEntry entry) {
        var c = MinecraftClient.getInstance();
        if (!enabled() || c.world == null || c.player == null || !c.isInSingleplayer()
                || entry.value().display().isEmpty() || !seen.add(entry.id())) return;
        // Coalesce a burst into one celebration, highlighting the most significant award.
        long now = c.world.getTime();
        if (waiting == null || now > expires) {
            count = freeTicks = 0;
            waiting = entry;
            ready = now + 120; // Leave the vanilla toast its own reading window.
        } else if (rank(entry) >= rank(waiting)) {
            waiting = entry;
        }
        count++;
        expires = now + 1800;
    }

    /** Called after ordinary queued actions, when safe, HUD visible and hands free. */
    static boolean tryShow() {
        if (waiting == null) return false;
        long now = MinecraftClient.getInstance().world.getTime();
        if (!enabled() || now > expires) {
            waiting = null;
            return false;
        }
        if (remaining > 0 || lesson.pending() || lesson.busy) return false;
        if (now != lastFree) {
            freeTicks = now == lastFree + 1 ? freeTicks + 1 : 1;
            lastFree = now;
        }
        if (now < ready || freeTicks < 40) return false;
        current = waiting;
        waiting = null;
        var display = current.value().display().orElseThrow();
        heading = display.getTitle().getString() + (count > 1 ? "  +" + (count - 1) : "");
        var line = switch (current.id().toString()) {
            case "minecraft:story/mine_stone" -> "¡La Edad de Piedra!|The Stone Age!";
            case "minecraft:story/iron_tools" -> "¡Ya tienes un pico de hierro!|You have an iron pickaxe!";
            case "minecraft:story/mine_diamond" -> "¡Diamantes! ¡Qué brillo!|Diamonds! What a sparkle!";
            case "minecraft:story/enter_the_nether" -> "¡Al Nether! ¡Qué calor!|Into the Nether! It's hot!";
            case "minecraft:the_end/kill_dragon" -> "¡Has vencido al dragón!|You defeated the dragon!";
            default -> switch (display.getFrame()) {
                case CHALLENGE -> "¡Reto superado! ¡Qué nivel!|Challenge complete! What skill!";
                case GOAL -> "¡Objetivo cumplido!|Goal achieved!";
                case TASK -> "¡Lo has conseguido!|You did it!";
            };
        };
        spanish = line.substring(0, line.indexOf('|'));
        english = line.substring(line.indexOf('|') + 1);
        show("celebrate", spanish + "\n" + english, heading);
        duration = remaining;
        Antonio.narrate(spanish);
        return true;
    }

    private static final int[] COLORS = {0xffffcc55, 0xff62fbd9, 0xffff8364, 0xffacf5ff, 0xffed9eff};

    /** Bursts follow ballistic arcs along the edges. Keep the crosshair and hotbar clear. */
    private static void fireworks(DrawContext d, int width, int height, double t) {
        for (int i = 0; i < 10; i++) {
            double age = t - i * .33;
            if (age < 0 || age > 1.15) continue;
            int origin = width * (8 + i * 7 % 13) / 100;
            int y0 = height * (21 + i * 29 % 47) / 100;
            for (int j = 0; j < 18; j++) {
                double angle = Math.PI * j / 9 + i;
                double radius = (42 + j % 4 * 12) * age;
                int x = origin + (int)(radius * Math.cos(angle));
                int y = y0 + (int)(radius * Math.sin(angle) + 61 * age * age);
                if (x > width / 3 || y >= height - 54) continue;
                if (i % 2 == 1) x = width - x;
                int color = COLORS[(i + j) % COLORS.length];
                int r = age < .5 ? 2 : 1;
                d.fill(x-r, y-1, x+r, y+1, color);
                if (j % 3 == 0) d.fill(x-1, y-r-1, x+1, y+r+1, color);
            }
        }
    }

    private static void line(DrawContext d, String text, int center, int y, int width, float size, int color) {
        var font = MinecraftClient.getInstance().textRenderer;
        var m = d.getMatrices();
        float scale = Math.min(size, width / (float)Math.max(1, font.getWidth(text)));
        m.push();
        m.translate(center, y, 0);
        m.scale(scale, scale, 1);
        d.drawCenteredTextWithShadow(font, text, 0, 0, color);
        m.pop();
    }

    static boolean draw(DrawContext d) {
        if (current == null || !pose.equals("celebrate")) return false;
        int width = d.getScaledWindowWidth(), height = d.getScaledWindowHeight();
        int panel = Math.min(390, width - 20), x = (width - panel) / 2;
        // Clear the vanilla tutorial toast while reserving room below for the hotbar.
        int y = Math.min(34, Math.max(0, height - 85 - 24));
        double t = Math.max(0, duration - remaining) / 20.0;
        boolean calm = opts.personality.equals("calm");
        var display = current.value().display().orElseThrow();
        int gold = display.getFrame() == AdvancementFrame.CHALLENGE ? 0xffed9eff : 0xffffd16c;
        if (!calm && t < 4.2) {
            d.fillGradient(0, 0, width, height / 2, 0x7f302450, 0x00302450);
            fireworks(d, width, height, t);
        }
        d.fill(x-2, y, x+panel+2, y+85, 0xb00c1220);
        d.fill(x, y+1, x+panel, y+83, gold);
        d.fillGradient(x+1, y+3, x+panel-1, y+82, 0xff173142, 0xff101827);
        int portrait = opts.hidePortrait ? 0 : Math.min(65, opts.size);
        int available = panel - portrait - 56;
        int center = x + portrait + 6 + available / 2;
        if (portrait > 0) {
            int lift = calm ? 0 : (int)(4 * Math.sin(Math.PI * Math.min(1, t / .65)));
            String frame = Personality.frame("cheer", t, opts.jokes, opts.personality);
            d.drawTexture(Vecino.id("textures/tutor/" + frame + ".png"), x + 4, y + 42 - portrait/2 - lift,
                    portrait, portrait, 0, 0, 512, 512, 512, 512);
        }
        line(d, "ANTONIO  •  ADVANCEMENT", center, y+9, available, 1, 0xff98eada);
        line(d, heading, center, y+23, available, 1.5f, gold);
        line(d, spanish, center, y+42, available, 1.1f, 0xfffff4da);
        line(d, english, center, y+55, available, 1, 0xfface8ff);
        String key = Antonio.canReplay() ? "[" + replay.getBoundKeyLocalizedText().getString() + "] Replay    " : "";
        line(d, key + "[" + later.getBoundKeyLocalizedText().getString() + "] Hide", center, y+69, available, 1, 0xffbdd1dc);
        var m = d.getMatrices();
        m.push();
        m.translate(x+panel-40, y+26, 0);
        m.scale(2, 2, 1);
        d.drawItem(display.getIcon(), 0, 0);
        m.pop();
        d.fill(x, y+81, x+panel*Math.min(duration, remaining)/duration, y+83, 0xff62fbd9);
        return true;
    }
}
