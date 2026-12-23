package es.vecino;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import java.util.Locale;

public final class ClientNames {
    private ClientNames() {}

    public static boolean active() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.isOnThread() && client.player != null
                && client.isInSingleplayer() && VecinoClient.opts != null && VecinoClient.lesson != null;
    }

    public static void settings(Screen parent) {
        if (active()) MinecraftClient.getInstance().setScreen(new SettingsScreen(parent, VecinoClient.opts));
    }

    private static Vecino.Word visible(ItemStack stack) {
        if (!active()) return null;
        var word = VecinoClient.lookup(stack);
        var lesson = VecinoClient.lesson;
        return word != null && lesson.pending() && lesson.state.word().equals(word.id()) ? null : word;
    }

    public static Text display(ItemStack stack, Text original) {
        var word = visible(stack);
        if (word == null) return original;
        return switch (VecinoClient.level(word)) {
            case 1 -> Text.literal(word.en() + " / " + word.es()).setStyle(original.getStyle());
            case 2 -> Text.literal(word.es()).setStyle(original.getStyle());
            default -> original;
        };
    }

    public static boolean matches(ItemStack stack, String query) {
        var word = visible(stack);
        if (word == null || VecinoClient.level(word)==0) return false;
        if (word.en().toLowerCase(Locale.ROOT).contains(query)
                || word.es().toLowerCase(Locale.ROOT).contains(query)) return true;
        for (String alias : word.aliases()) {
            if (alias.toLowerCase(Locale.ROOT).contains(query)) return true;
        }
        return false;
    }
}
