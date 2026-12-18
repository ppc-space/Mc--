package dev.voidaperture;

import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

/** Separate recovery namespace prevents silent translation of unreviewed historical account data. */
final class FoldCellLedger extends SavedData {
    private static final String NAME="void_aperture_fold_recovery_cell_accounts";
    private final FoldCellAccounts accounts=new FoldCellAccounts();
    private boolean protectedData;
    static FoldCellLedger get(ServerLevel level){
        var server=level.getServer();
        return server.overworld().getDataStorage().computeIfAbsent(FoldCellLedger::read,()->{
            var newLedger=new FoldCellLedger();
            var original=server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(NAME+".dat");
            if(!Files.notExists(original)) newLedger.protect("existing account ledger could not be loaded");
            return newLedger;
        },NAME);
    }
    private void protect(String reason){
        protectedData=true;
        VoidAperture.LOG.error("Fold cell ledger preserved and locked: {}",reason);
    }
    private static FoldCellLedger read(CompoundTag data) {
        var ledger=new FoldCellLedger();
        if(!data.contains("Version",Tag.TAG_INT)||data.getInt("Version")!=1
                || !(data.get("Accounts") instanceof ListTag list)
                || (!list.isEmpty()&&list.getElementType()!=Tag.TAG_COMPOUND)||list.size()>FoldCellAccounts.MAX_ACCOUNTS){
            ledger.protect("unknown schema or account list");
            return ledger;
        }
        for(var raw:list){
            var t=(CompoundTag)raw;
            if(!t.hasUUID("ID")||!t.hasUUID("Owner")||!t.contains("Units",Tag.TAG_INT)
                    ||!ledger.accounts.restore(new FoldCellAccounts.Entry(t.getUUID("ID"),t.getUUID("Owner"),t.getInt("Units")))){
                ledger.protect("unreadable, duplicate or out-of-range account");
                break;
            }
        }
        return ledger;
    }
    FoldCellAccounts.Transfer move(UUID owner,UUID id,FoldEnergyBalance bank,boolean toBank){
        if(protectedData)return new FoldCellAccounts.Transfer(id,0,0,true);
        var result=accounts.move(owner,id,bank,toBank);
        if(result.moved()>0)setDirty();
        return result;
    }
    @Override public boolean isDirty(){return !protectedData&&super.isDirty();}
    @Override public CompoundTag save(CompoundTag tag){
        if(protectedData)throw new IllegalStateException("Fold cell ledger is protected");
        var list=new ListTag();
        for(var e:accounts.entries()){
            var a=new CompoundTag();
            a.putUUID("ID",e.id());a.putUUID("Owner",e.owner());a.putInt("Units",e.units());
            list.add(a);
        }
        tag.putInt("Version",1);
        tag.put("Accounts",list);
        return tag;
    }
}
