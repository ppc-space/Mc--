package dev.voidaperture.projection;

import java.util.*;
import java.io.IOException;
import java.nio.file.Files;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import static dev.voidaperture.projection.ProjectionPlan.*;

/** Per-dimension, server-only authority. No projection inventories ever attach to a block. */
final class ProjectionData extends SavedData {
    private static final String NAME="void_aperture_projections";
    private final Map<Cell,ProjectionPlan> stations=new HashMap<>(), claims=new HashMap<>();
    private final Map<UUID,ProjectionPlan> hands=new HashMap<>();
    private final Map<UUID,Integer> outputs=new HashMap<>();
    int direction(ProjectionPlan p){return outputs.getOrDefault(p.id,0);}
    void cycleOutput(ProjectionPlan p){
        if(locked||stations.get(p.origin)!=p)return;
        int next=(direction(p)+1)%7;
        if(next==0)outputs.remove(p.id);else outputs.put(p.id,next);
        setDirty();
    }
    private final Map<UUID,ConditionerCycle> conditioning=new HashMap<>();
    private static final String CONDITIONING="FoldRecoveryConditioning";
    private boolean locked;
    static Cell cell(BlockPos p){return new Cell(p.getX(),p.getY(),p.getZ());}
    static BlockPos pos(Cell p){return new BlockPos(p.x(),p.y(),p.z());}
    static String dimension(ServerLevel l){return l.dimension().location().toString();}
    static boolean loaded(ServerLevel l,BlockPos p){return l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;}
    static ProjectionData get(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(t->read(l,t),()->{
            var d=new ProjectionData();
            var root=l.getServer().getWorldPath(LevelResource.ROOT);
            var file=DimensionType.getStorageFolder(l.dimension(),root).resolve("data").resolve(NAME+".dat");
            if(!Files.notExists(file)){
                d.locked=true;LogUtils.getLogger().error("Projection storage unavailable: preserving original; refusing writes.");
            }
            return d;
        },NAME);
    }
    @Override public boolean isDirty(){return !locked&&super.isDirty();}
    @Override public CompoundTag save(CompoundTag target){
        if(locked)throw new IllegalStateException("Projection storage locked");
        target.putInt("Version",1);
        ListTag plans=new ListTag();
        for(ProjectionPlan p:stations.values())plans.add(new ByteArrayTag(p.save()));
        target.put("Plans",plans);
        var faces=new CompoundTag();
        outputs.forEach((id,side)->faces.putInt(id.toString(),side));
        target.put("OutputFaces",faces);
        if(!conditioning.isEmpty()){
            ListTag jobs=new ListTag();
            for(var e:conditioning.entrySet()){
                var job=new CompoundTag();
                job.putUUID("Plan",e.getKey());
                job.putInt("Progress",e.getValue().progress());
                job.putInt("Remaining",e.getValue().remaining());
                job.putBoolean("Paused",e.getValue().paused());
                jobs.add(job);
            }
            target.put(CONDITIONING,jobs);
        }
        return target;
    }
    private static ProjectionData read(ServerLevel l,CompoundTag tag){
        var d=new ProjectionData();
        try{
            if(tag.getInt("Version")!=1 || !(tag.get("Plans") instanceof ListTag plans)
                    || (!plans.isEmpty()&&plans.getElementType()!=Tag.TAG_BYTE_ARRAY))throw new IOException("Bad registry");
            Set<UUID> ids=new HashSet<>();
            for(Tag raw:plans){
                var a=ProjectionPlan.read(((ByteArrayTag)raw).getAsByteArray());
                if(!a.dimension.equals(dimension(l)) || a.low!=l.getMinBuildHeight() || a.high!=l.getMaxBuildHeight()
                        || d.stations.put(a.origin,a)!=null || !ids.add(a.id))throw new IOException("Bad projector key");
                for(Group g:a.groups())for(Cell c:g.cells)if(d.claims.put(c,a)!=null)throw new IOException("Overlap");
                for(Cell c:a.cleanup())if(d.claims.put(c,a)!=null)throw new IOException("Invalid pending cleanup");
            }
            var faces=tag.getCompound("OutputFaces");
            for(var id:ids){
                int side=faces.getInt(id.toString());
                if(side>=1&&side<=6)d.outputs.put(id,side);
            }
            if(tag.contains(CONDITIONING)){
                if(!(tag.get(CONDITIONING) instanceof ListTag jobs) || (!jobs.isEmpty()&&jobs.getElementType()!=Tag.TAG_COMPOUND)
                        || jobs.size()>ids.size())throw new IOException("Invalid conditioning registry");
                for(var value:jobs){
                    var e=(CompoundTag)value;
                    if(!e.hasUUID("Plan") || !ids.contains(e.getUUID("Plan")) || !e.contains("Progress",Tag.TAG_INT)
                        || !e.contains("Paused",Tag.TAG_BYTE) || e.getByte("Paused")<0 || e.getByte("Paused")>1
                        || d.conditioning.put(e.getUUID("Plan"),ConditionerCycle.restore(e.getInt("Progress"),e.getBoolean("Paused"),
                            e.contains("Remaining")?e.getInt("Remaining"):ConditioningRecipe.RESULT))!=null)
                        throw new IOException("Invalid conditioning escrow");
                }
            }
            for(Cell c:d.stations.keySet())if(d.claims.containsKey(c))throw new IOException("Projector inside glyph");
        }catch(IOException|RuntimeException bad){
            d.locked=true; LogUtils.getLogger().error("Projection ledger failed closed; restore known backup",bad);
        }
        return d;
    }
    ConditionerCycle conditioning(ProjectionPlan a){return locked?null:conditioning.get(a.id);}
    void conditioning(ProjectionPlan a,ConditionerCycle next){
        if(locked || a!=stations.get(a.origin))throw new IllegalStateException("Projector is not authoritative");
        if(next!=null)conditioning.put(a.id,next);else conditioning.remove(a.id);
        setDirty();
    }
    ProjectionPlan at(BlockPos pos){return locked?null:stations.get(cell(pos));}
    ProjectionPlan held(ServerPlayer p){
        if(locked)return null;
        var a=hands.get(p.getUUID());
        if(a==null)return null;
        if(!a.carried(p.getUUID(),dimension(p.serverLevel()),cell(p.blockPosition()))){hands.remove(p.getUUID());return null;}
        return a;
    }
    void select(ProjectionPlan a,Kind kind,UUID actor){
        hands.values().removeIf(v->v==a);a.revoke();
        forget(actor);
        if(a.select(actor,kind,64)!=null)hands.put(actor,a);
    }
    void forget(UUID id){var p=hands.remove(id);if(p!=null)p.revoke();}
    ProjectionPlan claim(BlockPos pos){return locked?null:claims.get(cell(pos));}
    void create(ServerLevel l,BlockPos pos,ServerPlayer who){
        if(locked || claim(pos)!=null || at(pos)!=null)return;
        Cell c=cell(pos);
        stations.put(c,new ProjectionPlan(UUID.randomUUID(),who.getUUID(),dimension(l),c,l.getMinBuildHeight(),l.getMaxBuildHeight()));setDirty();
    }
    void detach(BlockPos pos){
        var a=at(pos);
        if(a==null)return;
        if(a.removable() && conditioning(a)==null){stations.remove(a.origin);outputs.remove(a.id);hands.values().removeIf(v->v==a);a.revoke();}
        else a.revoke(); // never drop or transfer ownership of orphaned real stock
        setDirty();
    }
    void reindex(ProjectionPlan plan){
        claims.values().removeIf(old->old==plan);
        for(Group g:plan.groups())for(Cell c:g.cells)claims.put(c,plan);
        for(Cell c:plan.cleanup())claims.put(c,plan);
        setDirty();
    }
    boolean online(ServerLevel l,ProjectionPlan p){
        BlockPos hub=pos(p.origin);
        return p==at(hub) && loaded(l,hub) && l.getBlockState(hub).is(ProjectionModule.MACHINE.get());
    }
    void display(ServerLevel l,ProjectionPlan plan){
        if(!online(l,plan))return;
        var p=pos(plan.origin);var old=l.getBlockState(p);
        var wanted=plan.mode()==Mode.ACTIVE? BasicProjector.Phase.ACTIVE:
                (plan.ticket()!=null||plan.size()!=0)?BasicProjector.Phase.EDITING:BasicProjector.Phase.IDLE;
        if(old.getValue(BasicProjector.PHASE)!=wanted)l.setBlock(p,old.setValue(BasicProjector.PHASE,wanted),2);
    }
    private void clean(ServerLevel l,ProjectionPlan a){
        int budget=64;
        for(Cell c:List.copyOf(a.cleanup())){
            if(budget--==0)break;
            BlockPos target=pos(c);
            if(!loaded(l,target))continue;
            if(claim(target)!=a)continue;
            if(ProjectionRules.isImage(l.getBlockState(target)) && !l.setBlock(target,Blocks.AIR.defaultBlockState(),2|16|32))continue;
            claims.remove(c); a.cleared(c);setDirty();
        }
    }
    void tick(ServerLevel l){
        if(locked)return;
        for(var a:List.copyOf(stations.values())){
            if(!a.cleanup().isEmpty()){clean(l,a);continue;}
            if(!online(l,a))continue;
            if(a.ticket()!=null && l.getGameTime()%10==0){
                var actor=hands.entrySet().stream().filter(e->e.getValue()==a).map(Map.Entry::getKey).findFirst().orElse(null);
                var p=actor==null?null:l.getPlayerByUUID(actor);
                if(p==null || !p.isAlive() || !p.mayBuild() || p.isSpectator()) forget(actor);
                else a.carried(actor,dimension(l),cell(p.blockPosition()));
                display(l,a);
            }
            var job=conditioning(a);
            if(job!=null && !job.paused() && !job.ready() && ConditionerMenu.allows(a)
                    && dev.voidaperture.FoldEnergy.processingEnabled(l) && l.isPositionEntityTicking(pos(a.origin))
                    && dev.voidaperture.FoldEnergy.tryWork(l,pos(a.origin),a.owner,ConditioningRecipe.ENERGY_PER_TICK,job::step))
                setDirty();
            boolean push=direction(a)>0&&!a.isolated()&&l.getGameTime()%10==0&&l.isPositionEntityTicking(pos(a.origin));
            var face=push?net.minecraft.core.Direction.from3DDataValue(direction(a)-1):null;
            if(push&&job!=null&&job.ready()&&ConditionerMenu.allows(a)){
                var stack=new net.minecraft.world.item.ItemStack(ConditioningRecipe.output(),job.remaining());
                int sent=dev.voidaperture.AutoOutput.send(l,pos(a.origin),face,stack);
                if(sent>0){
                    if(job.deliver(sent))conditioning(a,null);
                    setDirty();
                }
            }
            if(a.size()==0 && a.load()==0)continue;
            int band=a.band();
            if(!l.isPositionEntityTicking(pos(a.origin)))continue;
            boolean live=true;
            for(Group g:a.groups()){
                for(Cell c:g.cells){
                    BlockPos p=pos(c);
                    if(!loaded(l,p)||!l.isPositionEntityTicking(p)||!ProjectionRules.isImage(l.getBlockState(p))){live=false;break;}
                }
                if(!live)break;
            }
            if(!live)continue;
            if(a.tick(true))setDirty();
            if(push&&a.mode()==Mode.ACTIVE)for(var group:a.groups()){
                if(group.kind!=Kind.FURNACE||group.store.count(Goods.IRON)==0)continue;
                var iron=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT,group.store.count(Goods.IRON));
                int sent=dev.voidaperture.AutoOutput.send(l,pos(group.base),face,iron);
                if(sent>0){a.take(a.owner,group.base,Goods.IRON,sent);setDirty();}
            }
            if(a.mode()==Mode.SETTLE){
                hands.values().removeIf(v->v==a);
                reindex(a);display(l,a);clean(l,a);
                LogUtils.getLogger().info("Projection collapse {} round {} record only",a.id,a.epoch());
            }
            if(a.band()!=band||a.band()>0 && l.getGameTime()%20==0){
                var actor=l.getPlayerByUUID(a.owner);
                if(actor instanceof ServerPlayer p)ProjectionBridge.note(p,a.mode()==Mode.SETTLE?"坍缩已记录，实物已封存。":"投影负载 "+a.load()+" · 临界 "+a.streak()+"/100");
            }
        }
    }
}
