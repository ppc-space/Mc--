package dev.voidaperture;

import dev.voidaperture.hollow.*;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.RegistryObject;

/** Each iris has one shared clock. A deadline is measured in server ticks, not visits. */
public final class EyeCore extends Block {
    private static final RegistryObject<Block> CORE=R2.BLOCKS.register("abyss_eye",()->new EyeCore(true));
    private static final RegistryObject<Block> LENS=R2.BLOCKS.register("eye_lens",()->new EyeCore(false));
    private final boolean core;
    public static Block block(){return CORE.get();}
    public static Block lens(){return LENS.get();}
    static void register(){EyeSync.register();}
    private EyeCore(boolean central){
        super(Properties.of().strength(-1,3600000).noLootTable().noOcclusion()
              .pushReaction(PushReaction.BLOCK).sound(SoundType.AMETHYST).lightLevel(s->central?15:12));
        core=central;
    }
    private record Run(int mask,long until){}
    private static final class History extends SavedData {
        final Map<Long,Run> runs=new HashMap<>();
        static History get(ServerLevel w){
            return w.getDataStorage().computeIfAbsent(History::read,History::new,"void_aperture_eye_events");
        }
        static History read(CompoundTag root){
            var h=new History();
            for(Tag t:root.getList("Eyes",Tag.TAG_COMPOUND)){
                var row=(CompoundTag)t;
                int mask=row.getInt("Mask")&7;
                long until=row.getLong("Until");
                if(mask>0&&(until>0||mask==7&&until==-1))
                    h.runs.put(row.getLong("Pos"),new Run(mask,until));
            }
            return h;
        }
        @Override public CompoundTag save(CompoundTag root){
            var rows=new ListTag();
            runs.forEach((key,run)->{
                var tag=new CompoundTag();
                tag.putLong("Pos",key);tag.putInt("Mask",run.mask);tag.putLong("Until",run.until);rows.add(tag);
            });
            root.put("Eyes",rows);return root;
        }
        void put(BlockPos pos,int mask,long deadline){
            runs.put(pos.asLong(),new Run(mask,deadline));setDirty();
        }
    }
    static boolean qualified(ServerPlayer p){
        return Archive74.knows(p,0)&&Archive74.knows(p,1)&&Archive74.knows(p,2);
    }
    public static boolean restored(ServerLevel w,BlockPos center){
        var run=History.get(w).runs.get(center.asLong());
        return run!=null&&run.until==-1;
    }
    static EyeSync.State status(ServerLevel w,BlockPos center){
        var data=History.get(w);
        var run=data.runs.get(center.asLong());
        if(run!=null&&run.until==-1)return new EyeSync.State(center,3,7,0);
        if(run!=null&&run.until>w.getGameTime())
            return new EyeSync.State(center,run.mask==7?2:1,run.mask,(int)((run.until-w.getGameTime()+19)/20));
        if(run!=null){data.runs.remove(center.asLong());data.setDirty();}
        return new EyeSync.State(center,0,0,0);
    }
    public static boolean sanctuary(ServerPlayer p){
        if(p.serverLevel().dimension()!=HollowGate.KEY)return false;
        var center=EyeSites.near(p.serverLevel(),p.blockPosition());
        return center!=null&&center.distToCenterSqr(p.position())<=40*40&&status(p.serverLevel(),center).phase()==3;
    }
    private static void announce(ServerLevel w,BlockPos at,String text){
        for(var other:w.players())if(at.distToCenterSqr(other.position())<=88*88)
            other.sendSystemMessage(Component.literal(text));
    }
    private static int bit(BlockPos at,BlockPos center){
        if(at.equals(center.east(20)))return 1;
        if(at.equals(center.west(20)))return 2;
        if(at.equals(center.north(20)))return 4;
        return 0;
    }
    @Override public InteractionResult use(BlockState state,Level world,BlockPos pos,Player actor,InteractionHand hand,BlockHitResult hit){
        if(world.isClientSide)return InteractionResult.SUCCESS;
        if(!(actor instanceof ServerPlayer p)||p instanceof FakePlayer||!p.isAlive()||p.isSpectator()
            ||world.dimension()!=HollowGate.KEY||hand!=InteractionHand.MAIN_HAND
            ||!pos.closerToCenterThan(p.getEyePosition(),6)||!world.mayInteract(p,pos)
            ||!world.getBlockState(pos).is(this))return InteractionResult.FAIL;
        var w=p.serverLevel();var center=EyeSites.near(w,pos);
        if(center==null||(core?!center.equals(pos):bit(pos,center)==0))return InteractionResult.FAIL;
        var run=status(w,center);
        if(run.phase()==3){
            if(core&&p.isShiftKeyDown())Gate.note(p,HollowGate.eyeReturn(p));
            else p.sendSystemMessage(Component.literal("§b空腔之眼已平息 · 40 格内共享保护。空手潜行右击核心回盆地。"));
        }else if(!qualified(p)){
            p.sendSystemMessage(Component.literal("请先集齐三张遗迹图纸。手持物质蓝图可追踪未收录的档案。"));
        }else if(core&&run.phase()==2){
            History.get(w).put(center,7,-1);
            w.playSound(null,pos,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,1.3f,.65f);
            w.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+1.5,pos.getZ()+.5,76,1.7,.85,1.7,.075);
            announce(w,center,"§b空腔之眼已平息 · 核心周围 40 格永久暂停侵蚀。空手潜行右击核心可回盆地入口。");
        }else if(core){
            p.sendSystemMessage(Component.literal("§b空腔之眼 · 每面透镜投入 1 枚折光晶体。90 秒内校准东、西、北三镜，再于 45 秒内右击中央核心。可多人协作，超时材料不退。"));
        }else{
            int flag=bit(pos,center);
            if((run.mask()&flag)!=0){Gate.note(p,run.phase()==2?"共鸣中 · 请右击中央核心":"这面透镜已经校准");return InteractionResult.CONSUME;}
            var stack=p.getMainHandItem();
            if(!stack.is(R2.item("raw_refraction"))||!p.mayBuild()){
                p.sendSystemMessage(Component.literal("主手持 1 枚折光晶体右击。首次投入后限时 90 秒，超时不退。"));
                return InteractionResult.CONSUME;
            }
            int mask=run.mask()|flag;
            long end=mask==7?w.getGameTime()+900:run.mask()==0?w.getGameTime()+1800:History.get(w).runs.get(center.asLong()).until;
            History.get(w).put(center,mask,end);
            if(!p.isCreative())stack.shrink(1);
            w.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,1.4f,1f+.15f*Integer.bitCount(mask));
            announce(w,center,mask==7?"§d三镜共鸣 · 45 秒内右击中央核心":"§b透镜校准 "+Integer.bitCount(mask)+"/3 · 剩余 "+((end-w.getGameTime()+19)/20)+" 秒");
        }
        return InteractionResult.CONSUME;
    }
}
