package dev.voidaperture;

import dev.voidaperture.orbit.OrbitOrders.Kind;
import dev.voidaperture.orbit.OrbitOrders.Rule;
import dev.voidaperture.orbit.OrbitShape.Arm;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Uses the actual production serializer and Minecraft NBT; no server, players or EULA. */
public final class OrbitProgramCheck {
    private static int checks;
    private static void check(boolean actual,String label){
        if(!actual)throw new AssertionError(label);
        checks++;
    }
    private static CompoundTag arm(CompoundTag program,Arm a){
        return program.getList("arms",Tag.TAG_COMPOUND).getCompound(a.ordinal());
    }
    private static OrbitProgram load(CompoundTag n){var p=new OrbitProgram();p.load(n);return p;}
    private static CompoundTag roundTrip(CompoundTag n) throws IOException {
        var bytes=new ByteArrayOutputStream();
        NbtIo.writeCompressed(n,bytes);
        return NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()));
    }
    private static void reject(CompoundTag valid,Consumer<CompoundTag> corrupt,String name) {
        var invalid=valid.copy();corrupt.accept(invalid);
        try{load(invalid);throw new AssertionError("Accepted invalid "+name);}
        catch(IllegalArgumentException expected){checks++;}
    }
    public static void main(String[] args) throws IOException {
        var defaults=load(new CompoundTag());
        check(!defaults.enabled()&&!defaults.split(Arm.E)&&!defaults.armBusy(Arm.E),"empty old program defaults without enabling");
        var config=new OrbitProgram();
        var east=new Rule(6,144,0,0,false,true,false);
        var west=new Rule(12,600,4,16,true,true,true);
        check(config.configure(Arm.E,east)&&config.configure(Arm.W,west),"configure opposing arms");
        check(config.setEnabled(true)&&config.prioritize(Arm.E,3)&&config.toggleSplit(Arm.W),"enable priorities and split");
        check(!config.prioritize(Arm.E,7),"oversized priority rejected");
        check(!config.configure(Arm.S,new Rule(0,0,1,4001,true,false,false)),"oversized threshold rejected");
        var encoded=roundTrip(config.save());
        var restored=load(encoded);
        check(restored.enabled()&&restored.rule(Arm.E).equals(east)&&restored.rule(Arm.W).equals(west),"rules and active state were serialized");
        check(restored.priority(Arm.E)==3&&restored.priority(Arm.W)==0,"ring priorities were serialized");
        check(restored.split(Arm.W)&&!restored.split(Arm.E)&&restored.exportable(Arm.W,9)==9,"split on only one arm is persisted but idle has no limit");
        check(encoded.equals(restored.save()),"exact config NBT roundtrip");
        var old=encoded.copy();old.remove("splitMask");old.remove("priority");
        var migrated=load(roundTrip(old));
        check(migrated.enabled()&&migrated.rule(Arm.W).equals(west)&&!migrated.split(Arm.W)&&migrated.priority(Arm.E)==0,
            "optional controls absent in older program preserve rules");
        var batch=encoded.copy();batch.putInt("substrates",2);
        batch.putIntArray("priority",new int[4]);
        arm(batch,Arm.E).putIntArray("rule",new int[]{1,600,0,0,0,0,0});
        arm(batch,Arm.E).putIntArray("plan",new int[]{5,0,1,1200,600,1,Kind.RESONANCE.ordinal(),200});
        arm(batch,Arm.E).putLongArray("versions",new long[]{3,-1,4,-1});
        arm(batch,Arm.E).putIntArray("supply",new int[]{-1,-1,8,-1});
        restored=load(roundTrip(batch));
        check(restored.substrates()==2&&restored.progress(Arm.E)==200&&restored.duration(Arm.E)==1200,"in-flight progress and reserved supply state");
        check(restored.hasStarted(Arm.E)&&restored.hasStarted(Arm.W)&&!restored.armBusy(Arm.N),"opposite member busy");
        check(!restored.configure(Arm.W,west),"configuration cannot silently erase active batch");
        check(restored.exportable(Arm.W,100)==8&&restored.exportable(Arm.W,6)==2&&restored.exportable(Arm.W,4)==0,
            "split exposes at most remaining allowance without spending low stock");
        restored.exported(Arm.W,2);
        restored=load(roundTrip(restored.save()));
        check(restored.exportable(Arm.W,16)==6&&restored.exportable(Arm.W,16)==6,"executed drain decreases persisted allowance; reads don't debit");
        check(restored.cancel(Arm.E)&&restored.substrates()==2&&restored.exportable(Arm.W,16)==16,
            "cancel releases allowance and unspent substrate reservation");
        reject(batch,n->n.putInt("substrates",0),"overbooked substrates");
        reject(batch,n->n.putInt("splitMask",16),"split mask out of range");
        reject(batch,n->n.put("arms",new ListTag()),"number of arms");
        reject(batch,n->n.putIntArray("priority",new int[]{1,0,1,0}),"two ring priorities");
        reject(batch,n->arm(n,Arm.E).putIntArray("supply",new int[]{-1,-1,-2,-1}),"invalid supply allowance");
        reject(batch,n->arm(n,Arm.E).putLongArray("versions",new long[]{3,4}),"missing port versions");
        System.out.println("Forge-linked Orbit program NBT: "+checks+" checks passed");
    }
}
