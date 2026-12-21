package es.vecino;

import net.minecraft.block.Blocks;
import net.minecraft.entity.*;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.village.*;
import net.minecraft.world.World;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import static es.vecino.Vecino.*;

/** All calls run on the integrated server thread. No client-provided counts or items. */
final class Village {
    record Scene(Local local, UUID actor, boolean helped, int reputation, String message) {}
    private static class Ledger {
        UUID world=UUID.randomUUID();
        int x,y,z;
        boolean founded;
        String visitor;
        Map<String,UUID> actors=new HashMap<>();
        Map<String,String> receipts=new HashMap<>();
    }
    private final Path path;
    private final Ledger ledger;

    Village(MinecraftServer server) throws IOException {
        path=server.getSavePath(WorldSavePath.ROOT).resolve("vecino-v1.json").toAbsolutePath().normalize();
        ledger=Files.exists(path) ? JSON.fromJson(Files.readString(path),Ledger.class) : new Ledger();
        if(ledger==null || ledger.world==null) throw new IOException();
    }
    private void store() throws IOException {
        var tmp=Files.createTempFile(path.getParent(),"vecino-", ".tmp");
        Files.writeString(tmp,JSON.toJson(ledger));
        // A Windows indexer may briefly hold a just-replaced file open.
        for(int retry=0;;retry++) {
            try {
                Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
                return;
            } catch(AccessDeniedException busy) {
                if(retry==4) throw busy;
                java.util.concurrent.locks.LockSupport.parkNanos(5_000_000L << retry);
            }
        }
    }
    static Scene notice(String text) { return new Scene(null,null,false,0,text); }

    static Scene interact(MinecraftServer server,UUID player,UUID profile,UUID target,BlockPos bell,
                          String action) {
        try {
            var p=server.getPlayerManager().getPlayer(player);
            if(!server.isSingleplayer() || p==null || !p.isAlive() || p.isSpectator()
                    || p.getWorld().getRegistryKey()!=World.OVERWORLD)
                return notice("Visit the Overworld in singleplayer.");
            var v=new Village(server);
            var w=p.getServerWorld();
            if(action.equals("locate")) return notice(v.ledger.founded ?
                    "Village bell · "+v.ledger.x+" / "+v.ledger.y+" / "+v.ledger.z :
                    "Face a village bell and invite the neighbours.");
            if(action.equals("mine")){
                if(bell==null || !p.getPos().isInRange(Vec3d.ofCenter(bell),6)
                        || !w.getBlockState(bell).isOf(Blocks.LANTERN))
                    return notice("Stand by the mine lantern.");
                if(v.ledger.actors.containsKey("mine_ines_01"))
                    return notice("Inés is already here somewhere. Look for her red scarf in the journal.");
                return v.populate(w,bell,true);
            }
            if(action.equals("invite")) {
                if(bell==null || !p.getPos().isInRange(Vec3d.ofCenter(bell),6)
                        || !w.getBlockState(bell).isOf(Blocks.BELL)) return notice("Stand by a bell.");
                return v.invite(w,bell);
            }
            if(target==null || !(w.getEntity(target) instanceof VillagerEntity npc)
                    || !npc.isAlive() || !p.isInRange(npc,5) || !p.canSee(npc))
                return notice("Come closer to talk.");
            Local l=cast.values().stream().filter(a->target.equals(v.ledger.actors.get(a.id())))
                    .findFirst().orElse(null);
            if(l==null) return notice("This neighbour trades as usual.");
            if(l.id().equals("visitor")) l=visitors.getOrDefault(v.ledger.visitor,l);
            return v.visit(p,profile,npc,l,action);
        } catch(Exception ex) {
            return notice("Village records unavailable. Check the save before trying again.");
        }
    }

    Scene invite(ServerWorld world,BlockPos bell) throws IOException {
        return populate(world,bell,false);
    }

    Scene populate(ServerWorld world, BlockPos bell, boolean mine) throws IOException {
        if(ledger.founded && !bell.equals(new BlockPos(ledger.x,ledger.y,ledger.z)))
            return notice("Your neighbours already have a square. Use Locate.");
        ledger.x=bell.getX(); ledger.y=bell.getY(); ledger.z=bell.getZ();

        var arrivals=new ArrayList<VillagerEntity>();
        var spots=new ArrayList<BlockPos>();
        for(var pos:BlockPos.iterate(bell.add(mine?-2:-8,-2,mine?-2:-8),bell.add(mine?2:8,2,mine?2:8))) {
            if(!world.isChunkLoaded(pos) || !world.getWorldBorder().contains(pos)
                    || !world.isAir(pos) || !world.isAir(pos.up()) || (!mine && !world.isSkyVisible(pos))
                    || !world.getBlockState(pos.down()).isSideSolidFullSquare(world,pos.down(),Direction.UP)
                    || world.getBlockState(pos.down()).isOf(Blocks.MAGMA_BLOCK)) continue;
            spots.add(pos.toImmutable());
        }
        Collections.shuffle(spots,new Random(world.getSeed()^bell.asLong()));
        var it=spots.iterator();
        if(ledger.visitor==null){
            var guests=new ArrayList<>(visitors.keySet());
            ledger.visitor=guests.get(new Random(world.getSeed()+bell.asLong()).nextInt(guests.size()));
        }
        for(var slot:cast.values()) {
            if(mine && !slot.id().equals("mine_ines_01")) continue;
            if(ledger.actors.containsKey(slot.id())) continue;
            Local l=slot.id().equals("visitor") ? visitors.get(ledger.visitor) : slot;
            while(it.hasNext()) {
                var pos=it.next();
                if(!world.getOtherEntities(null,new Box(pos).stretch(0,1,0)).isEmpty()) continue;
                var npc=EntityType.VILLAGER.create(world);
                if(npc==null) break;
                npc.refreshPositionAndAngles(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
                npc.setCustomName(Text.literal(l.name()));
                npc.setCustomNameVisible(true);
                npc.setPersistent();
                var job=switch(slot.id()) {
                    case "mine_ines_01" -> VillagerProfession.TOOLSMITH;
                    case "baker","farmer" -> VillagerProfession.FARMER;
                    case "guard" -> VillagerProfession.ARMORER;
                    case "potter" -> VillagerProfession.MASON;
                    case "musician" -> VillagerProfession.FLETCHER;
                    default -> VillagerProfession.CARTOGRAPHER;
                };
                npc.setVillagerData(npc.getVillagerData().withProfession(job));
                // Keep the authored starter trade even before a workstation is claimed.
                npc.setExperience(1);
                npc.addCommandTag("vecino."+slot.id());
                npc.addCommandTag("vecino.skin."+l.id());
                String product=switch(slot.id()) {
                    case "mine_ines_01" -> "bocadillo";
                    case "baker" -> "churros";
                    case "farmer" -> "tortilla";
                    case "trader" -> "paella";
                    case "potter" -> "azulejo";
                    case "musician" -> "guitarra";
                    case "visitor" -> "abanico";
                    case "guard" -> "croquetas";
                    default -> "tomate";
                };
                var output=Registries.ITEM.get(id(product));
                npc.getOffers().add(new TradeOffer(new TradedItem(Items.EMERALD,
                        product.equals("guitarra")?3:1),new ItemStack(output),12,2,0.05f));
                if(world.spawnEntity(npc)){
                    ledger.founded=!mine;
                    ledger.actors.put(slot.id(),npc.getUuid());
                    arrivals.add(npc);
                }
                break;
            }
        }
        int added=arrivals.size();
        if(added>0) {
            try { store(); }
            catch(IOException failure){
                arrivals.forEach(Entity::discard);
                throw failure;
            }
        }
        if(mine) return notice(added==1 ? "Inés is by the lantern. Face her and open the journal."
                : "Inés needs two blocks of clear space beside the lantern.");
        if(!ledger.founded) return notice("Find a bell with open ground under the sky.");
        return notice(added+" new neighbours. Face a local and open the journal.");
    }

    Scene visit(ServerPlayerEntity p,UUID profile,VillagerEntity npc,Local l,String action)
            throws IOException {
        String prefix=profile+"/", key=prefix+l.id();
        String tag="vecino."+ledger.world+"."+profile+"."+l.id();
        String status=ledger.receipts.get(key);
        boolean paid=p.getCommandTags().contains(tag);
        if(paid && "reserved".equals(status)){
            ledger.receipts.put(key,"done");
            store();
        } else if(paid != "done".equals(status) || (!paid && status!=null))
            return notice("Transfer uncertain. No repeat deduction. Check the save backup.");
        String text="";
        if(action.equals("give") && !paid) {
            ItemStack stack=p.getMainHandStack();
            Word word=words.get(l.word());
            if(!Registries.ITEM.getId(stack.getItem()).toString().equals(word.item())
                    || stack.getCount()<l.count() || !ItemStack.areItemsAndComponentsEqual(stack,stack.getItem().getDefaultStack()))
                text="Hold "+l.count()+" × "+word.en()+" in your main hand.";
            else {
                // Reserve first. A crash before the player save suspends further deductions.
                ledger.receipts.put(key,"reserved");
                store();
                if(!p.addCommandTag(tag)) {
                    ledger.receipts.remove(key);
                    store();
                    return notice("Cannot save receipt. No item taken.");
                }
                stack.decrement(l.count());
                p.getInventory().markDirty();
                p.getServer().getPlayerManager().saveAllPlayerData();
                ledger.receipts.put(key,"done");
                store();
                paid=true;
            }
        }
        int rep=(int)ledger.receipts.entrySet().stream().filter(e->e.getKey().startsWith(prefix)
                && e.getValue().equals("done")).count();
        return new Scene(l,npc.getUuid(),paid,rep,text);
    }
}
