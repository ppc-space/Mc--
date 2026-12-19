package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Server-only, per-dimension escrow. Neither a dropped block nor a copied item carries an order. */
final class WarpBook extends SavedData {
    private static final String KEY="void_aperture_warp_orders";
    private final Map<BlockPos,Entry> entries=new HashMap<>();
    private CompoundTag invalid;
    static final class Entry {
        WarpOrder order;
        BlockPos core;
        UUID printer;
        CompoundTag seal;
        boolean interrupted;
        WarpPreview.Node pending;
        Entry(WarpOrder order){this.order=order;}
        boolean locked(){return interrupted||pending!=null;}
        boolean owns(Printer p){
            return order.stage==WarpOrder.Stage.DEPLOYED&&order.owner.equals(p.productionOwner())
                &&p.station.equals(printer)&&p.getBlockPos().equals(core);
        }
    }
    static WarpBook get(ServerLevel w){
        return w.getDataStorage().computeIfAbsent(WarpBook::load,WarpBook::new,KEY);
    }
    Entry find(BlockPos link){return entries.get(link);}
    boolean blocked(BlockPos link){return invalid!=null||entries.containsKey(link);}
    Entry account(BlockPos link,UUID owner){
        if(invalid!=null||owner==null)return null;
        var entry=entries.get(link);
        return entry==null?new Entry(WarpOrder.fresh(owner)):owner.equals(entry.order.owner)?entry:null;
    }
    void record(BlockPos link,Entry entry){
        if(entry.order.empty())entries.remove(link);else entries.put(link.immutable(),entry);
        setDirty();
    }
    // Checkpoint the guard before an operation spans inventories, chunks or the relocation authority.
    // A persisted guard blocks unattended retries after an interrupted write.
    void begin(ServerLevel w,BlockPos link,Entry entry){
        if(invalid!=null||entry.interrupted||entries.getOrDefault(link,entry)!=entry)throw new IllegalStateException();
        entry.interrupted=true;entries.put(link.immutable(),entry);setDirty();w.getDataStorage().save();
    }
    void finish(BlockPos link,Entry entry){entry.interrupted=false;record(link,entry);}
    static WarpBook load(CompoundTag tag){
        var book=new WarpBook();
        try{
            if(tag.getInt("Version")!=1||!tag.contains("Orders",Tag.TAG_LIST))throw new IllegalArgumentException();
            if(!tag.getList("Orders",Tag.TAG_COMPOUND).equals(tag.get("Orders")))throw new IllegalArgumentException();
            var ids=new HashSet<UUID>();
            for(Tag row:tag.getList("Orders",Tag.TAG_COMPOUND)){
                var t=(CompoundTag)row;
                if(!t.contains("Link",Tag.TAG_LONG))throw new IllegalArgumentException();
                var link=BlockPos.of(t.getLong("Link"));
                var order=new WarpOrder(t.getUUID("Owner"),t.getUUID("Id"),WarpOrder.Stage.valueOf(t.getString("State")),t.getIntArray("Held"));
                var e=new Entry(order);e.interrupted=t.getBoolean("Pending");
                if(order.stage==WarpOrder.Stage.DEPLOYED){
                    if(!t.contains("Core",Tag.TAG_LONG))throw new IllegalArgumentException();
                    e.core=BlockPos.of(t.getLong("Core"));e.printer=t.getUUID("Printer");
                }
                if(t.contains("Seal")){
                    e.seal=t.getCompound("Seal").copy();
                    if(order.stage!=WarpOrder.Stage.SEALED||!"void_aperture:orbit_printer_core".equals(e.seal.getString("id"))
                        ||e.seal.getByte("Count")!=1||!e.seal.getCompound("tag").contains("OrbitMove",Tag.TAG_COMPOUND))
                        throw new IllegalArgumentException();
                }
                if(!ids.add(order.identity)||book.entries.put(link,e)!=null)throw new IllegalArgumentException();
            }
        }catch(RuntimeException error){book.entries.clear();book.invalid=tag.copy();}
        return book;
    }
    @Override public CompoundTag save(CompoundTag tag){
        if(invalid!=null)return invalid.copy();
        ListTag list=new ListTag();
        entries.forEach((pos,e)->{
            var t=new CompoundTag();t.putLong("Link",pos.asLong());t.putUUID("Owner",e.order.owner);
            t.putUUID("Id",e.order.identity);t.putString("State",e.order.stage.name());
            t.putIntArray("Held",e.order.amounts());t.putBoolean("Pending",e.interrupted);
            if(e.core!=null){t.putLong("Core",e.core.asLong());t.putUUID("Printer",e.printer);}
            if(e.seal!=null)t.put("Seal",e.seal.copy());
            list.add(t);
        });
        tag.putInt("Version",1);tag.put("Orders",list);return tag;
    }
}
