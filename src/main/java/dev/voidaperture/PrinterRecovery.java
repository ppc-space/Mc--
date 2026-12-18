package dev.voidaperture;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

/** Three independent witnesses: flushed journal, world save, and the owner's actual playerdata.
 * Never writes blocks, refunds or repairs inventory. An unknown combination has no transition. */
final class PrinterRecovery extends SavedData {
    private static final String FILE="void_aperture_print_receipts", PLAYER="VoidAperturePrintReceiptV1";
    private static final int MAX=1024;
    private final Map<Long,Seal> receipts=new HashMap<>();
    private CompoundTag invalid;

    record Seal(BuildPrinter.Kind kind,int template,long core,UUID owner,UUID token,int placed,String proof,String fingerprint){
        String line(){return "CLEAN2 "+kind+" "+template+" "+core+" "+owner+" "+token+" "+placed+" "+proof+" "+fingerprint;}
        static Seal parse(String line){
            if(line==null||line.length()>350)return null;
            var a=line.split(" ",-1);
            if(a.length!=9||!a[0].equals("CLEAN2")||!a[7].matches("(?:-|[CS][0-9a-f-]{36})")||!a[8].matches("[0-9a-f]{64}"))return null;
            try {
                var v=new Seal(BuildPrinter.Kind.valueOf(a[1]),Integer.parseInt(a[2]),Long.parseLong(a[3]),UUID.fromString(a[4]),UUID.fromString(a[5]),Integer.parseInt(a[6]),a[7],a[8]);
                return v.template>=0&&v.placed>=0&&v.placed<=BuildPrinter.MAX_CELLS&&line.equals(v.line())?v:null;
            }catch(IllegalArgumentException ignored){return null;}
        }
        boolean forPlayer(ServerPlayer p){
            var data=p.getPersistentData();
            return owner.equals(p.getUUID())&&data.hasUUID(PLAYER)&&token.equals(data.getUUID(PLAYER));
        }
    }

    static PrinterRecovery get(ServerLevel l){
        // If the vanilla loader could not read a preexisting file it calls the supplier; don't replace that file.
        return l.getDataStorage().computeIfAbsent(PrinterRecovery::load,()->{
            var data=new PrinterRecovery();
            var root=l.getServer().getWorldPath(LevelResource.ROOT);
            Path file=net.minecraft.world.level.dimension.DimensionType.getStorageFolder(l.dimension(),root)
                .resolve("data").resolve(FILE+".dat");
            if(!Files.notExists(file))data.invalid=new CompoundTag();
            return data;
        },FILE);
    }
    private static PrinterRecovery load(CompoundTag t){
        var r=new PrinterRecovery();
        try{
            if(t.getInt("v")!=1||!t.contains("entries",Tag.TAG_LIST))throw new IllegalArgumentException();
            var entries=t.getList("entries",Tag.TAG_STRING);
            if(entries.size()>MAX||entries.size()!=((ListTag)t.get("entries")).size())throw new IllegalArgumentException();
            for(int i=0;i<entries.size();i++){
                var s=Seal.parse(entries.getString(i));
                if(s==null||r.receipts.putIfAbsent(s.core,s)!=null)throw new IllegalArgumentException();
            }
        }catch(RuntimeException bad){r.receipts.clear();r.invalid=t.copy();}
        return r;
    }
    @Override public CompoundTag save(CompoundTag t){
        if(invalid!=null)return invalid.copy();
        var entries=new ListTag();for(var s:receipts.values())entries.add(StringTag.valueOf(s.line()));
        t.putInt("v",1);t.put("entries",entries);return t;
    }
    boolean valid(){return invalid==null;}
    Seal at(BlockPos pos){return receipts.get(pos.asLong());}
    void revoke(BlockPos pos){if(receipts.remove(pos.asLong())!=null)setDirty();}

    static Path path(ServerLevel l,BlockPos core){
        String k=UUID.nameUUIDFromBytes((l.dimension().location()+"/"+core.asLong()).getBytes(StandardCharsets.UTF_8)).toString();
        return l.getServer().getWorldPath(LevelResource.ROOT).resolve("data").resolve("void_aperture_print").resolve(k+".pending");
    }
    /** A bounded read only. An unfinished write, a different record or an old schema is not a seal. */
    static boolean endsIn(Path path,Seal s){
        if(s==null)return false;
        byte[] suffix=("\n"+s.line()+"\n").getBytes(StandardCharsets.UTF_8);
        try(var channel=FileChannel.open(path,StandardOpenOption.READ)){
            long n=channel.size();if(n<suffix.length)return false;
            channel.position(n-suffix.length);ByteBuffer buf=ByteBuffer.allocate(suffix.length);
            while(buf.hasRemaining())if(channel.read(buf)<=0)return false;
            return Arrays.equals(buf.array(),suffix);
        }catch(IOException|SecurityException bad){return false;}
    }
    private static void feed(MessageDigest d,Object v){
        d.update(String.valueOf(v).getBytes(StandardCharsets.UTF_8));d.update((byte)0);
    }
    /** Field/ordering intentionally follows prior CLEAN2: no force-loading, stable cell order. */
    static String fingerprint(BuildPrinter.Blueprint b,ServerPlayer p){
        try{
            var d=MessageDigest.getInstance("SHA-256");
            feed(d,b.level().dimension().location());feed(d,b.kind());feed(d,b.template());feed(d,b.owner());feed(d,b.core().asLong());
            if(b.kind()==BuildPrinter.Kind.SINGULARITY){
                var core=Singularity.get(b.level()).cores.get(b.core());
                if(core==null||!core.owner.equals(b.owner()))return "";
                feed(d,core.id);
            }
            var items=new HashSet<net.minecraft.world.item.Item>();
            var cells=b.cells().stream().filter(c->c.policy()!=BuildPrinter.Policy.UNCLAIMED)
                .sorted(Comparator.comparingLong(c->c.pos().asLong())).toList();
            for(var c:cells){
                var chunk=b.level().getChunkSource().getChunkNow(c.pos().getX()>>4,c.pos().getZ()>>4);
                if(chunk==null)return "";
                feed(d,c.pos().asLong());feed(d,c.policy());feed(d,c.expected());
                feed(d,b.level().getBlockState(c.pos()));
                if(b.kind()==BuildPrinter.Kind.RING && c.policy()==BuildPrinter.Policy.EXISTING && !c.pos().equals(b.core())){
                    var instrument=dev.voidaperture.projection.RingAccess.read(b.level(),c.pos(),b.owner());
                    if(instrument==null)return "";
                    feed(d,instrument.id());feed(d,instrument.epoch());
                }
                var tile=chunk.getBlockEntity(c.pos(),LevelChunk.EntityCreationType.CHECK);
                if(tile!=null)feed(d,tile.saveWithFullMetadata().toString());
                if(c.policy()==BuildPrinter.Policy.PLACE)items.add(c.material());
            }
            int index=0;
            for(var stack:p.getInventory().items){
                if(items.contains(stack.getItem())&&BuildPrinter.plainBlock(stack)){
                    feed(d,index);feed(d,BuiltInRegistries.ITEM.getKey(stack.getItem()));feed(d,stack.getCount());
                }
                index++;
            }
            return HexFormat.of().formatHex(d.digest());
        }catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    Seal pause(BuildPrinter.Blueprint b,ServerPlayer p,int placed){
        if(invalid!=null||!receipts.containsKey(b.core().asLong())&&receipts.size()>=MAX)return null;
        String fingerprint=fingerprint(b,p);if(fingerprint.isEmpty())return null;
        var proof=b.kind()==BuildPrinter.Kind.ORBIT?OrbitMachine.get(b.level()).constructionWitness(b.core(),p):"-";
        if(proof==null)return null;
        var s=new Seal(b.kind(),b.template(),b.core().asLong(),p.getUUID(),UUID.randomUUID(),placed,proof,fingerprint);
        receipts.put(s.core,s);setDirty();p.getPersistentData().putUUID(PLAYER,s.token);return s;
    }
}
