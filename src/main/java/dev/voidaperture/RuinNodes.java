package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryObject;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class RuinNodes {
    private RuinNodes(){}
    private static final net.minecraft.world.level.block.state.properties.IntegerProperty MODULES=
        net.minecraft.world.level.block.state.properties.IntegerProperty.create("modules",0,7);
    static void markRestored(ServerLevel level,BlockPos pos,int kind){
        var state=level.getBlockState(pos);
        if(state.is(NODE.get())&&state.getValue(LIT))
            level.setBlockAndUpdate(pos,state.setValue(MODULES,state.getValue(MODULES)|(1<<kind)));
    }
    private static final int RADIUS=16, COST=2, EXPANDED=24, EXPANSION_COST=4;
    private static final RegistryObject<Block> NODE=RegistryObject.create(
        ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,"ruin_anchor"),ForgeRegistries.BLOCKS);

    @SubscribeEvent public static void register(RegisterEvent e){
        e.register(ForgeRegistries.BLOCKS.getRegistryKey(),NODE.getId(),Node::new);
    }
    public static Block dormant(){return NODE.get();}

    // Sneaking with a non-empty hand normally skips Block.use. Respect protection mods.
    @Mod.EventBusSubscriber(modid=VoidAperture.ID)
    public static final class Interactions {
        @SubscribeEvent(priority=EventPriority.LOWEST)
        public static void expand(PlayerInteractEvent.RightClickBlock e){
            if(e.getHand()!=InteractionHand.MAIN_HAND||e.getUseBlock()==Event.Result.DENY
                    ||e.getLevel().dimension()!=HollowGate.KEY||!e.getEntity().isShiftKeyDown()
                    ||e.getUseItem()==Event.Result.DENY||!e.getLevel().isLoaded(e.getPos()))return;
            var stack=e.getItemStack();
            if(!stack.is(R2.item("raw_refraction"))&&!stack.is(R2.item("plan"))&&!stack.is(R2.item("guide")))return;
            var state=e.getLevel().getBlockState(e.getPos());
            if(state.is(NODE.get())&&state.getValue(LIT)||stack.is(R2.item("plan"))&&state.is(Panels79.get(0,8)))e.setUseBlock(Event.Result.ALLOW);
        }
    }

    // Active retains the original format. Older saves start with an empty upgrade set.
    private static final class Index extends SavedData {
        final Map<Long,Set<BlockPos>> buckets=new HashMap<>();
        final Set<BlockPos> upgraded=new HashSet<>();
        static Index get(ServerLevel world){
            return world.getDataStorage().computeIfAbsent(Index::read,Index::new,"void_aperture_ruin_anchors");
        }
        static Index read(CompoundTag tag){
            Index index=new Index();
            for(long value:tag.getLongArray("Active"))index.add(BlockPos.of(value));
            for(long value:tag.getLongArray("Expanded")){
                var pos=BlockPos.of(value);
                var bucket=index.buckets.get(ChunkPos.asLong(pos));
                if(bucket!=null&&bucket.contains(pos))index.upgraded.add(pos);
            }
            return index;
        }
        boolean add(BlockPos p){
            return buckets.computeIfAbsent(ChunkPos.asLong(p),k->new HashSet<>()).add(p.immutable());
        }
        void update(BlockPos p,boolean active){
            if(active){
                if(add(p))setDirty();
            }else{
                var bucket=buckets.get(ChunkPos.asLong(p));
                if(bucket!=null&&bucket.remove(p)){
                    upgraded.remove(p);
                    if(bucket.isEmpty())buckets.remove(ChunkPos.asLong(p));
                    setDirty();
                }
            }
        }
        @Override public CompoundTag save(CompoundTag tag){
            tag.putLongArray("Active",buckets.values().stream().flatMap(Set::stream).mapToLong(BlockPos::asLong).toArray());
            tag.putLongArray("Expanded",upgraded.stream().mapToLong(BlockPos::asLong).toArray());
            return tag;
        }
    }
    public static boolean protectedAt(ServerPlayer p){
        return nearest(p,0)!=null;
    }
    static int radius(ServerLevel level,BlockPos pos){
        return Index.get(level).upgraded.contains(pos)?EXPANDED:RADIUS;
    }
    static BlockPos nearest(ServerPlayer p,int margin){
        var world=p.serverLevel();
        if(world.dimension()!=HollowGate.KEY)return null;
        var index=Index.get(world);
        var center=p.chunkPosition();
        int reach=(EXPANDED+Math.max(0,margin)+15)/16;
        BlockPos best=null;
        double depth=-Math.max(0,margin);
        for(int x=center.x-reach;x<=center.x+reach;x++)for(int z=center.z-reach;z<=center.z+reach;z++){
            long key=ChunkPos.asLong(x,z);
            var bucket=index.buckets.get(key);
            if(bucket==null)continue;
            var chunk=world.getChunkSource().getChunkNow(x,z);
            if(chunk==null)continue;
            for(var it=bucket.iterator();it.hasNext();){
                var node=it.next();
                var state=chunk.getBlockState(node);
                if(!state.is(NODE.get())||!state.getValue(LIT)){
                    it.remove();
                    index.upgraded.remove(node);
                    Restoration.remove(world,node);
                    index.setDirty();
                    continue;
                }
                int r=index.upgraded.contains(node)?EXPANDED:RADIUS;
                double delta=r-Math.sqrt(node.distToCenterSqr(p.position()));
                if(delta>depth||delta==depth&&(best==null||node.compareTo(best)<0)){
                    best=node;
                    depth=delta;
                }
            }
            if(bucket.isEmpty())index.buckets.remove(key);
        }
        return best;
    }

    private static final class Node extends Block {
        Node(){
            super(Properties.of().strength(-1,3600000).noLootTable().noOcclusion()
                .pushReaction(PushReaction.BLOCK).sound(SoundType.AMETHYST).lightLevel(s->s.getValue(LIT)?15:3));
            registerDefaultState(stateDefinition.any().setValue(LIT,false).setValue(MODULES,0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(LIT,MODULES);}
        @Override public boolean onDestroyedByPlayer(BlockState state,Level w,BlockPos pos,Player player,boolean harvest,FluidState fluid){return false;}
        @Override public boolean canEntityDestroy(BlockState state,BlockGetter w,BlockPos pos,Entity entity){return false;}
        @Override public void onRemove(BlockState state,Level w,BlockPos pos,BlockState next,boolean moving){
            if(state.getValue(LIT)&&(!next.is(this)||!next.getValue(LIT))&&w instanceof ServerLevel level&&w.dimension()==HollowGate.KEY)
            {
                Index.get(level).update(pos,false);
                Restoration.remove(level,pos);
            }
            super.onRemove(state,w,pos,next,moving);
        }
        @Override public InteractionResult use(BlockState state,Level w,BlockPos pos,Player actor,InteractionHand hand,BlockHitResult hit){
            if(w.isClientSide)return InteractionResult.SUCCESS;
            if(!(actor instanceof ServerPlayer p)||p instanceof FakePlayer||hand!=InteractionHand.MAIN_HAND
                    ||w.dimension()!=HollowGate.KEY||!p.isAlive()||p.isSpectator()||!pos.closerToCenterThan(p.getEyePosition(),6)
                    ||!w.mayInteract(p,pos)||w.getBlockState(pos)!=state)return InteractionResult.FAIL;
            var level=p.serverLevel();
            var stack=p.getMainHandItem();
            if(state.getValue(LIT)){
                var index=Index.get(level);
                index.update(pos,true);
                if(Restoration.interact(p,pos))return InteractionResult.CONSUME;
                if(index.upgraded.contains(pos)){
                    p.displayClientMessage(Component.literal("二级空间锚 · 半径 24 格内共享侵蚀保护 · 已满级"),true);
                }else if(!p.isShiftKeyDown()||!stack.is(R2.item("raw_refraction"))||stack.getCount()<EXPANSION_COST){
                    p.displayClientMessage(Component.literal("一级空间锚 · 半径 16 格 · 主手持 4 枚折光晶体潜行右击可扩至 24 格"),true);
                }else if(p.mayBuild()&&index.upgraded.add(pos.immutable())){
                    index.setDirty();
                    if(!p.isCreative())stack.shrink(EXPANSION_COST);
                    level.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+1.1,pos.getZ()+.5,48,.8,.4,.8,.10);
                    level.playSound(null,pos,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,1f,1.7f);
                    p.sendSystemMessage(Component.literal("空间锚已升至二级 · 共享保护半径由 16 格扩大至 24 格。"));
                }
            }else if(!stack.is(R2.item("raw_refraction"))||stack.getCount()<COST){
                p.displayClientMessage(Component.literal("失效空间锚 · 主手持 2 枚折光晶体右击修复，保护半径 16 格"),true);
            }else if(p.mayBuild()&&w.setBlockAndUpdate(pos,state.setValue(LIT,true))){
                if(!p.isCreative())stack.shrink(COST);
                Index.get(level).update(pos,true);
                level.sendParticles(ParticleTypes.END_ROD,pos.getX()+.5,pos.getY()+1.1,pos.getZ()+.5,32,.4,.3,.4,.08);
                level.playSound(null,pos,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,1f,1.35f);
                p.sendSystemMessage(Component.literal("空间锚已修复 · 半径 16 格内所有人暂停侵蚀，离开后继续。主手持 4 枚折光晶体潜行右击可扩至 24 格。"));
            }
            return InteractionResult.CONSUME;
        }
    }
}
