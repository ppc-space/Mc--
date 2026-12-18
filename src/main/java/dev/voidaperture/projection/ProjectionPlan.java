package dev.voidaperture.projection;

import java.io.*;
import java.util.*;
import java.util.zip.CRC32;

/**
 * One authoritative, dimension-scoped projector. Server thread only.
 * Tickets are virtual selection handles, never inventory stacks. The concrete
 * world backend knows how to check claims/permissions and apply a reversible
 * group of changes without generating drops, block entities, or chunk tickets.
 */
public final class ProjectionPlan {
    public enum Kind {
        STONE("石材"), DOOR("橡木门"), BARREL("木桶"), FURNACE("熔炉"),
        BED("床"), COAL_IMAGE("煤"), ORE_IMAGE("粗铁");
        public final String label;
        Kind(String s){ label=s+"_映像"; }
        boolean placeable(){return this!=COAL_IMAGE && this!=ORE_IMAGE;}
        boolean runnable(){return placeable() && this!=BED;}
    }
    public enum Mode { EDIT, ACTIVE, SETTLE }
    public enum Result { OK, STALE, DENIED, LOCKED, OUTSIDE, UNLOADED, OCCUPIED, SUPPORT, BLUEPRINT, CONFLICT, LIMIT, UNSUPPORTED }
    public enum Goods { ORE, COAL, IRON, STONE }
    public enum Side { NORTH(0,-1), EAST(1,0), SOUTH(0,1), WEST(-1,0);
        final int dx,dz;
        Side(int x,int z){dx=x;dz=z;}
    }
    public record Cell(int x,int y,int z) {
        Cell up(){return new Cell(x,y+1,z);}
        Cell below(){return new Cell(x,y-1,z);}
        Cell move(Side d){return new Cell(x+d.dx,y,z+d.dz);}
        void write(DataOutput o)throws IOException{o.writeInt(x);o.writeInt(y);o.writeInt(z);}
        static Cell read(DataInput i)throws IOException{return new Cell(i.readInt(),i.readInt(),i.readInt());}
    }
    public record Ticket(UUID carrier,UUID owner,UUID source,String dimension,Cell origin,long generation,Kind kind,int quantity){}
    public record Receipt(UUID source,long epoch){}
    /** Atomic writes: on false, the backend must roll back every prior edit. */
    public interface Access {
        default boolean loaded(Cell cell){return true;}
        default boolean permitted(Cell cell){return true;}
        default boolean available(Cell cell){return true;}
        default boolean owned(Cell cell){return true;}
        default boolean support(Cell cell){return true;}
        default boolean apply(Collection<Group> groups, Action action){return true;}
    }
    public enum Action { PUT, DROP, ACTIVATE, EDIT, TOGGLE }
    public static final class Store {
        private final int[] amounts=new int[Goods.values().length];
        private int heat, progress, xpTenths;
        public int count(Goods type){return amounts[type.ordinal()];}
        public int heat(){return heat;}
        public int progress(){return progress;}
        int put(Goods type,int n,int cap){
            int accepted=Math.max(0,Math.min(n,cap-count(type)));
            amounts[type.ordinal()]+=accepted;
            return accepted;
        }
        int pull(Goods type,int n){
            int take=Math.max(0,Math.min(n,count(type)));
            amounts[type.ordinal()]-=take;
            return take;
        }
        boolean empty(){for(int n:amounts) if(n!=0)return false;return xpTenths==0;}
        void settle(Store target){
            for(Goods type:Goods.values())target.put(type,pull(type,Integer.MAX_VALUE),Integer.MAX_VALUE);
            target.xpTenths+=xpTenths;
            xpTenths=0;
            heat=progress=0; // consumed fuel and uncompleted cook progress are never refundable
        }
        /** Vanilla 1.20.1 coal + raw iron only. Other recipes are not inferred. */
        boolean step(){
            int before=heat;
            if(heat>0)heat--;
            boolean accepts=count(Goods.ORE)>0 && count(Goods.IRON)<64;
            if(accepts && heat==0 && pull(Goods.COAL,1)==1)heat=1600;
            if(heat>0 && accepts) {
                if(++progress==200){
                    pull(Goods.ORE,1);put(Goods.IRON,1,64);
                    xpTenths+=7;progress=0;
                }
                return true;
            }
            if(!accepts)progress=0;
            else if(before>0 || progress>0)progress=Math.max(0,progress-2);
            return false;
        }
        void write(DataOutput o)throws IOException{
            for(int n:amounts)o.writeInt(n);o.writeInt(heat);o.writeInt(progress);o.writeInt(xpTenths);
        }
        void read(DataInput i,int cap)throws IOException{
            for(int n=0;n<amounts.length;n++) amounts[n]=bound(i.readInt(),0,cap);
            heat=bound(i.readInt(),0,1600);progress=bound(i.readInt(),0,199);xpTenths=bound(i.readInt(),0,Integer.MAX_VALUE);
        }
    }
    public static final class Group {
        public final UUID id;
        public final Kind kind;
        public final Cell base;
        public final Side facing;
        public final List<Cell> cells,feet;
        public final Store store=new Store();
        boolean open;
        Group(UUID id,Kind kind,Cell base,Side facing){
            this.id=id;this.kind=kind;this.base=base;this.facing=facing;
            cells=switch(kind){
                case DOOR -> List.of(base,base.up());
                case BED -> List.of(base,base.move(facing));
                default -> List.of(base);
            };
            feet=switch(kind){
                case DOOR -> List.of(base.below());
                case BED -> List.of(base.below(),base.move(facing).below());
                default -> List.of();
            };
        }
        public boolean open(){return open;}
    }

    public final UUID id, owner;
    public final String dimension;
    public final Cell origin;
    public final int low, high;
    private final Map<Cell,Group> occupied=new HashMap<>();
    private final Map<UUID,Group> groups=new LinkedHashMap<>();
    private final Map<UUID,Long> recent=new LinkedHashMap<>();
    private final Store recovery=new Store();
    private final Set<Cell> cleanup=new LinkedHashSet<>();
    private long epoch=1, generation=1, revision, clock;
    private int streak;
    private boolean isolated, spent;
    private Mode mode=Mode.EDIT;
    private Ticket selected; // ephemeral, lost on logout/restart, no stock and no capability
    public ProjectionPlan(UUID id,UUID owner,String dimension,Cell origin,int minY,int maxY) {
        this.id=Objects.requireNonNull(id);this.owner=Objects.requireNonNull(owner);
        this.dimension=Objects.requireNonNull(dimension);this.origin=Objects.requireNonNull(origin);
        low=minY;high=maxY;
        if(dimension.isEmpty() || !in(origin)) throw new IllegalArgumentException("Invalid domain");
    }
    public boolean in(Cell p){
        return p.y>=low && p.y<high && Math.abs(Math.floorDiv(p.x,16)-Math.floorDiv(origin.x,16))<=1
                && Math.abs(Math.floorDiv(p.z,16)-Math.floorDiv(origin.z,16))<=1;
    }
    public Group at(Cell p){return occupied.get(p);}
    public Collection<Group> groups(){return Collections.unmodifiableCollection(groups.values());}
    public Set<Cell> cleanup(){return Collections.unmodifiableSet(cleanup);}
    void cleared(Cell p){cleanup.remove(p);}
    public int size(){return occupied.size();}
    public long revision(){return revision;}
    public long epoch(){return epoch;}
    public Mode mode(){return mode;}
    public int load(){return size()+4*recent.size();}
    public int band(){return load()>=192?2:load()>=128?1:0;}
    public int streak(){return streak;}
    public boolean isolated(){return isolated;}
    public int pending(Goods type){return recovery.count(type);}
    public boolean removable(){return groups.isEmpty() && cleanup.isEmpty() && recovery.empty() && receipt()==null && !isolated;}
    public boolean isolate(UUID actor,boolean start){
        if(!owner.equals(actor)||!start && (!recovery.empty()||mode==Mode.SETTLE||groups.values().stream().anyMatch(g->!g.store.empty())))return false;
        if(isolated!=start){isolated=start; revision++;}
        return true;
    }
    public Ticket ticket(){return selected;}
    public Ticket select(UUID actor,Kind kind,int quantity){
        if(!owner.equals(actor) || kind==null || mode!=Mode.EDIT || quantity<1 || quantity>64)return null;
        return selected=new Ticket(UUID.randomUUID(),owner,id,dimension,origin,generation,kind,quantity);
    }
    public void revoke(){selected=null; generation++;}
    public boolean carried(UUID actor,String dim,Cell p){
        if(!owner.equals(actor)||selected==null)return false;
        if(!dimension.equals(dim)||!in(p)||mode!=Mode.EDIT){selected=null;return false;}
        return true;
    }
    private void useTicket(){
        Ticket t=selected;
        selected=t.quantity==1?null:new Ticket(t.carrier,owner,id,dimension,origin,generation,t.kind,t.quantity-1);
    }
    private Result check(Group g,Access world,boolean placing,boolean support){
        for(Cell cell:g.cells) if(!in(cell))return Result.OUTSIDE;
        for(Cell cell:g.cells){
            if(!world.loaded(cell))return Result.UNLOADED;
            if(!world.permitted(cell))return Result.DENIED;
            if(placing && (cell.equals(origin) || occupied.containsKey(cell) || !world.available(cell)))return Result.OCCUPIED;
            if(!placing && !world.owned(cell))return Result.CONFLICT;
        }
        if(support)for(Cell foot:g.feet){
            if(!in(foot))return Result.OUTSIDE;
            if(!world.loaded(foot))return Result.UNLOADED;
            if(!world.permitted(foot))return Result.DENIED;
            if(!world.support(foot))return Result.SUPPORT;
        }
        return Result.OK;
    }
    private void attach(Group group){
        groups.put(group.id,group);
        for(Cell c:group.cells)occupied.put(c,group);
    }
    public Result place(UUID actor,Ticket t,Cell pos,Side facing,Access world){
        if(!owner.equals(actor))return Result.DENIED;
        if(mode!=Mode.EDIT)return Result.LOCKED;
        if(t==null || !t.equals(selected))return Result.STALE;
        if(!t.kind.placeable())return Result.BLUEPRINT;
        var g=new Group(UUID.randomUUID(),t.kind,pos,facing);
        if(size()+g.cells.size()>4096)return Result.LIMIT;
        var result=check(g,world,true,true);
        if(result==Result.OUTSIDE)useTicket();
        if(result!=Result.OK)return result;
        if(!world.apply(List.of(g),Action.PUT))return Result.CONFLICT;
        attach(g);useTicket();revision++;return Result.OK;
    }
    public Result remove(UUID actor,Cell pos,Access world){
        if(!owner.equals(actor))return Result.DENIED;
        if(mode!=Mode.EDIT)return Result.LOCKED;
        var g=at(pos);
        if(g==null)return Result.STALE;
        var result=check(g,world,false,false);
        if(result!=Result.OK)return result;
        if(!world.apply(List.of(g),Action.DROP))return Result.CONFLICT;
        groups.remove(g.id);
        for(Cell c:g.cells)occupied.remove(c);
        // Runtime work still counts until the 100-tick window expires.
        if(load()<192)streak=0;
        revision++;return Result.OK;
    }
    public Result preview(UUID actor,long expected,Access world){
        if(!owner.equals(actor))return Result.DENIED;
        if(mode!=Mode.EDIT)return Result.LOCKED;
        if(revision!=expected||groups.isEmpty())return Result.STALE;
        for(var g:groups.values()){
            if(!g.kind.runnable())return Result.UNSUPPORTED;
            var result=check(g,world,false,true);if(result!=Result.OK)return result;
        }
        return Result.OK;
    }
    public Result activate(UUID actor,long expected,Access world){
        Result ready=preview(actor,expected,world);
        if(ready!=Result.OK)return ready;
        if(!world.apply(groups(),Action.ACTIVATE))return Result.CONFLICT;
        mode=Mode.ACTIVE;revoke();revision++;return Result.OK;
    }
    public Result edit(UUID actor,long expected){return edit(actor,expected,new Access(){});}
    public Result edit(UUID actor,long expected,Access world){
        if(!owner.equals(actor))return Result.DENIED;
        if(mode!=Mode.ACTIVE)return Result.LOCKED;
        if(expected!=revision)return Result.STALE;
        for(var g:groups.values()){var r=check(g,world,false,false);if(r!=Result.OK)return r;}
        if(!world.apply(groups(),Action.EDIT))return Result.CONFLICT;
        mode=Mode.EDIT;
        for(var g:groups.values()){g.open=false;g.store.settle(recovery);}
        revision++;return Result.OK;
    }
    public Result operateDoor(UUID actor,Cell p,Access world){
        if(!owner.equals(actor))return Result.DENIED;
        var g=at(p);
        if(mode!=Mode.ACTIVE || g==null || g.kind!=Kind.DOOR)return Result.LOCKED;
        var r=check(g,world,false,true);if(r!=Result.OK)return r;
        if(!world.apply(List.of(g),Action.TOGGLE))return Result.CONFLICT;
        g.open=!g.open; worked(g); revision++;return Result.OK;
    }
    private void worked(Group g){recent.put(g.id,clock);}
    public int insert(UUID actor,Cell at,Goods type,int amount) {
        if(!owner.equals(actor)||mode!=Mode.ACTIVE||amount<=0)return 0;
        Group g=at(at); if(g==null)return 0;
        int cap;
        if(g.kind==Kind.FURNACE && (type==Goods.COAL || type==Goods.ORE))cap=64;
        else if(g.kind==Kind.BARREL){
            // Aggregate plain stock only, equivalent to 27 vanilla slots, no NBT.
            int used=0;for(Goods t:Goods.values())if(t!=type)used+=(g.store.count(t)+63)/64;
            cap=64*(27-used);
        } else return 0;
        int accepted=g.store.put(type,amount,cap);
        if(accepted>0)worked(g);return accepted;
    }
    public int take(UUID actor,Cell p,Goods type,int quantity) {
        var g=at(p);
        if(!owner.equals(actor)||mode!=Mode.ACTIVE||g==null || (g.kind!=Kind.BARREL && g.kind!=Kind.FURNACE))return 0;
        int n=g.store.pull(type,quantity); if(n>0)worked(g);return n;
    }
    public int claim(UUID actor,Goods t,int count){return owner.equals(actor)?recovery.pull(t,count):0;}
    /** Return experience in tenths exactly once, caller applies vanilla stochastic rounding. */
    public int experience(UUID actor,Cell at){
        if(!owner.equals(actor))return 0;
        Store store=at==null?recovery:mode==Mode.ACTIVE&&at(at)!=null?at(at).store:null;
        if(store==null)return 0;
        int n=store.xpTenths;store.xpTenths=0;return n;
    }
    /** Caller has verified all real inputs and reserved an empty output slot. */
    public boolean assemble(UUID actor,Receipt proof){
        if(!recovery.empty() || !cleanup.isEmpty() || !consume(actor,proof))return false;
        return begin(actor);
    }
    public Receipt receipt(){return mode==Mode.SETTLE&&!spent?new Receipt(id,epoch):null;}
    public boolean consume(UUID actor,Receipt claim){
        if(!owner.equals(actor)||claim==null||!claim.equals(receipt()))return false;
        spent=true;revision++;return true;
    }
    public boolean begin(UUID actor){
        if(!owner.equals(actor)||mode!=Mode.SETTLE||!spent||!recovery.empty()||!cleanup.isEmpty())return false;
        mode=Mode.EDIT;spent=false;epoch++;revision++;return true;
    }
    /** Called exactly once for a validated, loaded server tick. Never catches up across unloads. */
    public boolean tick(boolean effective){
        if(!effective || mode==Mode.SETTLE || (size()==0 && recent.isEmpty()))return false;
        ++clock;recent.values().removeIf(v->clock-v>=100);
        if(mode==Mode.ACTIVE) for(Group g:groups.values()) if(g.kind==Kind.FURNACE && g.store.step())worked(g);
        if(load()<192)streak=0;
        else if(++streak==100){
            mode=Mode.SETTLE;spent=false;revoke();
            for(var g:groups.values())g.store.settle(recovery);
            cleanup.addAll(occupied.keySet());
            groups.clear();occupied.clear();recent.clear();streak=0;revision++;
        }
        return true;
    }

    private static void writeId(DataOutput out,UUID id)throws IOException{out.writeLong(id.getMostSignificantBits());out.writeLong(id.getLeastSignificantBits());}
    private static UUID readId(DataInput in)throws IOException{return new UUID(in.readLong(),in.readLong());}
    private static int bound(int n,int low,int high)throws IOException{
        if(n<low||n>high)throw new IOException("Projection ledger: out of range "+n);return n;
    }
    public byte[] save(){
        try{
            var data=new ByteArrayOutputStream();var o=new DataOutputStream(data);
            o.writeInt(1);writeId(o,id);writeId(o,owner);o.writeUTF(dimension);origin.write(o);o.writeInt(low);o.writeInt(high);
            o.writeLong(epoch);o.writeLong(generation);o.writeLong(revision);o.writeLong(clock);
            o.writeInt(streak);o.writeUTF(mode.name());o.writeBoolean(spent);o.writeBoolean(isolated);
            recovery.write(o);o.writeInt(groups.size());
            for(Group g:groups.values()){
                writeId(o,g.id);o.writeUTF(g.kind.name());g.base.write(o);o.writeUTF(g.facing.name());o.writeBoolean(g.open);g.store.write(o);
            }
            o.writeInt(recent.size());
            for(var work:recent.entrySet()){writeId(o,work.getKey());o.writeLong(work.getValue());}
            o.writeInt(cleanup.size());for(Cell c:cleanup)c.write(o);
            o.flush();CRC32 crc=new CRC32();crc.update(data.toByteArray());o.writeLong(crc.getValue());return data.toByteArray();
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    public static ProjectionPlan read(byte[] blob)throws IOException{
        if(blob.length<16||blob.length>4_194_304)throw new IOException("Bad projection record size");
        CRC32 crc=new CRC32();crc.update(blob,0,blob.length-8);
        var in=new DataInputStream(new ByteArrayInputStream(blob));
        try {
            bound(in.readInt(),1,1);
            var a=new ProjectionPlan(readId(in),readId(in),in.readUTF(),Cell.read(in),in.readInt(),in.readInt());
            a.epoch=in.readLong();a.generation=in.readLong();a.revision=in.readLong();a.clock=in.readLong();
            a.streak=bound(in.readInt(),0,99);a.mode=Mode.valueOf(in.readUTF());a.spent=in.readBoolean();a.isolated=in.readBoolean();
            if(a.epoch<1||a.generation<1||a.clock<0||a.revision<0)throw new IOException("Projection counters");
            a.recovery.read(in,Integer.MAX_VALUE);
            if(a.recovery.progress!=0||a.recovery.heat!=0)throw new IOException("Invalid recovery");
            int n=bound(in.readInt(),0,4096);
            for(int i=0;i<n;i++){
                Group g=new Group(readId(in),Kind.valueOf(in.readUTF()),Cell.read(in),Side.valueOf(in.readUTF()));
                if(!g.kind.placeable() || a.mode==Mode.ACTIVE && !g.kind.runnable() || a.groups.containsKey(g.id))throw new IOException("Invalid glyph");
                for(Cell c:g.cells)if(!a.in(c)||c.equals(a.origin)||a.at(c)!=null)throw new IOException("Invalid claim");
                for(Cell c:g.feet)if(!a.in(c))throw new IOException("Invalid support");
                g.open=in.readBoolean();if(g.open&&(g.kind!=Kind.DOOR||a.mode!=Mode.ACTIVE))throw new IOException("Invalid door");
                g.store.read(in,g.kind==Kind.BARREL?1728:64);
                if((a.mode!=Mode.ACTIVE||g.kind!=Kind.BARREL&&g.kind!=Kind.FURNACE) && !g.store.empty())throw new IOException("Inactive stock");
                if(g.kind!=Kind.FURNACE && (g.store.progress!=0||g.store.heat!=0||g.store.xpTenths!=0))throw new IOException("Unowned progress");
                if(g.kind==Kind.FURNACE && g.store.count(Goods.STONE)!=0)throw new IOException("Invalid smelt");
                int slots=0;for(Goods t:Goods.values())slots+=(g.store.count(t)+63)/64;
                if(slots>27)throw new IOException("Invalid barrel");
                a.attach(g);
            }
            if(a.size()>4096)throw new IOException("Oversized layout");
            int work=bound(in.readInt(),0,65536);
            for(int i=0;i<work;i++){
                UUID key=readId(in);long tick=in.readLong();
                if(tick<0||tick>a.clock||a.clock-tick>=100||a.recent.put(key,tick)!=null)throw new IOException("Invalid work window");
            }
            int clean=bound(in.readInt(),0,4096);
            for(int i=0;i<clean;i++){
                Cell c=Cell.read(in);
                if(!a.in(c)||c.equals(a.origin)||!a.cleanup.add(c))throw new IOException("Invalid cleanup");
            }
            if(a.mode!=Mode.SETTLE && (!a.cleanup.isEmpty()||a.spent) ||
                    a.mode==Mode.SETTLE && (a.size()!=0||work!=0) || (a.streak>0&&a.load()<192))throw new IOException("Bad state");
            if(in.readLong()!=crc.getValue()||in.read()!=-1)throw new IOException("Projection checksum");
            return a;
        }catch(IllegalArgumentException err){throw new IOException("Unrecognised projection entry",err);}
    }
}
