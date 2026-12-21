package es.vecino;

import java.util.List;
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

    void reset() {
        epoch++;
        sampling = false;
        ready = "";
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
            if (player != null) {
                var stats = player.getStatHandler();
                for (var b : Registries.BLOCK.iterateEntries(BlockTags.LOGS))
                    totals[LOG.ordinal()] += stats.getStat(Stats.MINED.getOrCreateStat(b.value()));
                totals[TORCH.ordinal()] = stats.getStat(Stats.USED.getOrCreateStat(Items.TORCH));
                totals[CHEST.ordinal()] = stats.getStat(Stats.CUSTOM.getOrCreateStat(Stats.OPEN_CHEST));
                totals[BREAD.ordinal()] = stats.getStat(Stats.USED.getOrCreateStat(Items.BREAD));
                totals[STONE.ordinal()] = stats.getStat(Stats.MINED.getOrCreateStat(Blocks.STONE));
                totals[DAMAGE.ordinal()] = stats.getStat(Stats.CUSTOM.getOrCreateStat(Stats.DAMAGE_TAKEN));
                totals[CRAFT.ordinal()] = stats.getStat(Stats.CRAFTED.getOrCreateStat(Items.CRAFTING_TABLE))
                        + stats.getStat(Stats.CRAFTED.getOrCreateStat(Items.STICK))
                        + stats.getStat(Stats.CRAFTED.getOrCreateStat(Items.TORCH));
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
                    ready = history.sample(now, totals, rain, night);
                }
            });
        });
        return fact;
    }
}
