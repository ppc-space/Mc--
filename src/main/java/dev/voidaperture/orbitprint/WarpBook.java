package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Server-only escrow. One station can hold independent jobs and multiple copies of each model. */
final class WarpBook extends SavedData {
    private static final String KEY="void_aperture_warp_orders";
    static final int MAX_SLOT=99;
    record Key(BlockPos stationPos,WarpKind kind,int slot){
        Key{
            stationPos=stationPos.immutable();
            if(slot<0||slot>MAX_SLOT)throw new IllegalArgumentException("warp slot");
        }
    }
    private final Map<Key,Entry> entries=new HashMap<>();
    private final Map<BlockPos,Entry> cores=new HashMap<>(),members=new HashMap<>();
    private final Set<BlockPos> occupiedStations=new HashSet<>();
    private CompoundTag invalid;
    static final class Entry {
        WarpOrder order;
        BlockPos core,stationPos;
        UUID printer;
        int slot,turns;
        long[] positions=new long[0];
        CompoundTag seal;
        boolean interrupted;
        long confirmUntil;
        UUID confirming;
        WarpPreview.Node pending;
        Entry(WarpOrder order){this.order=order;}
        boolean oldFactory(){return order.kind.device!=null&&positions.length==5;}
        boolean oldPositionsValid(){
            var expected=new HashSet<Long>();
            expected.add(core.asLong());
            for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL)expected.add(core.relative(dir).asLong());
            for(long p:positions)if(!expected.remove(p))return false;
            return expected.isEmpty();
        }
        boolean locked(){return interrupted||pending!=null;}
        boolean owns(Printer p){
            return order.kind==WarpKind.ORBIT&&order.stage==WarpOrder.Stage.DEPLOYED&&order.owner.equals(p.productionOwner())
                &&p.station.equals(printer)&&p.getBlockPos().equals(core);
        }
    }
    static WarpBook get(ServerLevel w){
        return w.getDataStorage().computeIfAbsent(WarpBook::load,WarpBook::new,KEY);
    }
    Entry find(BlockPos stationPos){return find(stationPos,WarpKind.ORBIT,0);}
    Entry find(BlockPos stationPos,WarpKind kind,int slot){return entries.get(new Key(stationPos,kind,slot));}
    Entry at(BlockPos core){return cores.get(core);}
    Entry member(BlockPos pos){return members.get(pos);}
    boolean blocked(BlockPos stationPos){return invalid!=null||occupiedStations.contains(stationPos);}
    Entry account(BlockPos stationPos,UUID owner){return account(stationPos,owner,WarpKind.ORBIT,0);}
    Entry account(BlockPos stationPos,UUID owner,WarpKind kind,int slot){
        if(invalid!=null||owner==null)return null;
        var entry=find(stationPos,kind,slot);
        if(entry!=null)return entry;
        entry=new Entry(WarpOrder.fresh(owner,kind));entry.slot=slot;entry.stationPos=stationPos.immutable();
        return entry;
    }
    private void index(Key key,Entry e){
        e.stationPos=key.stationPos;e.slot=key.slot;
        occupiedStations.add(key.stationPos);
        if(e.core!=null&&cores.putIfAbsent(e.core,e)!=null)throw new IllegalArgumentException("duplicate controller");
        for(long pos:e.positions)if(members.putIfAbsent(BlockPos.of(pos),e)!=null)
            throw new IllegalArgumentException("overlapping warp orders");
    }
    void record(BlockPos stationPos,Entry entry){
        var key=new Key(stationPos,entry.order.kind,entry.slot);
        if(entry.order.empty())entries.remove(key);else entries.put(key,entry);
        // Rebuild on transitions only. Mining and capability lookups remain constant time.
        occupiedStations.clear();cores.clear();members.clear();entries.forEach(this::index);
        setDirty();
    }
    void begin(ServerLevel w,BlockPos stationPos,Entry entry){
        var key=new Key(stationPos,entry.order.kind,entry.slot);
        if(invalid!=null||entry.interrupted||entries.getOrDefault(key,entry)!=entry)throw new IllegalStateException();
        entry.interrupted=true;entries.put(key,entry);occupiedStations.add(stationPos.immutable());
        setDirty();w.getDataStorage().save();
    }
    void finish(BlockPos stationPos,Entry entry){entry.interrupted=false;record(stationPos,entry);}
    static WarpBook load(CompoundTag tag){
        var book=new WarpBook();
        try{
            int version=tag.getInt("Version");
            if((version!=1&&version!=2)||!tag.contains("Orders",Tag.TAG_LIST))throw new IllegalArgumentException();
            if(!tag.getList("Orders",Tag.TAG_COMPOUND).equals(tag.get("Orders")))throw new IllegalArgumentException();
            var ids=new HashSet<UUID>();
            for(Tag row:tag.getList("Orders",Tag.TAG_COMPOUND)){
                var t=(CompoundTag)row;
                if(!t.contains("Link",Tag.TAG_LONG))throw new IllegalArgumentException();
                var kind=version==1?WarpKind.ORBIT:WarpKind.valueOf(t.getString("Kind"));
                if(version==2&&!t.contains("Slot",Tag.TAG_INT))throw new IllegalArgumentException();
                var key=new Key(BlockPos.of(t.getLong("Link")),kind,version==1?0:t.getInt("Slot"));
                var order=new WarpOrder(t.getUUID("Owner"),t.getUUID("Id"),WarpOrder.Stage.valueOf(t.getString("State")),t.getIntArray("Held"),kind);
                var e=new Entry(order);e.interrupted=t.getBoolean("Pending");
                if(order.stage==WarpOrder.Stage.DEPLOYED){
                    if(!t.contains("Core",Tag.TAG_LONG))throw new IllegalArgumentException();
                    e.core=BlockPos.of(t.getLong("Core"));e.printer=t.getUUID("Printer");
                    if(kind!=WarpKind.ORBIT){
                        e.turns=t.getInt("Turns");e.positions=t.getLongArray("Positions");
                        if(!t.contains("Turns",Tag.TAG_INT)||e.turns<0||e.turns>3||(e.positions.length!=kind.blocks&&!(e.oldFactory()&&e.oldPositionsValid()))
                            ||Arrays.stream(e.positions).noneMatch(pos->pos==e.core.asLong()))throw new IllegalArgumentException();
                    }
                }else if(t.contains("Core")||t.contains("Positions"))throw new IllegalArgumentException();
                if(t.contains("Seal")){
                    e.seal=t.getCompound("Seal").copy();
                    if(kind!=WarpKind.ORBIT||order.stage!=WarpOrder.Stage.SEALED||!"void_aperture:orbit_printer_core".equals(e.seal.getString("id"))
                        ||e.seal.getByte("Count")!=1||!e.seal.getCompound("tag").contains("OrbitMove",Tag.TAG_COMPOUND))
                        throw new IllegalArgumentException();
                }
                if(!ids.add(order.identity)||book.entries.put(key,e)!=null)throw new IllegalArgumentException();
                book.index(key,e);
            }
        }catch(RuntimeException error){book=new WarpBook();book.invalid=tag.copy();}
        return book;
    }
    @Override public CompoundTag save(CompoundTag tag){
        if(invalid!=null)return invalid.copy();
        ListTag list=new ListTag();
        entries.forEach((key,e)->{
            var t=new CompoundTag();t.putLong("Link",key.stationPos.asLong());t.putUUID("Owner",e.order.owner);
            t.putString("Kind",key.kind.name());t.putInt("Slot",key.slot);
            t.putUUID("Id",e.order.identity);t.putString("State",e.order.stage.name());
            t.putIntArray("Held",e.order.amounts());t.putBoolean("Pending",e.interrupted);
            if(e.core!=null){
                t.putLong("Core",e.core.asLong());t.putUUID("Printer",e.printer);
                if(key.kind!=WarpKind.ORBIT){t.putInt("Turns",e.turns);t.putLongArray("Positions",e.positions);}
            }
            if(e.seal!=null)t.put("Seal",e.seal.copy());
            list.add(t);
        });
        tag.putInt("Version",2);tag.put("Orders",list);return tag;
    }
}
