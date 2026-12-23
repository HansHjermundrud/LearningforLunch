package es.vecino;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import java.util.*;

final class SettingsScreen extends Screen {
    private static final String[] PAGES = {"Learning", "Antonio", "Bilingual pins", "Speech & Codex"};
    private final Screen parent;
    private final Options options;
    private final List<Vecino.Word> words = Vecino.words.values().stream()
            .sorted(Comparator.comparing(Vecino.Word::en)).toList();
    private final String original;
    private int page, first, x, y;

    SettingsScreen(Screen parent, Options options) {
        super(Text.literal("De guiri a vecino"));
        this.parent = parent;
        this.options = options;
        original = Vecino.JSON.toJson(options);
    }

    private static String on(boolean value) { return value ? "on" : "off"; }
    private static String pace(int ticks) {
        if(ticks==0)return "off";
        return ticks%1200==0?ticks/1200+" min":ticks/20+" s";
    }

    private static <T> T next(T value, List<T> choices) {
        return choices.get((choices.indexOf(value) + 1) % choices.size());
    }

    private void button(int offset, int row, int width, String label, Runnable action) {
        var widget = ButtonWidget.builder(Text.literal(label), b -> {
            action.run();
            if (client.currentScreen == this) {
                options.save();
                clearChildren();
                init();
                for (var child : children()) {
                    if (child instanceof ButtonWidget other && other.getX() == b.getX()
                            && other.getY() == b.getY()) {
                        setFocused(other);
                        break;
                    }
                }
            }
        }).dimensions(x + offset, y + 22 * row, width, 20).build();
        addDrawableChild(widget);
    }

    private void cell(int slot, String label, Runnable action) {
        button((slot % 2) * 152, 1 + slot / 2, 148, label, action);
    }

    @Override protected void init() {
        x = (width - 300) / 2;
        y = Math.max(18, height / 2 - 78);
        var o = options;
        button(0, 0, 52, "< Prev", () -> page = (page + 3) % 4);
        button(56, 0, 188, 1 + page + "/4  " + PAGES[page], () -> page = (page + 1) % 4);
        button(248, 0, 52, "Next >", () -> page = (page + 1) % 4);
        switch (page) {
            case 0 -> {
                cell(0, "Quiet: " + on(o.quiet), () -> o.quiet = !o.quiet);
                cell(1, "Difficulty: " + o.difficulty, () ->
                        o.difficulty = next(o.difficulty, List.of("gentle", "steady", "challenge")));
                cell(2, "Labels: " + o.language, () ->
                        o.language = next(o.language, List.of("auto", "both", "english", "spanish")));
                cell(3, "Hints: " + on(o.hints), () -> o.hints = !o.hints);
                cell(4, "Recall target: " + o.threshold, () -> o.threshold = o.threshold % 5 + 1);
                cell(5, "Reviews: " + pace(o.reviewPace), () ->
                        o.reviewPace = next(o.reviewPace, List.of(0, 3600, 7200, 12000, 24000)));
                cell(6, "History: " + on(o.history), () -> o.history = !o.history);
                cell(7, "Tutor pace: " + pace(o.frequency), () ->
                        o.frequency = next(o.frequency, List.of(0, 600, 1200, 1800, 3600, 6000, 12000)));
                button(0, 5, 96, "Gentle preset", () -> o.preset("gentle"));
                button(102, 5, 96, "Steady preset", () -> o.preset("steady"));
                button(204, 5, 96, "Challenge preset", () -> o.preset("challenge"));
            }
            case 1 -> {
                cell(0, "Style: " + o.personality, () ->
                        o.personality = next(o.personality, List.of("calm", "friendly", "playful")));
                cell(1, "Side: " + (o.left ? "left" : "right"), () -> o.left = !o.left);
                cell(2, "Portrait: " + o.size + " px", () -> o.size = next(o.size, List.of(48, 72, 96, 120)));
                cell(3, "Duration: " + o.duration / 20 + " s", () ->
                        o.duration = next(o.duration, List.of(60, 120, 200, 240, 300, 400, 600)));
                cell(4, "Voice: " + on(o.voice), () -> o.voice = !o.voice);
                cell(5, "Volume: " + o.volume + "%", () -> o.volume = (o.volume + 10) % 110);
                cell(6, "Speech speed: " + (o.autoSpeed?"auto":o.speed), () -> {
                    if(o.autoSpeed){o.autoSpeed=false; o.speed=-3;}
                    else if(o.speed==3)o.autoSpeed=true;
                    else o.speed++;
                });
                cell(8, "Celebrations: "+on(o.celebrations), () -> o.celebrations=!o.celebrations);
                cell(7, "Jokes: " + on(o.jokes), () -> o.jokes = !o.jokes);
            }
            case 3 -> {
                cell(0,"Voice: "+on(o.voice),()->o.voice=!o.voice);
                cell(1,"Test voice / Retry",()->{
                    if(o.voice && !o.quiet && o.volume>0) Antonio.audio(TutorialScreen.SAMPLE,VecinoClient.speechSpeed());
                    else Antonio.voiceStatus="Enable voice and volume, turn quiet off";
                });
                cell(2,"Codex: "+on(o.codex),()->{
                    o.codex=!o.codex;
                    if(!o.codex)o.assessment=false;
                });
                cell(3,"Test connection",Antonio::probe);
                cell(4,"Send free text: "+on(o.assessment),()->o.assessment=o.codex && !o.assessment);
                cell(5,"Call limit: "+o.budget,()->o.budget=next(o.budget,List.of(0,2,5,10,25,50,100,250,500,1000)));
            }
            case 2 -> {
                for (int i = 0; i < 8 && first + i < words.size(); i++) {
                    var w = words.get(first + i);
                    cell(i, (o.pins.contains(w.id()) ? "[x] " : "[ ] ") + w.en(), () -> {
                        if (!o.pins.add(w.id())) o.pins.remove(w.id());
                    });
                }
                cell(8, "< Previous words", () -> first = first == 0 ?
                        Math.max(0, (words.size() - 1) / 8 * 8) : first - 8);
                cell(9, "More words >", () -> first = first + 8 >= words.size() ? 0 : first + 8);
            }
        }
        button(0, 6, 148, "Undo changes", () -> o.restore(original));
        button(152, 6, 148, "Done", this::close);
    }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        if(page==3){
            int calls=VecinoClient.lesson==null?0:VecinoClient.lesson.calls;
            String[] notes={
                Antonio.voiceStatus,
                Antonio.status()+(VecinoClient.lesson==null?"":"   "+VecinoClient.lesson.latencyMs+" ms"),
                calls+"/"+options.budget+" calls this visit"+(options.codex && calls>=options.budget?" - budget reached":""),
                "Codex sends lesson context and actions online.",
                "Free text also sends replies. Usage limits apply."
            };
            for(int i=0;i<notes.length;i++)
                context.drawCenteredTextWithShadow(textRenderer,notes[i],width/2,y+89+9*i,0xffe6bb);
        }
        String header = options.saveFailed ? "Settings unavailable - check backup" :
                title.getString();
        context.drawCenteredTextWithShadow(textRenderer, header, width / 2, y - 14, 0xffffff);
    }

    @Override public void close() {
        options.save();
        client.setScreen(parent);
    }
}
