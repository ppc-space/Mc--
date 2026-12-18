package dev.voidaperture.orbit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import static dev.voidaperture.orbit.OrbitProduction.*;

/** Machine save adapter: malformed or future records fail closed; callers must retain the raw
 * entry for owner/admin recovery, never silently replace it with an empty arm. */
public final class OrbitLedgerCodec {
    private OrbitLedgerCodec(){}
    public static CompoundTag save(Ledger l){
        CompoundTag n=new CompoundTag();
        n.putInt("schema",1);n.putUUID("structure",l.port().structure());
        n.putString("arm",l.port().arm().name());n.putLong("version",l.port().version());
        n.putInt("buffer",l.buffer());n.putInt("progress",l.progress());
        n.putLong("lastTick",l.lastTick());n.putLong("completed",l.completed());
        if(l.sample()!=null){
            CompoundTag s=new CompoundTag();
            s.putString("medium",l.sample().medium().name());s.putString("key",l.sample().key());
            s.putInt("stackCap",l.sample().stackCap());n.put("sample",s);
        }
        return n;
    }
    public static Ledger load(CompoundTag n) {
        if(!n.contains("schema",Tag.TAG_INT)||n.getInt("schema")!=1||!n.hasUUID("structure")
            ||!n.contains("arm",Tag.TAG_STRING)||!n.contains("version",Tag.TAG_LONG)
            ||!n.contains("buffer",Tag.TAG_INT)||!n.contains("progress",Tag.TAG_INT)
            ||!n.contains("lastTick",Tag.TAG_LONG)||!n.contains("completed",Tag.TAG_LONG))
            throw new IllegalArgumentException("missing orbit ledger fields or unknown schema");
        Sample sample=null;
        if(n.contains("sample")){
            if(!n.contains("sample",Tag.TAG_COMPOUND))throw new IllegalArgumentException("bad orbit sample type");
            CompoundTag s=n.getCompound("sample");
            if(!s.contains("medium",Tag.TAG_STRING)||!s.contains("key",Tag.TAG_STRING)
                ||!s.contains("stackCap",Tag.TAG_INT))throw new IllegalArgumentException("bad orbit sample shape");
            sample=new Sample(Medium.valueOf(s.getString("medium")),s.getString("key"),s.getInt("stackCap"));
        }
        return new Ledger(new Identity(n.getUUID("structure"),OrbitShape.Arm.valueOf(n.getString("arm")),
            n.getLong("version")),sample,n.getInt("buffer"),n.getInt("progress"),n.getLong("lastTick"),n.getLong("completed"));
    }
}
