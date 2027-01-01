package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

/** Shared restoration flags belong to a specific lit node, not its discoverer. */
public final class Restoration {
    private Restoration(){}
    static final int RADIUS=32;
    private static final String[] NAMES={"谐振塔","退火工坊","导航阵列"};
    private static final String[] KEYS={"Resonance","Annealing","Navigation"};
    private static final String[] PARTS={"折光晶片","隙铁锭","紫水晶碎片"};
    private static final int[] COST={2,4,2};

    private static Item material(int kind){
        return switch(kind){
            case 0 -> R2.item("refraction_wafer");
            case 1 -> R2.item("rift_iron_ingot");
            default -> Items.AMETHYST_SHARD;
        };
    }

    private static final class Index extends SavedData {
        final Map<Long,Map<BlockPos,Integer>> buckets=new HashMap<>();
        static Index get(ServerLevel w){
            return w.getDataStorage().computeIfAbsent(Index::read,Index::new,"void_aperture_restoration");
        }
        static Index read(CompoundTag tag){
            var index=new Index();
            for(int k=0;k<KEYS.length;k++)
                for(long packed:tag.getLongArray(KEYS[k]))index.add(BlockPos.of(packed),k);
            return index;
        }
        void add(BlockPos pos,int kind){
            buckets.computeIfAbsent(ChunkPos.asLong(pos),key->new HashMap<>())
                .merge(pos.immutable(),1<<kind,(a,b)->a|b);
        }
        @Override public CompoundTag save(CompoundTag tag){
            for(int k=0;k<KEYS.length;k++){
                int bit=1<<k;
                tag.putLongArray(KEYS[k],buckets.values().stream()
                    .flatMap(bucket->bucket.entrySet().stream())
                    .filter(e->(e.getValue()&bit)!=0).mapToLong(e->e.getKey().asLong()).toArray());
            }
            return tag;
        }
    }

    static void remove(ServerLevel w,BlockPos pos){
        if(w.dimension()!=HollowGate.KEY)return;
        var index=Index.get(w);
        City79.remove(w,pos);
        Rebuild77.remove(w,pos);
        Relay77.remove(w,pos);
        long key=ChunkPos.asLong(pos);
        var bucket=index.buckets.get(key);
        if(bucket==null||bucket.remove(pos)==null)return;
        if(bucket.isEmpty())index.buckets.remove(key);
        index.setDirty();
    }

    public static boolean canNavigate(ServerPlayer p){
        return (industrial(p.serverLevel(),p.position())&4)!=0;
    }
    static boolean active(ServerLevel w,BlockPos pos,int kind){
        return kind>=0&&kind<3&&((coverage(w,pos.getCenter(),1<<kind)&(1<<kind))!=0||City79.rank(w,pos.getCenter())>0);
    }
    static int coverage(ServerPlayer p){return coverage(p.serverLevel(),p.position(),7);}
    static int flags(ServerLevel w,BlockPos pos){
        var bucket=Index.get(w).buckets.get(ChunkPos.asLong(pos));
        return bucket==null?0:bucket.getOrDefault(pos,0);
    }
    // Bits 0..2 combine area services. Higher bits encode the best single base.
    static int industrial(ServerLevel w,net.minecraft.world.phys.Vec3 point){
        int old=coverage(w,point,15);
        int city=City79.rank(w,point);
        return city==0?old:7|(Math.max(old>>3,city)<<3);
    }
    private static int coverage(ServerLevel w,net.minecraft.world.phys.Vec3 point,int wanted){
        var pos=BlockPos.containing(point);
        if(w.dimension()!=HollowGate.KEY)return 0;
        var index=Index.get(w);
        if(index.buckets.isEmpty())return 0;
        int mask=0;
        for(int x=(pos.getX()-RADIUS)>>4;x<=(pos.getX()+RADIUS)>>4;x++)
            for(int z=(pos.getZ()-RADIUS)>>4;z<=(pos.getZ()+RADIUS)>>4;z++){
                long key=ChunkPos.asLong(x,z);
                var bucket=index.buckets.get(key);
                if(bucket==null)continue;
                var chunk=w.getChunkSource().getChunkNow(x,z);
                if(chunk==null)continue;
                for(var it=bucket.entrySet().iterator();it.hasNext();){
                    var entry=it.next();
                    if((entry.getValue()&wanted)==0||entry.getKey().distToCenterSqr(point)>RADIUS*RADIUS)continue;
                    var state=chunk.getBlockState(entry.getKey());
                    if(state.is(RuinNodes.dormant())&&state.getValue(LIT)){
                        mask|=entry.getValue();
                        if(wanted==15){
                            if(entry.getValue()==7){
                                int rank=Base77.rank(w,entry.getKey());
                                if(rank>(mask>>3))mask=7|(rank<<3);
                                if(rank==4)return mask;
                            }
                        }else if((mask&wanted)==wanted)return mask;
                        continue;
                    }
                    it.remove();
                    index.setDirty();
                }
                if(bucket.isEmpty())index.buckets.remove(key);
            }
        return mask;
    }

    // Called by the node after its normal main-hand, reach and permission checks.
    static boolean interact(ServerPlayer p,BlockPos pos){
        var w=p.serverLevel();
        var stack=p.getMainHandItem();
        if(w.dimension()!=HollowGate.KEY||stack.is(R2.item("raw_refraction")))return false;
        if(Base77.interact(p,pos))return true;
        int kind=-1;
        if(!stack.isEmpty()){
            for(int i=0;i<KEYS.length;i++)if(stack.is(material(i))){kind=i;break;}
            if(kind<0)return false;
        }
        var index=Index.get(w);
        var bucket=index.buckets.get(ChunkPos.asLong(pos));
        int flags=bucket==null?0:bucket.getOrDefault(pos,0);
        if(stack.isEmpty()){
            int radius=RuinNodes.radius(w,pos);
            var text=new StringBuilder("§b空间锚 · 侵蚀保护 ").append(radius)
                .append(" 格 · 修复设施共享半径 ").append(RADIUS).append(" 格");
            for(int i=0;i<KEYS.length;i++){
                text.append("\n§f").append(NAMES[i]).append("  ");
                if((flags&(1<<i))!=0)text.append("§a已运行");
                else text.append(Archive74.knows(p,i)?"§b持材料右击修复":"§e待收录蓝图")
                    .append(" §7· ").append(PARTS[i]).append(" ×").append(COST[i]);
            }
            if(radius==16)text.append("\n§7潜行持 4 枚折光晶体右击可将侵蚀保护扩至 24 格");
            text.append("\n§b示波器右击查看工业总览");
            if(flags==7)text.append("\n§d").append(Base77.summary(w,pos));
            p.sendSystemMessage(Component.literal(text.toString()));
            return true;
        }
        String name=NAMES[kind];
        if((flags&(1<<kind))!=0){
            p.displayClientMessage(Component.literal(name+"已在运行 · 同类效果不叠加"),true);
        }else if(!Archive74.knows(p,kind)){
            p.displayClientMessage(Component.literal("请先收录"+name+"蓝图"),true);
        }else if(stack.getCount()<COST[kind]){
            p.displayClientMessage(Component.literal("修复"+name+"需要"+PARTS[kind]+" ×"+COST[kind]),true);
        }else if(!p.mayBuild()){
            p.displayClientMessage(Component.literal("当前无法修复设施"),true);
        }else{
            index.add(pos,kind);
            index.setDirty();
            if(!p.isCreative())stack.shrink(COST[kind]);
            RuinNodes.markRestored(w,pos,kind);
            if((flags|(1<<kind))==7)p.sendSystemMessage(Component.literal("§d三项设施已就绪 · 持物质蓝图右击空间锚预览前哨指挥站。"));
            w.playSound(null,pos,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,1f,1f+.2f*kind);
            w.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+1.2,pos.getZ()+.5,30,.5,.6,.5,.065);
            p.sendSystemMessage(Component.literal("§a"+name+"修复完成 · 空间锚周围 "+RADIUS+" 格内共享生效"));
        }
        return true;
    }
}
