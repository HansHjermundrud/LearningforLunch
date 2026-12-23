package es.vecino;

import java.util.List;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.item.Item;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.stat.Stats;
import static es.vecino.ActivityHistory.Action.*;

/** Poll integrated-server stats twice per second without blocking the client. */
final class GameplayContext {
    private final ActivityHistory history = new ActivityHistory();
    private int epoch, now;
    private boolean sampling;
    private String ready = "";
    private final Set<Item> crafted = new HashSet<>();
    private final ArrayDeque<Item> discoveries = new ArrayDeque<>();
    private boolean baseline;
    private int[] previousActivities;
    private final List<Activities.Entry> changes=new ArrayList<>();

    List<Activities.Entry> takeChanges(){
        if(changes.isEmpty())return List.of();
        var batch=List.copyOf(changes);
        changes.clear();
        return batch;
    }

    Item nextCraft(){ return discoveries.pollFirst(); }
    void clearCrafts(){ discoveries.clear(); }

    void reset() {
        epoch++;
        sampling = false;
        ready = "";
        crafted.clear();
        discoveries.clear();
        previousActivities=null;
        changes.clear();
        baseline=false;
        history.reset();
    }

    List<String> recent() {
        return history.recent(now);
    }

    String tick(MinecraftClient client, int tick) {
        now = tick;
        var server = client.getServer();
        if (server == null || client.player == null) return "";
        String fact = ready;
        ready = "";
        if (sampling || tick != 1 && tick % 10 != 0) return fact;
        var id = client.player.getUuid();
        int generation = epoch;
        sampling = true;
        server.execute(() -> {
            var player = server.getPlayerManager().getPlayer(id);
            int[] totals = new int[values().length];
            int[] activities=player==null?null:Activities.totals(player.getStatHandler());
            var made = new ArrayList<Item>();
            if (player != null) {
                var stats = player.getStatHandler();
                for (var b : Registries.BLOCK.iterateEntries(BlockTags.LOGS))
                    totals[LOG.ordinal()] += stats.getStat(Stats.MINED.getOrCreateStat(b.value()));
                totals[TORCH.ordinal()] = stats.getStat(Stats.USED.getOrCreateStat(Items.TORCH));
                totals[CHEST.ordinal()] = stats.getStat(Stats.CUSTOM.getOrCreateStat(Stats.OPEN_CHEST));
                totals[BREAD.ordinal()] = stats.getStat(Stats.USED.getOrCreateStat(Items.BREAD));
                totals[STONE.ordinal()] = stats.getStat(Stats.MINED.getOrCreateStat(Blocks.STONE));
                totals[DAMAGE.ordinal()] = stats.getStat(Stats.CUSTOM.getOrCreateStat(Stats.DAMAGE_TAKEN));
                for(var stat:Stats.CRAFTED){
                    int count=stats.getStat(stat);
                    if(count>0){
                        made.add(stat.getValue());
                        totals[CRAFT.ordinal()]+=count;
                    }
                }
                totals[BUILD.ordinal()] = stats.getStat(Stats.USED.getOrCreateStat(Items.COBBLESTONE))
                        + stats.getStat(Stats.USED.getOrCreateStat(Items.OAK_PLANKS));
                totals[FARM.ordinal()] = stats.getStat(Stats.USED.getOrCreateStat(Items.WHEAT_SEEDS));
                // Count stretches of 20 metres instead of transmitting distance or coordinates.
                totals[WALK.ordinal()] = stats.getStat(Stats.CUSTOM.getOrCreateStat(Stats.WALK_ONE_CM)) / 2000;
            }
            var world = server.getOverworld();
            boolean rain = world.isRaining(), night = world.isNight();
            client.execute(() -> {
                if (generation != epoch) return;
                sampling = false;
                if (player != null && client.getServer() == server && client.player != null &&
                        id.equals(client.player.getUuid())) {
                    if(previousActivities!=null){
                        var entries=Activities.entries();
                        for(int i=0;i<activities.length;i++)
                            if(activities[i]>previousActivities[i])changes.add(entries.get(i));
                    }
                    previousActivities=activities;
                    ready = history.sample(now, totals, rain, night);
                    // Existing vanilla statistics establish history when joining a world.
                    for(Item item:made) if(crafted.add(item) && baseline) discoveries.addLast(item);
                    baseline=true;
                }
            });
        });
        return fact;
    }
}
