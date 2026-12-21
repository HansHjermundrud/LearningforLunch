package es.vecino;

import java.util.ArrayDeque;
import java.util.List;

/** Client-thread aggregation. Only fixed labels and bounded counts leave Minecraft. */
final class ActivityHistory {
    private record Event(String label, int count, int tick) {}
    private final ArrayDeque<Event> events = new ArrayDeque<>();
    private int[] previous;
    private boolean rain, night;

    void reset() {
        previous = null;
        events.clear();
    }

    private void record(String label, int count, int tick) {
        var last = events.peekLast();
        if (last != null && last.label.equals(label) && tick - last.tick <= 200) {
            count += events.removeLast().count;
        }
        events.addLast(new Event(label, Math.min(count, 999), tick));
        if (events.size() > 8) events.removeFirst();
    }

    String sample(int tick, int[] totals, boolean raining, boolean dark) {
        String trigger = "";
        if (previous != null) {
            if (rain != raining) record(raining ? "rain" : "clear", 1, tick);
            if (night != dark) record(dark ? "night" : "day", 1, tick);
            for (var action : Action.values()) {
                int i = action.ordinal();
                int delta = totals[i] - previous[i];
                if (delta <= 0) continue;
                record(action.label, Math.min(delta, 999), tick);
                if (action.teaches && trigger.isEmpty()) trigger = action.label;
            }
        }
        previous = totals;
        rain = raining;
        night = dark;
        return trigger;
    }

    List<String> recent(int tick) {
        while (!events.isEmpty() && tick - events.getFirst().tick > 2400) events.removeFirst();
        return events.stream().map(e -> e.label + ":" + e.count).toList();
    }

    enum Action {
        LOG(true), TORCH(true), CHEST(true), BREAD(true), STONE(true),
        DAMAGE(false), CRAFT(false), BUILD(false), FARM(false), WALK(false);

        final String label;
        final boolean teaches;
        Action(boolean teaches) {
            this.teaches = teaches;
            label = name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
