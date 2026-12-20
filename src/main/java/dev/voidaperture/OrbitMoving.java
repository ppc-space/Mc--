package dev.voidaperture;

import dev.voidaperture.orbit.OrbitRelocation;
import dev.voidaperture.orbitprint.OrbitPrint;
import dev.voidaperture.orbitprint.Printer;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.ForgeHooks;

/** One token authority in the overworld's storage, shared by all dimensions of this save. */
final class OrbitMoving extends SavedData {
    private static final String KEY="void_aperture_orbit_moving", TOKEN="OrbitMove";
    private UUID world=UUID.randomUUID();
    private final Map<UUID,OrbitRelocation> grants=new HashMap<>();
    private CompoundTag unreadable;
    private OrbitMoving(){}
    private static OrbitMoving get(ServerLevel l){
        return l.getServer().overworld().getDataStorage().computeIfAbsent(OrbitMoving::load,OrbitMoving::new,KEY);
    }
    private static OrbitRelocation.Site site(ServerLevel l,BlockPos p){
        return new OrbitRelocation.Site(l.dimension().location().toString(),p.asLong());
    }
    static boolean active(ServerLevel l,OrbitMachine.Station s){
        if(!s.printed)return true;
        var authority=get(l);if(authority.unreadable!=null)return false;
        var grant=authority.grants.get(s.id);
        return grant==null||grant.owner().equals(s.owner)&&site(l,s.origin).equals(grant.active());
    }
    private void checkpoint(ServerLevel l){
        setDirty();l.getServer().overworld().getDataStorage().save();
    }
    static boolean seal(ServerLevel l,ServerPlayer p,OrbitMachine.Station s,BooleanSupplier hasJobs){
        if(!l.getServer().isSameThread()||s==null||!s.printed||hasJobs==null||p.isCreative()
            ||!OrbitMachine.may(l,p,s.origin)||s.outputMask!=0||hasJobs.getAsBoolean())return false;
        var data=OrbitMachine.get(l);var printer=OrbitMachine.command(l,s.origin,s.owner);
        if(data.stations.get(s.origin)!=s||printer==null||printer.isWarp())return false;
        for(var a:s.arms.values())if(a.enabled()||a.ledger().sample()!=null||a.ledger().buffer()!=0)return false;
        BlockPos core=printer.corePosition();
        if(!OrbitMachine.may(l,p,core)||l.getBlockEntity(core)!=printer
            ||!printer.verifyProduction(at->l.mayInteract(p,at)))return false;
        int empty=p.getInventory().getFreeSlot();if(empty<0||!p.getInventory().items.get(empty).isEmpty())return false;
        if(ForgeHooks.onBlockBreakEvent(l,p.gameMode.getGameModeForPlayer(),p,core)<0
            ||l.getBlockEntity(core)!=printer||!p.getInventory().items.get(empty).isEmpty())return false;
        var auth=get(l);if(auth.unreadable!=null)return false;
        var at=site(l,s.origin);
        var old=auth.grants.get(s.id);
        var previous=old==null?OrbitRelocation.initial(auth.world,s.owner,s.id,at):old;
        var next=previous.seal(s.owner,at,UUID.randomUUID(),true);
        if(next==previous)return false;
        next=new OrbitRelocation(next.world(),p.getUUID(),next.station(),next.generation(),null,next.nonce());
        var encoded=new ItemStack(OrbitPrint.printerItem());
        if(encoded.isEmpty())return false;
        encoded.getOrCreateTag().put(TOKEN,encodeToken(next.token()));
        auth.grants.put(s.id,next);auth.checkpoint(l);
        if(!l.removeBlock(core,false)){
            if(old==null)auth.grants.remove(s.id);else auth.grants.put(s.id,old);
            auth.checkpoint(l);return false;
        }
        // Authority already denies the old site. Never undo it after changing the blocks.
        if(!data.detachForMove(s))return false;
        p.getInventory().items.set(empty,encoded);p.getInventory().setChanged();
        return true;
    }
    /** Seal the old site before handover; physical work is planned and reversible until it succeeds. */
    static boolean sealDismantle(ServerLevel l,ServerPlayer p,OrbitMachine.Station s,
            Function<ItemStack,Boolean> physical){
        var data=OrbitMachine.get(l);var auth=get(l);
        if(auth.unreadable!=null||data.stations.get(s.origin)!=s||data.claims.get(s.origin)!=s)return false;
        var at=site(l,s.origin);var old=auth.grants.get(s.id);
        var previous=old==null?OrbitRelocation.initial(auth.world,s.owner,s.id,at):old;
        var next=previous.seal(s.owner,at,UUID.randomUUID(),true);
        if(next==previous)return false;
        next=new OrbitRelocation(next.world(),p.getUUID(),next.station(),next.generation(),null,next.nonce());
        var core=new ItemStack(OrbitPrint.printerItem());
        if(core.isEmpty())return false;
        core.getOrCreateTag().put(TOKEN,encodeToken(next.token()));
        auth.grants.put(s.id,next);auth.checkpoint(l);
        boolean committed=false;
        try{
            committed=Boolean.TRUE.equals(physical.apply(core));
            if(!committed)return false;
            // No callbacks run between the physical commit and detaching the same authoritative station.
            if(!data.detachForMove(s))throw new IllegalStateException("Orbit dismantle station changed");
            return true;
        }finally{
            if(!committed){
                if(old==null)auth.grants.remove(s.id);else auth.grants.put(s.id,old);
                auth.checkpoint(l);
            }
        }
    }
    static boolean isToken(ItemStack item){
        return !item.isEmpty()&&item.is(OrbitPrint.printerItem())&&item.hasTag()&&item.getTag().contains(TOKEN);
    }
    /** Call after verifying the destination console/structure. The installation callback must not spend a new proof. */
    static boolean redeem(ServerLevel l,ServerPlayer p,BlockPos console,Printer printer,ItemStack proof,Function<UUID,Boolean> install){
        if(!l.getServer().isSameThread()||!isToken(proof)||proof.getCount()!=1||p.isCreative()
            ||proof!=p.getMainHandItem()||!OrbitMachine.may(l,p,console)
            ||printer==null||OrbitMachine.command(l,console,p.getUUID())!=printer
            ||!printer.verifyProduction(at->l.mayInteract(p,at)))return false;
        if(printer.isWarp()||!applyToken(l,p,console,proof,install))return false;
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(OrbitPrint.printerItem()));
        p.getInventory().setChanged();return true;
    }
    // The caller has already validated all 2,023 positions and the server-side escrow.
    static boolean applyToken(ServerLevel l,ServerPlayer p,BlockPos console,ItemStack proof,Function<UUID,Boolean> install){
        if(!isToken(proof)||proof.getCount()!=1||p.isCreative()||p.serverLevel()!=l||!l.getServer().isSameThread())return false;
        OrbitRelocation.Token token;
        try{token=decodeToken(proof.getTag().getCompound(TOKEN));}
        catch(RuntimeException malformed){return false;}
        var auth=get(l);if(auth.unreadable!=null)return false;
        var old=auth.grants.get(token.station());if(old==null)return false;
        var next=old.redeem(auth.world,old.owner(),token,site(l,console),true);
        if(next==old)return false;
        next=new OrbitRelocation(next.world(),p.getUUID(),next.station(),next.generation(),next.active(),null);
        auth.grants.put(token.station(),next);auth.checkpoint(l);
        if(!Boolean.TRUE.equals(install.apply(token.station()))){
            auth.grants.put(token.station(),old);auth.checkpoint(l);return false;
        }
        return true;
    }
    private static CompoundTag encodeToken(OrbitRelocation.Token token){
        var n=new CompoundTag();
        n.putUUID("world",token.world());n.putUUID("owner",token.owner());n.putUUID("station",token.station());
        n.putLong("version",token.generation());n.putUUID("nonce",token.nonce());return n;
    }
    private static OrbitRelocation.Token decodeToken(CompoundTag n){
        if(!n.contains("version",Tag.TAG_LONG))throw new IllegalArgumentException("generation");
        return new OrbitRelocation.Token(n.getUUID("world"),n.getUUID("owner"),n.getUUID("station"),
            n.getLong("version"),n.getUUID("nonce"));
    }
    private static OrbitMoving load(CompoundTag root){
        var result=new OrbitMoving();
        try{
            if(root.getInt("schema")!=1||!root.contains("grants",Tag.TAG_LIST))throw new IllegalArgumentException("schema");
            result.world=root.getUUID("world");
            for(var entry:root.getList("grants",Tag.TAG_COMPOUND)){
                var n=(CompoundTag)entry;var id=n.getUUID("station");
                if(!n.contains("version",Tag.TAG_LONG)||n.hasUUID("nonce")==n.contains("dimension",Tag.TAG_STRING))
                    throw new IllegalArgumentException("grant");
                var grant=new OrbitRelocation(result.world,n.getUUID("owner"),id,n.getLong("version"),
                    n.hasUUID("nonce")?null:new OrbitRelocation.Site(n.getString("dimension"),n.getLong("pos")),
                    n.hasUUID("nonce")?n.getUUID("nonce"):null);
                if(result.grants.putIfAbsent(id,grant)!=null)throw new IllegalArgumentException("duplicate grant");
            }
        }catch(RuntimeException bad){result.grants.clear();result.unreadable=root.copy();}
        return result;
    }
    @Override public CompoundTag save(CompoundTag root){
        if(unreadable!=null)return unreadable.copy();
        root.putInt("schema",1);root.putUUID("world",world);
        var grantsTag=new ListTag();
        for(var grant:grants.values()){
            var n=new CompoundTag();n.putUUID("station",grant.station());n.putUUID("owner",grant.owner());
            n.putLong("version",grant.generation());
            if(grant.active()==null)n.putUUID("nonce",grant.nonce());
            else{n.putString("dimension",grant.active().dimension());n.putLong("pos",grant.active().packedPos());}
            grantsTag.add(n);
        }
        root.put("grants",grantsTag);return root;
    }
}
