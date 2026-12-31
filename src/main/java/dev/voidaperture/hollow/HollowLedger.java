package dev.voidaperture.hollow;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * One authority per save in overworld/data, not per machine or per chunk.
 * Entries and redemptions are single-threaded. A confirmed receipt follows an
 * item, not its finder, so a gift can be spent exactly once. A raw item copy is
 * never a second allowance. No attempt is made to repair damaged data silently.
 */
final class HollowLedger extends SavedData {
    record Origin(ResourceKey<Level> level, UUID gateId, BlockPos mouth, BlockPos home) {}
    record Ticket(ResourceKey<Level> level, UUID gateId, BlockPos mouth, BlockPos home, long expires) {}
    record Find(UUID finder, long site) {}
    record Spend(UUID order, HollowGate.Use purpose) {}

    final Map<UUID,Origin> origins=new HashMap<>();
    final Map<UUID,Ticket> pending=new HashMap<>(); // transient confirmation; never replay at login
    private final Map<UUID,Find> receipts=new HashMap<>();
    private final Map<UUID,Spend> spent=new HashMap<>();
    private final Set<UUID> orders=new HashSet<>();
    private final Set<Find> visited=new HashSet<>();
    private final Set<Long> missing=new HashSet<>();
    private boolean basin;
    boolean basin(){return basin;}
    void markBasin(){
        if(writable()&&!basin){basin=true;setDirty();}
    }
    boolean claimed(UUID player,BlockPos pos){
        return writable()&&visited.contains(new Find(player,pos.asLong()));
    }
    boolean available(UUID player,BlockPos pos){
        return !missing.contains(pos.asLong())&&!visited.contains(new Find(player,pos.asLong()));
    }
    void markMissing(BlockPos pos){
        if(writable()&&missing.add(pos.asLong()))setDirty();
    }
    boolean qualified(UUID player){
        return writable()&&player!=null&&visited.stream().anyMatch(f->f.finder().equals(player));
    }
    private final UUID world;
    private CompoundTag quarantine;

    private HollowLedger(UUID world){this.world=world;}
    boolean writable(){return quarantine==null;}

    static HollowLedger get(ServerLevel level) {
        if(!level.getServer().isSameThread())throw new IllegalStateException("Hollow ledger on wrong thread");
        return level.getServer().overworld().getDataStorage().computeIfAbsent(HollowLedger::read,
                ()->new HollowLedger(UUID.randomUUID()), "void_aperture_hollow");
    }
    private CompoundTag proof(UUID serial, Find f) {
        var t=new CompoundTag();
        t.putUUID("World",world);
        t.putString("Realm",HollowGate.KEY.location().toString());
        t.putLong("Site",f.site);
        t.putUUID("Finder",f.finder);
        t.putUUID("Serial",serial);
        return t;
    }
    HollowGate.Result award(ServerPlayer p,BlockPos pos) {
        if(!writable()) return HollowGate.Result.UNAVAILABLE;
        var f=new Find(p.getUUID(),pos.asLong());
        if(visited.contains(f))return HollowGate.Result.VISITED;
        int slot=p.getInventory().getFreeSlot();
        if(slot<0)return HollowGate.Result.FULL;
        UUID serial;
        do {serial=UUID.randomUUID();}while(receipts.containsKey(serial));
        ItemStack item=new ItemStack(HollowContent.MATTER.get());
        item.setTag(proof(serial,f));
        receipts.put(serial,f);
        visited.add(f);
        p.getInventory().setItem(slot,item);
        p.getInventory().setChanged();
        setDirty();
        return HollowGate.Result.FOUND;
    }
    // Scanner receipts use a separate finder namespace, issued only after a genuine discovery.
    ItemStack scan(UUID player,BlockPos pos){
        if(!qualified(player))return ItemStack.EMPTY;
        UUID serial=UUID.randomUUID();
        var f=new Find(serial,pos.asLong());
        var result=new ItemStack(HollowContent.MATTER.get());
        result.setTag(proof(serial,f));visited.add(f);receipts.put(serial,f);setDirty();return result;
    }
    boolean authentic(ItemStack s) {
        if(!writable() || s.getCount()!=1 || !s.is(HollowContent.MATTER.get()))return false;
        var t=s.getTag();
        if(t==null||!t.hasUUID("Serial"))return false;
        UUID serial=t.getUUID("Serial");
        var f=receipts.get(serial);
        return f!=null&&!spent.containsKey(serial)&&t.equals(proof(serial,f));
    }
    boolean spend(ItemStack s, UUID order, HollowGate.Use reason) {
        if(reason==null||order==null||orders.contains(order)||!authentic(s))return false;
        UUID serial=s.getTag().getUUID("Serial");
        spent.put(serial,new Spend(order,reason));
        orders.add(order);
        s.shrink(1);
        setDirty();
        return true;
    }
    @Override public CompoundTag save(CompoundTag t) {
        if(quarantine!=null)return quarantine.copy();
        t.putInt("Version",1);
        t.putBoolean("Basin",basin);
        t.putUUID("World",world);
        ListTag issueList=new ListTag();
        receipts.forEach((serial,f)->{
            CompoundTag c=proof(serial,f);
            Spend use=spent.get(serial);
            if(use!=null){c.putUUID("Order",use.order);c.putString("Use",use.purpose.name());}
            issueList.add(c);
        });
        t.put("Receipts",issueList);
        t.putLongArray("MissingSites",missing.stream().mapToLong(Long::longValue).toArray());
        ListTag originList=new ListTag();
        origins.forEach((p,o)->{
            CompoundTag c=new CompoundTag();
            c.putUUID("Player",p);
            c.putUUID("Gate",o.gateId);
            c.putString("Dimension",o.level.location().toString());
            c.putLong("Mouth",o.mouth.asLong());
            c.putLong("Home",o.home.asLong());
            originList.add(c);
        });
        t.put("Returns",originList);
        return t;
    }
    private static void require(boolean v){if(!v)throw new IllegalStateException("Malformed hollow record");}
    private static ListTag list(CompoundTag t,String key) {
        require(t.get(key) instanceof ListTag);
        ListTag l=(ListTag)t.get(key);
        require(l.isEmpty()||l.getElementType()==Tag.TAG_COMPOUND);
        return l;
    }
    private static HollowLedger read(CompoundTag t) {
        try{
            require(t.getInt("Version")==1);
            HollowLedger l=new HollowLedger(t.getUUID("World"));
            l.basin=t.getBoolean("Basin");
            for(long site:t.getLongArray("MissingSites"))l.missing.add(site);
            for(Tag e:list(t,"Receipts")){
                CompoundTag c=(CompoundTag)e;
                require(c.contains("Site",Tag.TAG_LONG));
                UUID serial=c.getUUID("Serial");
                var f=new Find(c.getUUID("Finder"),c.getLong("Site"));
                require(c.getUUID("World").equals(l.world)&&HollowGate.KEY.location().toString().equals(c.getString("Realm")));
                require(l.receipts.putIfAbsent(serial,f)==null&&l.visited.add(f));
                if(c.contains("Order")||c.contains("Use")){
                    UUID order=c.getUUID("Order");
                    require(l.orders.add(order));
                    l.spent.put(serial,new Spend(order,HollowGate.Use.valueOf(c.getString("Use"))));
                }
            }
            for(Tag e:list(t,"Returns")){
                CompoundTag c=(CompoundTag)e;
                var key=ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(c.getString("Dimension")));
                require(key!=HollowGate.KEY&&c.contains("Home",Tag.TAG_LONG)&&c.contains("Mouth",Tag.TAG_LONG));
                var o=new Origin(key,c.getUUID("Gate"),BlockPos.of(c.getLong("Mouth")),BlockPos.of(c.getLong("Home")));
                require(l.origins.putIfAbsent(c.getUUID("Player"),o)==null);
            }
            return l;
        }catch(RuntimeException bad) {
            LogUtils.getLogger().error("Invalid hollow ledger: rewards and entry locked; emergency exit only.",bad);
            HollowLedger l=new HollowLedger(UUID.randomUUID());
            l.quarantine=t.copy();
            return l;
        }
    }
}
