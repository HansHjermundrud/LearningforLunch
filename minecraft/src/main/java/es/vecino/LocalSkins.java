package es.vecino;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.util.Identifier;

/** Command tags belong to the integrated server. Only share the selected
 * texture with its renderer, never read the save or a server entity there. */
public final class LocalSkins {
    private static final ConcurrentHashMap<UUID, Identifier> active = new ConcurrentHashMap<>();

    static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> active.clear());
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof VillagerEntity) active.remove(entity.getUuid());
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!(entity instanceof VillagerEntity) || !world.getServer().isSingleplayer()) return;
            var tags = entity.getCommandTags();
            for (String slot : Vecino.cast.keySet()) {
                if (!tags.contains("vecino." + slot)) continue;
                String id = slot;
                if (slot.equals("visitor")) {
                    for (String guest : Vecino.visitors.keySet()) {
                        if (tags.contains("vecino.skin." + guest)) id = guest;
                    }
                }
                active.put(entity.getUuid(), Vecino.id("textures/entity/locals/" + id + ".png"));
                return;
            }
        });
    }

    public static Identifier lookup(VillagerEntity actor) {
        return MinecraftClient.getInstance().isInSingleplayer() ? active.get(actor.getUuid()) : null;
    }

    private LocalSkins() {}
}
